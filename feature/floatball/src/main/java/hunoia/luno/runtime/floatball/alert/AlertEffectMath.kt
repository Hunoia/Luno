package hunoia.luno.runtime.floatball.alert

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import hunoia.luno.config.model.alert.EdgeSweep
import kotlin.math.pow

/**
 * 到达动效的纯几何 / 包络计算。
 *
 * 从 [AlertEffects] 拆出：只依赖 Compose 几何类型与配置模型，不碰窗口、着色器或
 * Android Context，便于单测与复用。渲染层仍留在 AlertEffects。
 */
/** 心形：两个三次贝塞尔花瓣拼成，底部尖角。 */
internal fun heartPath(center: Offset, radius: Float): androidx.compose.ui.graphics.Path = androidx.compose.ui.graphics.Path().apply {
    moveTo(center.x, center.y + radius * 0.85f)
    cubicTo(
        center.x - radius * 1.5f,
        center.y - radius * 0.2f,
        center.x - radius * 0.65f,
        center.y - radius * 1.15f,
        center.x,
        center.y - radius * 0.35f,
    )
    cubicTo(
        center.x + radius * 0.65f,
        center.y - radius * 1.15f,
        center.x + radius * 1.5f,
        center.y - radius * 0.2f,
        center.x,
        center.y + radius * 0.85f,
    )
    close()
}

/** 花瓣：上宽下尖的水滴形。 */
internal fun petalPath(center: Offset, radius: Float): androidx.compose.ui.graphics.Path = androidx.compose.ui.graphics.Path().apply {
    moveTo(center.x, center.y - radius)
    quadraticBezierTo(center.x + radius, center.y - radius * 0.1f, center.x, center.y + radius)
    quadraticBezierTo(center.x - radius, center.y - radius * 0.1f, center.x, center.y - radius)
    close()
}

/** 叶片：上下尖、左右鼓。 */
internal fun leafPath(center: Offset, radius: Float): androidx.compose.ui.graphics.Path = androidx.compose.ui.graphics.Path().apply {
    moveTo(center.x, center.y - radius)
    quadraticBezierTo(center.x + radius * 0.85f, center.y, center.x, center.y + radius)
    quadraticBezierTo(center.x - radius * 0.85f, center.y, center.x, center.y - radius)
    close()
}

/** 正多边形路径（[points] 边形，起点在正上方）。 */
internal fun polygonPath(
    center: Offset,
    radius: Float,
    points: Int,
    rotationDeg: Float,
): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    val startAngle = -Math.PI.toFloat() / 2f + Math.toRadians(rotationDeg.toDouble()).toFloat()
    repeat(points) { i ->
        val angle = startAngle + i * (2f * Math.PI.toFloat() / points)
        val x = center.x + kotlin.math.cos(angle) * radius
        val y = center.y + kotlin.math.sin(angle) * radius
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** 五角星路径：外顶点 [points] 个，内顶点按 [innerRatio] 收缩。 */
internal fun starPath(
    center: Offset,
    radius: Float,
    points: Int,
    innerRatio: Float,
    rotationDeg: Float,
): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    val startAngle = -Math.PI.toFloat() / 2f + Math.toRadians(rotationDeg.toDouble()).toFloat()
    val step = Math.PI.toFloat() / points
    repeat(points * 2) { i ->
        val r = if (i % 2 == 0) radius else radius * innerRatio
        val angle = startAngle + i * step
        val x = center.x + kotlin.math.cos(angle) * r
        val y = center.y + kotlin.math.sin(angle) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** 归一化周长差：环面最小距离（0..0.5）。 */
internal fun perimeterDist(a: Float, b: Float): Float {
    val d = kotlin.math.abs(a - b) % 1f
    return minOf(d, 1f - d)
}

/** 首尾淡入淡出包络：整段时长的 [share] 比例内从 0 升到 1、再从 1 落到 0。 */
internal fun envelopeAt(now: Float, totalMillis: Int, share: Float): Float {
    val fade = (totalMillis * share).coerceAtLeast(1f)
    val inFraction = (now / fade).coerceIn(0f, 1f)
    val outFraction = ((totalMillis - now) / fade).coerceIn(0f, 1f)
    return minOf(inFraction, outFraction)
}

/**
 * 光带剖面：头部 + 单侧拖尾。
 *
 * [form] 的 `tailPercent` 是**弧长**（0–60% 周长），超出即 0——与 AGSL 着色器同口径。
 * 旧实现把它当高斯 sigma，在整圈上铺出一层常亮底光，读起来就是「一圈呼吸光」。
 */
internal fun bandProfile(delta: Float, headFrac: Float, form: EdgeSweep): Float {
    if (delta < headFrac) {
        val k = 1f - delta / headFrac
        return (0.72f + 0.28f * k) * (1f + form.headBoost * k).coerceAtMost(1.6f)
    }
    val tail = form.tailPercent.coerceIn(0, 60) / 100f
    if (tail <= 0.001f) return 0f
    val behind = delta - headFrac
    if (behind >= tail) return 0f
    val k = 1f - behind / tail
    return form.tailAlpha * k.pow(form.tailFalloff.coerceIn(0.5f, 4f))
}
