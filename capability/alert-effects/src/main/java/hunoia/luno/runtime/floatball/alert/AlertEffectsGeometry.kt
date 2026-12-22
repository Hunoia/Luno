package hunoia.luno.runtime.floatball.alert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import hunoia.luno.config.model.alert.BandPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** 路径采样：周长 / 左竖线 / 上横线；竖横线的另一半由 [mirrorBandPoint] 镜像。 */
internal fun bandPoint(
    path: BandPath,
    fraction: Float,
    size: Size,
    inset: Float,
    perimeter: EdgePerimeter?,
): Offset = when (path) {
    BandPath.Perimeter -> perimeter?.point(fraction) ?: Offset.Zero
    BandPath.Vertical -> Offset(inset, inset + fraction * (size.height - inset * 2f))
    BandPath.Horizontal -> Offset(inset + fraction * (size.width - inset * 2f), inset)
}

internal fun mirrorBandPoint(point: Offset, path: BandPath, size: Size): Offset = when (path) {
    BandPath.Perimeter -> point
    BandPath.Vertical -> Offset(size.width - point.x, point.y)
    BandPath.Horizontal -> Offset(point.x, size.height - point.y)
}

/** 沿拖尾方向、头部后方的弧长距离（0 = 头部所在点）。 */
internal fun headDelta(head: Float, fraction: Float, reverse: Boolean): Float {
    val signed = if (reverse) fraction - head else head - fraction
    return ((signed % 1f) + 1f) % 1f
}

/**
 * CPU 描边也吃 [hardness]：硬度越低向外多铺两层柔光。
 *
 * 着色器用 `exp(-pow(inward, hardness))` 做径向衰减，CPU 单条描边做不到，
 * 于是用「主描边 + 两层半透明外扩」近似；否则同一层换后端会换观感。
 */
internal fun DrawScope.drawSoftLine(
    start: Offset,
    end: Offset,
    color: Color,
    alpha: Float,
    widthPx: Float,
    hardness: Float,
) {
    val a = alpha.coerceIn(0f, 1f)
    if (a <= 0.004f) return
    val width = widthPx.coerceAtLeast(1f)
    drawLine(
        color = color.copy(alpha = a),
        start = start,
        end = end,
        strokeWidth = width,
        cap = StrokeCap.Round,
    )
    val soft = ((4f - hardness.coerceIn(1f, 4f)) / 3f).coerceIn(0f, 1f)
    if (soft <= 0.01f) return
    drawLine(
        color = color.copy(alpha = a * 0.3f * soft),
        start = start,
        end = end,
        strokeWidth = width * 1.9f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color.copy(alpha = a * 0.14f * soft),
        start = start,
        end = end,
        strokeWidth = width * 2.9f,
        cap = StrokeCap.Round,
    )
}

internal class EdgePerimeter(
    private val size: Size,
    private val inset: Float,
    cornerRadius: Float,
) {
    private val w = size.width - inset * 2
    private val h = size.height - inset * 2
    private val r = cornerRadius.coerceAtMost(minOf(w, h) / 2f)
    private val sx = (w / 2f - r).coerceAtLeast(0f)
    private val sy = (h / 2f - r).coerceAtLeast(0f)
    private val arc = (PI.toFloat() / 2f) * r
    private val total: Float = 4f * sx + 4f * sy + 2f * PI.toFloat() * r

    /** 周长（px），拖尾长度按它折算比例。 */
    val length: Float get() = total

    fun point(fraction: Float): Offset {
        val x = ((fraction - fraction.toInt()).let { if (it < 0f) it + 1f else it })
        var d = x * total
        val left = inset
        val right = size.width - inset
        val top = inset
        val bottom = size.height - inset
        val seg0 = 2f * sx
        if (d < seg0) return Offset(left + r + d, top)
        d -= seg0
        if (d < arc) {
            val a = -PI.toFloat() / 2f + d / arc * (PI.toFloat() / 2f)
            return Offset(right - r + r * cos(a), top + r + r * sin(a))
        }
        d -= arc
        val seg2 = 2f * sy
        if (d < seg2) return Offset(right, top + r + d)
        d -= seg2
        if (d < arc) {
            val a = d / arc * (PI.toFloat() / 2f)
            return Offset(right - r + r * cos(a), bottom - r + r * sin(a))
        }
        d -= arc
        val seg4 = 2f * sx
        if (d < seg4) return Offset(right - r - d, bottom)
        d -= seg4
        if (d < arc) {
            val a = PI.toFloat() / 2f + d / arc * (PI.toFloat() / 2f)
            return Offset(left + r + r * cos(a), bottom - r + r * sin(a))
        }
        d -= arc
        val seg6 = 2f * sy
        if (d < seg6) return Offset(left, bottom - r - d)
        d -= seg6
        val a = PI.toFloat() + (d / arc).coerceIn(0f, 1f) * (PI.toFloat() / 2f)
        return Offset(left + r + r * cos(a), top + r + r * sin(a))
    }
}
