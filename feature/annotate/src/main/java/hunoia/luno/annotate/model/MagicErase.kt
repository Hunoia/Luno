package hunoia.luno.annotate.model

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale

/**
 * 魔法擦：点按取样颜色，泛洪擦除连通的相近颜色区域。
 *
 * 纯泛洪 [floodMask] 可在 JVM 单测（不依赖真实 Bitmap）；[buildMask] 是 Android 包装，
 * 为了速度在缩略图上泛洪，返回缩略图尺寸的 alpha 掩码（渲染时拉伸到整张图片）。
 */
object MagicErase {

    /** 泛洪用的最长边上限（缩略图），控制耗时与内存。 */
    private const val MAX_DIM = 512

    /** 颜色距离上限对应的最大欧氏距离：sqrt(3) * 255 ≈ 441。 */
    private const val MAX_COLOR_DIST = 441f

    /**
     * 在行优先 ARGB 像素 [pixels] 上，从 (seedX, seedY) 做 4 连通泛洪，
     * 收集与种子颜色欧氏距离 ≤ (tolerance/100 × 441) 的像素。tolerance 范围 0..100。
     * 返回与像素数等长的选中标记。
     */
    fun floodMask(
        pixels: IntArray,
        width: Int,
        height: Int,
        seedX: Int,
        seedY: Int,
        tolerance: Int,
    ): BooleanArray {
        val n = width * height
        val mask = BooleanArray(n)
        if (width <= 0 || height <= 0 || seedX !in 0 until width || seedY !in 0 until height) return mask
        if (pixels.size < n) return mask
        val seed = pixels[seedY * width + seedX]
        val sr = (seed ushr 16) and 0xFF
        val sg = (seed ushr 8) and 0xFF
        val sb = seed and 0xFF
        val threshold = tolerance.coerceIn(0, 100) / 100f * MAX_COLOR_DIST
        val maxDistSq = (threshold * threshold).toInt()
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        val start = seedY * width + seedX
        queue[tail++] = start
        mask[start] = true
        fun push(nx: Int, ny: Int) {
            if (nx < 0 || nx >= width || ny < 0 || ny >= height) return
            val ni = ny * width + nx
            if (mask[ni]) return
            val c = pixels[ni]
            val dr = ((c ushr 16) and 0xFF) - sr
            val dg = ((c ushr 8) and 0xFF) - sg
            val db = (c and 0xFF) - sb
            if (dr * dr + dg * dg + db * db <= maxDistSq) {
                mask[ni] = true
                queue[tail++] = ni
            }
        }
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % width
            val y = idx / width
            push(x - 1, y)
            push(x + 1, y)
            push(x, y - 1)
            push(x, y + 1)
        }
        return mask
    }

    /**
     * 从 [source]（图片坐标）取样并生成 alpha 掩码（opaque = 擦除）。
     * 返回缩略图尺寸的掩码位图；整张都被选中（同色底）时返回 null，避免误擦全图。
     */
    fun buildMask(
        source: Bitmap,
        seedX: Int,
        seedY: Int,
        tolerance: Int,
        maxDim: Int = MAX_DIM,
    ): Bitmap? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val longest = maxOf(source.width, source.height)
        val sample = if (longest > maxDim) {
            val s = maxDim.toFloat() / longest
            source.scale(
                (source.width * s).toInt().coerceAtLeast(1),
                (source.height * s).toInt().coerceAtLeast(1),
            )
        } else {
            source
        }
        val w = sample.width
        val h = sample.height
        val sx = (seedX.toFloat() / source.width * w).toInt().coerceIn(0, w - 1)
        val sy = (seedY.toFloat() / source.height * h).toInt().coerceIn(0, h - 1)
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)
        val selected = floodMask(pixels, w, h, sx, sy, tolerance)
        if (sample !== source) sample.recycle()
        if (selected.none { it }) return null
        if (selected.all { it }) return null
        val mask = createBitmap(w, h)
        val out = IntArray(w * h)
        val opaque = 0xFF000000.toInt()
        for (i in 0 until w * h) if (selected[i]) out[i] = opaque
        mask.setPixels(out, 0, w, 0, 0, w, h)
        return mask
    }
}
