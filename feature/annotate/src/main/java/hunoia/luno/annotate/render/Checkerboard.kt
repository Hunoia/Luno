package hunoia.luno.annotate.render

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import hunoia.luno.annotate.model.PxRect
import kotlin.math.roundToInt
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint

/**
 * 预览专用透明棋盘格：用平铺 shader 一次铺满图片可视区（不能逐格 drawRect，大图会卡死）。
 * 从 `AnnotateRenderer` 拆出以控制文件体量。
 */
internal fun DrawScope.drawTransparencyCheckerboard(imageRect: PxRect) {
    val cell = AnnotateVisuals.CheckerboardCellDp.dp.toPx().roundToInt().coerceAtLeast(2)
    val pattern = CheckerboardPattern.get(cell)
    val shader = android.graphics.BitmapShader(
        pattern,
        android.graphics.Shader.TileMode.REPEAT,
        android.graphics.Shader.TileMode.REPEAT,
    ).apply {
        // 棋盘格原点对齐图片左上角，缩放 / 平移时图案跟住底图。
        setLocalMatrix(
            android.graphics.Matrix().apply { setTranslate(imageRect.left, imageRect.top) },
        )
    }
    val paint = AndroidPaint().apply {
        this.shader = shader
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    drawContext.canvas.nativeCanvas.drawRect(
        imageRect.left,
        imageRect.top,
        imageRect.right,
        imageRect.bottom,
        paint,
    )
}

/** 2×2 单元格棋盘格小位图（按 cell 像素缓存一份，避免每帧重建）。 */
private object CheckerboardPattern {
    private const val LIGHT = 0xFFE6E6E6.toInt()
    private const val DARK = 0xFFBDBDBD.toInt()

    private var cellPx = -1
    private var bitmap: android.graphics.Bitmap? = null

    fun get(cell: Int): android.graphics.Bitmap {
        val existing = bitmap
        if (existing != null && cellPx == cell && !existing.isRecycled) return existing
        val size = cell * 2
        val bmp = createBitmap(size, size)
        val canvas = AndroidCanvas(bmp)
        val light = AndroidPaint().apply { color = LIGHT }
        val dark = AndroidPaint().apply { color = DARK }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), light)
        canvas.drawRect(cell.toFloat(), 0f, size.toFloat(), cell.toFloat(), dark)
        canvas.drawRect(0f, cell.toFloat(), cell.toFloat(), size.toFloat(), dark)
        bitmap = bmp
        cellPx = cell
        return bmp
    }
}
