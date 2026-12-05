package hunoia.luno.ui.component

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path.FillType
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlin.math.max

/**
 * 把动作库的图标模型落成通知 / 岛可用的位图。
 *
 * 实时、标准通知与超级岛只认位图，而 `IconPalette` 是 Compose `ImageVector`，
 * 所以规则保存时在这里一次性光栅化，渲染链路只读 PNG。
 *
 * - [vector]：按 viewport 等比缩放，支持 group 变换 / 裁剪 / 填充 / 描边；单色 [color]。
 * - [text]：自定义文字或 emoji，按可用宽度缩小并居中。
 *
 * 返回透明底位图；失败返回 null，由调用方回退默认图标。
 */
object IconRasterizer {

    fun vector(
        image: ImageVector,
        sizePx: Int = DEFAULT_SIZE_PX,
        color: Int = Color.White.toArgb(),
    ): Bitmap? = runCatching {
        if (sizePx <= 0) return null
        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val viewportWidth = image.viewportWidth
        val viewportHeight = image.viewportHeight
        if (viewportWidth <= 0f || viewportHeight <= 0f) return null
        val scale = sizePx / max(viewportWidth, viewportHeight)
        canvas.scale(scale, scale)
        canvas.translate((sizePx / scale - viewportWidth) / 2f, (sizePx / scale - viewportHeight) / 2f)
        drawGroup(canvas, image.root, color)
        bitmap
    }.getOrNull()

    fun text(
        text: String,
        sizePx: Int = DEFAULT_SIZE_PX,
        color: Int = Color.White.toArgb(),
    ): Bitmap? = runCatching {
        if (sizePx <= 0 || text.isBlank()) return null
        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = Typeface.DEFAULT
            textAlign = Paint.Align.CENTER
        }
        val maxWidth = sizePx * TEXT_FILL
        val maxHeight = sizePx * TEXT_FILL
        var textSize = sizePx * TEXT_FILL
        paint.textSize = textSize
        var width = paint.measureText(text)
        val metrics = paint.fontMetrics
        var height = metrics.descent - metrics.ascent
        if (width > maxWidth || height > maxHeight) {
            textSize *= minOf(maxWidth / width, maxHeight / height)
            paint.textSize = textSize
            width = paint.measureText(text)
            height = metrics.descent - metrics.ascent
        }
        val baseline = sizePx / 2f - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
        canvas.drawText(text, sizePx / 2f, baseline, paint)
        bitmap
    }.getOrNull()

    // UseKtx：这里是一整段 save/translate/rotate/scale 变换，withTranslation 只能包其中一步。
    @android.annotation.SuppressLint("UseKtx")
    private fun drawGroup(
        canvas: Canvas,
        group: VectorGroup,
        color: Int,
    ) {
        canvas.save()
        canvas.translate(group.translationX + group.pivotX, group.translationY + group.pivotY)
        if (group.rotation != 0f) canvas.rotate(group.rotation)
        if (group.scaleX != 1f || group.scaleY != 1f) canvas.scale(group.scaleX, group.scaleY)
        canvas.translate(-group.pivotX, -group.pivotY)
        if (group.clipPathData.isNotEmpty()) {
            runCatching {
                canvas.clipPath(
                    PathParser().addPathNodes(group.clipPathData).toPath().asAndroidPath(),
                )
            }
        }
        group.forEach { node ->
            when (node) {
                is VectorPath -> drawPath(canvas, node, color)
                is VectorGroup -> drawGroup(canvas, node, color)
            }
        }
        canvas.restore()
    }

    private fun drawPath(
        canvas: Canvas,
        path: VectorPath,
        color: Int,
    ) {
        if (path.pathData.isEmpty()) return
        val androidPath = PathParser().addPathNodes(path.pathData).toPath().asAndroidPath()
        androidPath.fillType = when (path.pathFillType) {
            PathFillType.EvenOdd -> FillType.EVEN_ODD
            else -> FillType.WINDING
        }

        val fill = path.fill
        if (fill != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.color = color
                alpha = (path.fillAlpha.coerceIn(0f, 1f) * 255).toInt()
            }
            canvas.drawPath(androidPath, paint)
        }
        val stroke = path.stroke
        if (stroke != null && path.strokeLineWidth > 0f) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = path.strokeLineWidth
                strokeMiter = path.strokeLineMiter
                strokeCap = when (path.strokeLineCap) {
                    androidx.compose.ui.graphics.StrokeCap.Round -> Paint.Cap.ROUND
                    androidx.compose.ui.graphics.StrokeCap.Square -> Paint.Cap.SQUARE
                    else -> Paint.Cap.BUTT
                }
                strokeJoin = when (path.strokeLineJoin) {
                    androidx.compose.ui.graphics.StrokeJoin.Round -> Paint.Join.ROUND
                    androidx.compose.ui.graphics.StrokeJoin.Bevel -> Paint.Join.BEVEL
                    else -> Paint.Join.MITER
                }
                this.color = color
                alpha = (path.strokeAlpha.coerceIn(0f, 1f) * 255).toInt()
            }
            canvas.drawPath(androidPath, paint)
        }
    }

    private const val DEFAULT_SIZE_PX = 256
    private const val TEXT_FILL = 0.72f
}
