package hunoia.luno.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.PointerCursorStyle
import hunoia.luno.config.model.PointerTrailStyle
import hunoia.luno.ui.theme.MotionPointerFollow
import hunoia.luno.ui.theme.MotionRipple
import hunoia.luno.ui.theme.overlaySpec
import hunoia.luno.ui.theme.toMarkColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** 指针光标所在窗口属于浮层家族：进场时长跟随应用档位，跟手 / 涟漪不参与。 */
@Composable
fun PointerCursor(
    position: Offset,
    modifier: Modifier = Modifier,
    settings: GestureSettings.Pointer = GestureSettings.Pointer(),
    clickPulseKey: Int = 0,
    /** 预览 / 脉冲窗可按需关闭拖尾；运行时光标保留。 */
    trailEnabled: Boolean = true,
    /** 点击脉冲小窗只画涟漪，不重复画一份光标本体。 */
    pulseOnly: Boolean = false,
) {
    val trailHistory = remember { mutableStateListOf<Offset>() }
    var trailLength by remember { mutableFloatStateOf(0f) }
    var pulse by remember { mutableFloatStateOf(0f) }
    val rippleAnim = remember { Animatable(0f) }
    val entranceAnim = remember { Animatable(0f) }
    val accentColor = MaterialTheme.colorScheme.primary
    val cursorColor = settings.cursorColor.toMarkColor()
    val trailColor = if (settings.trailFollowCursorColor) cursorColor else accentColor
    val trailActive = trailEnabled && settings.trailEnabled
    val entranceSpec = overlaySpec()
    val density = LocalDensity.current
    val renderedPosition by animateOffsetAsState(
        targetValue = position,
        animationSpec = tween(durationMillis = MotionPointerFollow, easing = LinearEasing),
        label = "PointerCursorPosition",
    )
    val baseTrailLengthPx = with(density) {
        (settings.cursorSizeDp.dp * 1.8f).coerceAtMost(72.dp).toPx()
    }
    val trailMaxLengthPx = scaledTrailLength(baseTrailLengthPx, settings.trailLengthScale)
    // 拖尾长度随设置实时变化，但不重启帧循环：否则拖滑杆时历史点会被反复清空。
    val currentTrailMaxLength by rememberUpdatedState(trailMaxLengthPx)
    LaunchedEffect(pulseOnly) {
        if (pulseOnly) {
            entranceAnim.snapTo(1f)
        } else {
            entranceAnim.animateTo(
                1f,
                animationSpec = tween(durationMillis = entranceSpec.durationMillis, easing = LinearEasing),
            )
        }
    }
    // 拖尾按帧推进：移动时拉长，停住后长度缓出收短，尾端沿路径滑入光标。
    LaunchedEffect(trailActive, pulseOnly, density.density) {
        if (!trailActive || pulseOnly) {
            trailHistory.clear()
            trailLength = 0f
            return@LaunchedEffect
        }
        var lastHead = renderedPosition
        var lastFrameNanos = 0L
        var speed = 0f
        // 拖尾收完后不空转帧循环；恢复移动时先重置 lastHead，再保证至少跑一帧。
        var awaitingMove = false
        trailHistory.clear()
        trailHistory.add(lastHead)
        while (true) {
            if (awaitingMove) {
                val resumed = snapshotFlow { renderedPosition }.first { it != lastHead }
                lastHead = resumed
                lastFrameNanos = 0L
                speed = 0f
                trailHistory.clear()
                trailHistory.add(resumed)
                trailLength = 0f
                awaitingMove = false
            }
            val now = withFrameNanos { it }
            val dtMs = if (lastFrameNanos == 0L) 0f else ((now - lastFrameNanos) / 1_000_000f).coerceIn(0f, 50f)
            lastFrameNanos = now
            val maxLength = currentTrailMaxLength
            val head = renderedPosition
            if (head.x.isFinite() && head.y.isFinite() && head != lastHead) {
                val instantSpeed = if (dtMs > 0f) (head - lastHead).getDistance() / (dtMs / 1000f) else 0f
                speed = if (speed == 0f) instantSpeed else smoothTrailSpeed(speed, instantSpeed, dtMs)
                lastHead = head
                trailHistory.add(0, head)
                trimTrailHistory(trailHistory, maxLength)
                trailLength = trailTargetLength(speed, maxLength)
            } else {
                speed = decayTrailSpeed(speed, dtMs)
                trailLength = decayTrailLength(trailLength, dtMs)
                if (trailLength == 0f) {
                    trailHistory.clear()
                    awaitingMove = true
                }
            }
        }
    }
    LaunchedEffect(clickPulseKey) {
        if (clickPulseKey == 0) return@LaunchedEffect
        pulse = 1f
        repeat(8) {
            delay(16)
            pulse *= 0.72f
        }
        pulse = 0f
    }
    LaunchedEffect(clickPulseKey) {
        if (clickPulseKey == 0) return@LaunchedEffect
        rippleAnim.snapTo(0f)
        rippleAnim.animateTo(1f, animationSpec = tween(durationMillis = MotionRipple, easing = LinearEasing))
        rippleAnim.snapTo(0f)
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        if (!renderedPosition.x.isFinite() || !renderedPosition.y.isFinite()) return@Canvas
        val entranceAlpha = if (pulseOnly) 1f else entranceAnim.value
        val visibleAlpha = settings.cursorAlpha * entranceAlpha
        val baseColor = cursorColor.copy(alpha = visibleAlpha)
        val radius = settings.cursorSizeDp.dp.toPx() / 2f *
            (if (pulseOnly) 1f else 0.9f + 0.1f * entranceAnim.value)

        if (!pulseOnly && trailActive) {
            drawTrail(
                history = trailHistory,
                visibleLengthPx = trailLength,
                style = settings.trailStyle,
                color = trailColor,
                // 拖尾透明度独立于光标透明度：光标调淡时尾巴仍可按自己的滑杆显示。
                visibleAlpha = entranceAlpha,
                cursorRadius = radius,
                widthScale = settings.trailWidthScale,
                alphaScale = settings.trailAlpha,
            )
        }
        // 点击瞬间的中心亮闪：比整圈脉冲更克制，也不遮住落点。
        if (pulse > 0f) {
            drawCircle(
                color = baseColor.copy(alpha = baseColor.alpha * pulse * 0.5f),
                radius = radius * 0.9f,
                center = renderedPosition,
            )
        }
        if (!pulseOnly) {
            when (settings.cursorStyle) {
                PointerCursorStyle.RING -> drawRingCursor(
                    renderedPosition,
                    radius,
                    baseColor,
                    visibleAlpha,
                    settings.cursorContrast,
                )

                PointerCursorStyle.RING_DOT -> drawRingDotCursor(
                    renderedPosition,
                    radius,
                    baseColor,
                    visibleAlpha,
                    settings.cursorContrast,
                )

                PointerCursorStyle.CROSSHAIR -> drawCrosshairCursor(
                    renderedPosition,
                    radius,
                    baseColor,
                    visibleAlpha,
                    settings.cursorContrast,
                )

                PointerCursorStyle.DOT -> drawDotCursor(
                    renderedPosition,
                    radius,
                    baseColor,
                    visibleAlpha,
                    settings.cursorContrast,
                )

                PointerCursorStyle.ARROW -> drawArrowCursor(
                    renderedPosition,
                    radius,
                    baseColor,
                    visibleAlpha,
                    settings.cursorContrast,
                )
            }
        }
        if (rippleAnim.value > 0f) {
            val progress = rippleAnim.value
            drawCircle(
                color = baseColor.copy(alpha = baseColor.alpha * (1f - progress) * 0.45f),
                radius = radius * (1f + progress * 3.2f),
                center = renderedPosition,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

/** 拖尾头部透明度：比光标本体淡，不抢落点。 */
private const val TrailHeadAlpha = 0.42f

/** 拖尾头部半宽相对光标半径的比例。 */
private const val TrailHalfWidthRatio = 0.44f

/** 拖尾绘制：先按可见长度裁剪，再平滑、重采样，最后按形态落笔。 */
private fun DrawScope.drawTrail(
    history: List<Offset>,
    visibleLengthPx: Float,
    style: PointerTrailStyle,
    color: Color,
    visibleAlpha: Float,
    cursorRadius: Float,
    widthScale: Float,
    alphaScale: Float,
) {
    val raw = visibleTrailPoints(history, visibleLengthPx)
    if (raw.size < 2) return
    val points = smoothTrailPoints(raw)
    val maxHalfWidth = cursorRadius * TrailHalfWidthRatio * widthScale.coerceIn(0.4f, 2f)
    if (maxHalfWidth <= 0.01f) return
    val headAlpha = visibleAlpha * TrailHeadAlpha * alphaScale.coerceIn(0f, 1f)
    if (headAlpha <= 0.001f) return
    when (style) {
        PointerTrailStyle.RIBBON -> drawRibbon(points, color, headAlpha, maxHalfWidth)

        PointerTrailStyle.GLOW -> {
            // 宽柔光底 + 窄芯：亮色背景上也能看出方向。
            drawRibbon(points, color, headAlpha * 0.32f, maxHalfWidth * 2.1f)
            drawRibbon(points, color, headAlpha * 0.85f, maxHalfWidth * 0.55f)
        }

        PointerTrailStyle.DOTS -> drawDotTrail(points, color, headAlpha, maxHalfWidth)
    }
}

/**
 * 丝带：按弧长等距采样后逐段画四边形。
 * 每段用自己的透明度，弯折 / 回折时渐隐仍沿路径推进，不会像首尾线性渐变那样错位。
 */
private fun DrawScope.drawRibbon(
    points: List<Offset>,
    color: Color,
    headAlpha: Float,
    maxHalfWidth: Float,
) {
    val sampled = resampleTrailPoints(points, spacingPx = 2.dp.toPx(), maxPoints = 56)
    if (sampled.size < 2) return
    val total = trailPathLength(sampled)
    if (total < 1f) return
    val quad = Path()
    var travelled = 0f
    for (index in 0 until sampled.lastIndex) {
        val start = sampled[index]
        val end = sampled[index + 1]
        val segment = (end - start).getDistance()
        if (segment <= 0.01f) continue
        val startProgress = (travelled / total).coerceIn(0f, 1f)
        val endProgress = ((travelled + segment) / total).coerceIn(0f, 1f)
        val startNormal = trailNormal(sampled, index)
        val endNormal = trailNormal(sampled, index + 1)
        val startHalfWidth = maxHalfWidth * trailWidthAt(startProgress)
        val endHalfWidth = maxHalfWidth * trailWidthAt(endProgress)
        if (startHalfWidth > 0.01f || endHalfWidth > 0.01f) {
            quad.reset()
            quad.moveTo(start.x + startNormal.x * startHalfWidth, start.y + startNormal.y * startHalfWidth)
            quad.lineTo(end.x + endNormal.x * endHalfWidth, end.y + endNormal.y * endHalfWidth)
            quad.lineTo(end.x - endNormal.x * endHalfWidth, end.y - endNormal.y * endHalfWidth)
            quad.lineTo(start.x - startNormal.x * startHalfWidth, start.y - startNormal.y * startHalfWidth)
            quad.close()
            val alpha = headAlpha * trailAlphaAt((startProgress + endProgress) / 2f)
            if (alpha > 0.001f) drawPath(quad, color.copy(alpha = alpha))
        }
        travelled += segment
    }
}

/** 圆点拖尾：沿路径等距撒逐渐变小、变淡的圆点。 */
private fun DrawScope.drawDotTrail(
    points: List<Offset>,
    color: Color,
    headAlpha: Float,
    maxHalfWidth: Float,
) {
    val spacing = (maxHalfWidth * 1.15f).coerceAtLeast(3.dp.toPx())
    val sampled = resampleTrailPoints(points, spacingPx = spacing, maxPoints = 24)
    if (sampled.size < 2) return
    val total = trailPathLength(sampled)
    if (total < 1f) return
    var travelled = 0f
    sampled.forEachIndexed { index, point ->
        val progress = (travelled / total).coerceIn(0f, 1f)
        val dotRadius = maxHalfWidth * 0.55f * (0.35f + trailWidthAt(progress))
        val alpha = headAlpha * trailAlphaAt(progress)
        if (dotRadius > 0.1f && alpha > 0.001f) {
            drawCircle(color.copy(alpha = alpha), dotRadius, point)
        }
        if (index < sampled.lastIndex) travelled += (sampled[index + 1] - point).getDistance()
    }
}

/** 路径法线：用前后点求切线，末点复用前一段方向。 */
private fun trailNormal(points: List<Offset>, index: Int): Offset {
    val previous = points[(index - 1).coerceAtLeast(0)]
    val next = points[(index + 1).coerceAtMost(points.lastIndex)]
    val tangent = next - previous
    val length = tangent.getDistance()
    val direction = if (length > 0.0001f) tangent / length else Offset(1f, 0f)
    return Offset(-direction.y, direction.x)
}

/** 光标线条外沿宽度：随光标大小轻微缩放，大光标不会显得线太细。 */
private fun DrawScope.cursorEdgeWidth(radius: Float): Float = maxOf(2.dp.toPx(), radius * 0.12f)

/** 深色对比外沿：亮色背景上白描边会消失，这一层兜住轮廓。 */
private fun DrawScope.drawContrastRing(
    center: Offset,
    radius: Float,
    visibleAlpha: Float,
    width: Float,
) {
    drawCircle(
        color = Color.Black.copy(alpha = 0.32f * visibleAlpha),
        radius = radius,
        center = center,
        style = Stroke(width = width),
    )
}

/** 圆环：单层圆环 + 白色细边，中心留空，不加刻度。 */
private fun DrawScope.drawRingCursor(
    center: Offset,
    radius: Float,
    baseColor: Color,
    visibleAlpha: Float,
    contrast: Boolean,
) {
    val edgeWidth = cursorEdgeWidth(radius)
    if (contrast) drawContrastRing(center, radius, visibleAlpha, edgeWidth * 1.7f)
    drawCircle(
        color = Color.White.copy(alpha = 0.92f * visibleAlpha),
        radius = radius,
        center = center,
        style = Stroke(width = edgeWidth),
    )
    drawCircle(
        color = baseColor,
        radius = radius,
        center = center,
        style = Stroke(width = edgeWidth * 0.62f),
    )
}

/** 圆环 + 中心点：环给范围，点给精确落点。 */
private fun DrawScope.drawRingDotCursor(
    center: Offset,
    radius: Float,
    baseColor: Color,
    visibleAlpha: Float,
    contrast: Boolean,
) {
    drawRingCursor(center, radius, baseColor, visibleAlpha, contrast)
    val dotRadius = radius * 0.28f
    if (contrast) {
        drawCircle(
            color = Color.Black.copy(alpha = 0.32f * visibleAlpha),
            radius = dotRadius * 1.35f,
            center = center,
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = 0.92f * visibleAlpha),
        radius = dotRadius * 1.12f,
        center = center,
    )
    drawCircle(color = baseColor, radius = dotRadius, center = center)
}

/** 准星：四向短臂，不画外环，中心留空，和圆环拉开轮廓差异。 */
private fun DrawScope.drawCrosshairCursor(
    center: Offset,
    radius: Float,
    baseColor: Color,
    visibleAlpha: Float,
    contrast: Boolean,
) {
    val edgeWidth = cursorEdgeWidth(radius)
    val inner = radius * 0.25f
    val outer = radius * 0.92f
    val arms = listOf(
        Offset(center.x, center.y - inner) to Offset(center.x, center.y - outer),
        Offset(center.x, center.y + inner) to Offset(center.x, center.y + outer),
        Offset(center.x - inner, center.y) to Offset(center.x - outer, center.y),
        Offset(center.x + inner, center.y) to Offset(center.x + outer, center.y),
    )
    arms.forEach { (start, end) ->
        if (contrast) {
            drawLine(
                color = Color.Black.copy(alpha = 0.32f * visibleAlpha),
                start = start,
                end = end,
                strokeWidth = edgeWidth * 1.7f,
                cap = StrokeCap.Round,
            )
        }
        drawLine(
            color = Color.White.copy(alpha = 0.92f * visibleAlpha),
            start = start,
            end = end,
            strokeWidth = edgeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = baseColor,
            start = start,
            end = end,
            strokeWidth = edgeWidth * 0.62f,
            cap = StrokeCap.Round,
        )
    }
}

/** 圆点：白底 + 主色芯，去掉黑圈，保留最小体积。 */
private fun DrawScope.drawDotCursor(
    center: Offset,
    radius: Float,
    baseColor: Color,
    visibleAlpha: Float,
    contrast: Boolean,
) {
    if (contrast) {
        drawCircle(
            color = Color.Black.copy(alpha = 0.32f * visibleAlpha),
            radius = radius * 0.62f,
            center = center,
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = 0.92f * visibleAlpha),
        radius = radius * 0.56f,
        center = center,
    )
    drawCircle(
        color = baseColor,
        radius = radius * 0.38f,
        center = center,
    )
}

/** 经典箭头：尖端就是点击落点，箭身向右下展开。 */
private fun DrawScope.drawArrowCursor(
    center: Offset,
    radius: Float,
    baseColor: Color,
    visibleAlpha: Float,
    contrast: Boolean,
) {
    val edgeWidth = cursorEdgeWidth(radius)
    val path = arrowCursorPath(center, radius)
    if (contrast) {
        drawPath(
            path = path,
            color = Color.Black.copy(alpha = 0.32f * visibleAlpha),
            style = Stroke(width = edgeWidth * 1.7f, join = StrokeJoin.Round),
        )
    }
    drawPath(path = path, color = Color.White.copy(alpha = 0.92f * visibleAlpha))
    drawPath(
        path = path,
        color = baseColor,
        style = Stroke(width = edgeWidth * 0.62f, join = StrokeJoin.Round),
    )
}

/** 箭头轮廓：坐标以光标半径为 1 个单位，尖端在 (0, 0)。 */
private fun arrowCursorPath(center: Offset, radius: Float): Path {
    fun point(x: Float, y: Float) = Offset(center.x + x * radius, center.y + y * radius)
    val tip = point(0f, 0f)
    val leftBottom = point(0f, 2.15f)
    val notchLeft = point(0.52f, 1.68f)
    val tailLeft = point(0.95f, 2.48f)
    val tailRight = point(1.25f, 2.34f)
    val notchRight = point(0.86f, 1.55f)
    val wingRight = point(1.62f, 1.55f)
    return Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(leftBottom.x, leftBottom.y)
        lineTo(notchLeft.x, notchLeft.y)
        lineTo(tailLeft.x, tailLeft.y)
        lineTo(tailRight.x, tailRight.y)
        lineTo(notchRight.x, notchRight.y)
        lineTo(wingRight.x, wingRight.y)
        close()
    }
}
