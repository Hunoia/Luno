package hunoia.luno.annotate.render

import androidx.compose.ui.graphics.drawscope.DrawScope
import hunoia.luno.annotate.model.AnnotateState
import hunoia.luno.annotate.model.CloneStampElement
import hunoia.luno.annotate.model.ContainFit
import hunoia.luno.annotate.model.InpaintPatchElement
import android.graphics.BitmapShader as AndroidBitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import android.graphics.Shader as AndroidShader

/**
 * 消除功能（去物 / 克隆）的绘制，从 `AnnotateRenderer` 拆出以控制文件体量。
 *
 * 补丁在底图阶段（DST_OUT 擦除之前）绘制；克隆图章在标注层按列表顺序绘制。
 * 预览与导出共用这两份实现。
 */

/**
 * 消除补丁：叠在底图上、背景擦除 DST_OUT 之前。
 * 补丁位图可能低于矩形分辨率（引擎工作尺度），按矩形缩放绘制，alpha 已羽化。
 */
internal fun DrawScope.drawInpaintPatches(state: AnnotateState, fit: ContainFit) {
    val patches = state.elements.filterIsInstance<InpaintPatchElement>()
    if (patches.isEmpty()) return
    val paint = AndroidPaint().apply { isFilterBitmap = true }
    drawWithImageTransform(fit) { canvas ->
        for (element in patches) {
            if (element.patch.isRecycled) continue
            val r = element.sanitized().rect
            if (r.isEmpty()) continue
            canvas.drawBitmap(
                element.patch,
                null,
                AndroidRectF(r.left, r.top, r.right, r.bottom),
                paint,
            )
        }
    }
}

/**
 * 克隆图章：逐点从底图取样盖圆（不存位图，实时取样）。
 *
 * 取样位置 = 盖章点 + [CloneStampElement.sourceOffset]：BitmapShader 平移
 * `-sourceOffset` 后，画面坐标 (x, y) 取到位图 (x + dx, y + dy)；圆外由 CLAMP 边缘兜底，
 * 圆边由画笔抗锯齿平滑。轨迹点很多时逐圆绘制，视觉上是连续的软笔刷。
 */
internal fun drawCloneStampNative(
    canvas: AndroidCanvas,
    element: CloneStampElement,
    base: BaseImage?,
    paint: AndroidPaint,
) {
    if (base == null || element.points.isEmpty()) return
    val bitmap = base.bitmap
    if (bitmap.isRecycled) return
    val width = element.width.coerceAtLeast(2f)
    val radius = width / 2f
    paint.reset()
    paint.isAntiAlias = true
    paint.isFilterBitmap = true
    paint.shader = AndroidBitmapShader(
        bitmap,
        AndroidShader.TileMode.CLAMP,
        AndroidShader.TileMode.CLAMP,
    ).apply {
        setLocalMatrix(
            AndroidMatrix().apply {
                setTranslate(-element.sourceOffset.x, -element.sourceOffset.y)
            },
        )
    }
    for (p in element.points) {
        canvas.drawCircle(p.x, p.y, radius, paint)
    }
}
