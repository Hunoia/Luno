package hunoia.luno.capability.inpaint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * [InpaintEngine] 的纯算法实现：Android 位图外壳 + [PatchMatchCore]。
 *
 * 流程（全程后台线程，同一时刻只跑一个任务）：
 * 1. 掩膜缩到 ≤ [MASK_SCAN_MAX] 扫描出洞包围盒，向四周扩 margin（给 patch 取样留素材）；
 * 2. 包围盒内取原图与掩膜，按长边 ≤ [WORK_MAX] 缩放到工作尺度；
 * 3. [PatchMatchCore.inpaint] 填充（细掩膜 / 小洞自动走插值快速路径）；
 * 4. 洞边缘羽化 alpha 后返回 [InpaintPatch]（矩形为图片坐标，位图为工作尺度）。
 */
internal class PatchMatchInpaintEngine : InpaintEngine {

    override suspend fun inpaint(bitmap: Bitmap, mask: Bitmap): InpaintPatch? = MUTEX.withLock {
        withContext(Dispatchers.Default) { fill(bitmap, mask) }
    }

    /**
     * 同步填充实现。不可填充（空掩膜 / 位图已回收 / 掩膜即全图）返回 null；
     * 协程取消经 [PatchMatchCore] 的检查点抛出，由调用方处理。
     */
    private suspend fun fill(bitmap: Bitmap, mask: Bitmap): InpaintPatch? {
        if (bitmap.isRecycled || mask.isRecycled) return null
        val imgW = bitmap.width
        val imgH = bitmap.height
        if (imgW <= 0 || imgH <= 0 || mask.width <= 0 || mask.height <= 0) return null

        val maskSmall = scaleToCap(mask, MASK_SCAN_MAX)
        val ownsMaskSmall = maskSmall !== mask
        try {
            val mw = maskSmall.width
            val mh = maskSmall.height
            val maskPixels = IntArray(mw * mh)
            maskSmall.getPixels(maskPixels, 0, mw, 0, 0, mw, mh)

            // 洞包围盒（掩膜扫描尺度）。
            var x0 = mw
            var y0 = mh
            var x1 = -1
            var y1 = -1
            for (y in 0 until mh) {
                val row = y * mw
                for (x in 0 until mw) {
                    if (((maskPixels[row + x] ushr 24) and 0xFF) <= HOLE_ALPHA) continue
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
            }
            if (x1 < x0 || y1 < y0) return null // 空掩膜

            // patch 合成需要洞外的素材：margin 随洞尺寸走，上限 128 掩膜像素。
            val margin = max(12, max(x1 - x0 + 1, y1 - y0 + 1) / 6).coerceAtMost(128)
            val bx0 = (x0 - margin).coerceAtLeast(0)
            val by0 = (y0 - margin).coerceAtLeast(0)
            val bx1 = (x1 + margin + 1).coerceAtMost(mw)
            val by1 = (y1 + margin + 1).coerceAtMost(mh)
            val bw = bx1 - bx0
            val bh = by1 - by0
            if (bw < 3 || bh < 3) return null

            // 掩膜 → 图片坐标。
            val sx = imgW.toFloat() / mw
            val sy = imgH.toFloat() / mh
            val leftImg = (bx0 * sx).roundToInt().coerceIn(0, imgW - 1)
            val topImg = (by0 * sy).roundToInt().coerceIn(0, imgH - 1)
            val rightImg = (bx1 * sx).roundToInt().coerceIn(leftImg + 1, imgW)
            val bottomImg = (by1 * sy).roundToInt().coerceIn(topImg + 1, imgH)
            val srcRect = Rect(leftImg, topImg, rightImg, bottomImg)

            // 工作尺度：长边封顶，避免大图上做全分辨率 patch 搜索。
            val workScale = min(1f, WORK_MAX.toFloat() / max(bw, bh))
            val workW = max(8, (bw * workScale).roundToInt())
            val workH = max(8, (bh * workScale).roundToInt())

            val work = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
            val workMask = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
            try {
                val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
                Canvas(work).drawBitmap(bitmap, srcRect, Rect(0, 0, workW, workH), smooth)
                Canvas(workMask).drawBitmap(
                    maskSmall,
                    Rect(bx0, by0, bx1, by1),
                    Rect(0, 0, workW, workH),
                    smooth,
                )
                val pixels = IntArray(workW * workH)
                work.getPixels(pixels, 0, workW, 0, 0, workW, workH)
                val maskWorkPixels = IntArray(workW * workH)
                workMask.getPixels(maskWorkPixels, 0, workW, 0, 0, workW, workH)

                val hole = BooleanArray(workW * workH) {
                    ((maskWorkPixels[it] ushr 24) and 0xFF) > HOLE_ALPHA
                }
                // 在 suspend 上下文里取出 context，交给核心的取消检查点（非 suspend lambda）。
                val ctx = coroutineContext
                val filled = PatchMatchCore.inpaint(
                    pixels = pixels,
                    width = workW,
                    height = workH,
                    hole = hole,
                ) {
                    ctx.ensureActive()
                    false
                } ?: return null

                val patch = Bitmap.createBitmap(
                    feather(filled, hole, workW, workH),
                    workW,
                    workH,
                    Bitmap.Config.ARGB_8888,
                )
                return InpaintPatch(
                    bitmap = patch,
                    left = leftImg.toFloat(),
                    top = topImg.toFloat(),
                    right = rightImg.toFloat(),
                    bottom = bottomImg.toFloat(),
                )
            } finally {
                work.recycle()
                workMask.recycle()
            }
        } finally {
            if (ownsMaskSmall && !maskSmall.isRecycled) maskSmall.recycle()
        }
    }

    /** 掩膜缩放到长边 ≤ [cap]；已满足时原样返回（调用方据引用判断是否需要回收）。 */
    private fun scaleToCap(mask: Bitmap, cap: Int): Bitmap {
        val longest = max(mask.width, mask.height)
        if (longest <= cap) return mask
        val s = cap.toFloat() / longest
        return Bitmap.createScaledBitmap(
            mask,
            (mask.width * s).roundToInt().coerceAtLeast(1),
            (mask.height * s).roundToInt().coerceAtLeast(1),
            true,
        )
    }

    /** 洞边缘 3×3 覆盖率羽化：alpha 从 0 过渡到 255，叠回底图时无硬边。 */
    private fun feather(filled: IntArray, hole: BooleanArray, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                var count = 0
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w) continue
                        if (hole[yy * w + xx]) count++
                    }
                }
                out[idx] = ((count * 255 / 9) shl 24) or (filled[idx] and 0x00FFFFFF)
            }
        }
        return out
    }

    private companion object {
        /** 掩膜扫描（找洞包围盒）时的长边上限。 */
        const val MASK_SCAN_MAX = 1024

        /** 填充工作尺度长边上限。 */
        const val WORK_MAX = 512

        /** 掩膜 alpha 判定阈值。 */
        const val HOLE_ALPHA = 127

        /** 同一时刻只跑一个填充任务（内存 / CPU 双重保护）。 */
        val MUTEX = Mutex()
    }
}
