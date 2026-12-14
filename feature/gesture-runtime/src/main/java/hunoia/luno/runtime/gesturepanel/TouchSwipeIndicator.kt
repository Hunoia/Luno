package hunoia.luno.runtime.gesturepanel

import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import hunoia.luno.config.model.SwipeIndicator
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.gesture.bounds
import hunoia.luno.ui.theme.toMarkColor
import kotlin.math.abs
import kotlin.random.Random

private data class IndicatorSafeInsets(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

@Composable
private fun rememberSafeInsets(): IndicatorSafeInsets {
    val context = LocalContext.current
    val screenW = DensityProvider.screenWidthPx
    val screenH = DensityProvider.screenHeightPx
    return remember(context, screenW, screenH) {
        val insets = runCatching {
            context.getSystemService(WindowManager::class.java)
                ?.currentWindowMetrics
                ?.windowInsets
                ?.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                )
        }.getOrNull()
        IndicatorSafeInsets(
            left = (insets?.left ?: 0).toFloat(),
            top = (insets?.top ?: 0).toFloat(),
            right = (insets?.right ?: 0).toFloat(),
            bottom = (insets?.bottom ?: 0).toFloat(),
        )
    }
}

/**
 * 触钮滑动指示器：一条被手指拉出来的屏幕边（不是贴在手指上的图形）。
 *
 * - 只有滑过该触钮的 `slideTriggerDistance` 才出现（轻点不闪）；
 * - 边 = 按钮所在边，DOWN 时固定，底座夹在安全区；
 * - 凸起深度由 DOWN 点 → 手指的总位移驱动，沿边跨度拖尾覆盖两点；
 * - 预设自带大小 / 描边 / 颜色 / 手感；随机在 DOWN 时抽一次并锁定到本次手势；
 * - 5 个渲染族只换剖面 / 纹理，族内小类靠参数调出。
 *
 * 不消费触摸（主 overlay 本身 `FLAG_NOT_TOUCHABLE`），纯绘制。
 */
@Composable
internal fun TouchSwipeIndicator(
    pipeline: GestureSessionPipeline,
    indicator: SwipeIndicator,
    alertLibrary: AlertLibrary = AlertLibrary(),
    onVisibilityChanged: (Boolean) -> Unit,
) {
    val state = pipeline.sideGestureState
    val sourceButton = state.button
    val effectiveButton = state.effectiveButton ?: sourceButton
    val origin = state.origin
    val finger = state.finger
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val screenWidthPx = DensityProvider.screenWidthPx.toFloat()
    val screenHeightPx = DensityProvider.screenHeightPx.toFloat()
    val safe = rememberSafeInsets()

    var visible by remember { mutableStateOf(false) }
    var lastOrigin by remember { mutableStateOf(Offset.Zero) }
    var lastFinger by remember { mutableStateOf(Offset.Zero) }
    var lastEdge by remember { mutableStateOf(SwipeIndicatorEdge.Left) }
    var lastColor by remember { mutableStateOf(Color.White) }
    var lastSecondary by remember { mutableStateOf(Color.White) }
    var lastStroke by remember { mutableStateOf(Color.White) }
    var lastPaletteColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    var phase by remember { mutableFloatStateOf(0f) }
    var lastPreset by remember { mutableStateOf<IndicatorPreset?>(null) }
    // 0 = 完全沉在边里，1 = 完整凸出；出现 / 抬手都靠它收放。
    val reveal = remember { Animatable(0f) }
    // 果冻弹簧状态：位置 / 速度（px/s）。只在 Fluid 族消费，其他族线性。
    var jellyPosition by remember { mutableFloatStateOf(0f) }
    var jellyVelocity by remember { mutableFloatStateOf(0f) }
    // 彗尾方向：+1 = 切向正向，-1 = 切向负向；带迟滞，静止保持上次方向。
    var cometDirection by remember { mutableFloatStateOf(1f) }
    var lastTangent by remember { mutableFloatStateOf(Float.NaN) }

    // DOWN 时抽一次预设，锁定到本次手势结束；MOVE 不会重新随机。
    val activePreset = remember(state.sessionId) {
        if (state.button == null) null else indicator.resolvePreset(Random.nextInt())
    }
    LaunchedEffect(activePreset) {
        if (activePreset != null) lastPreset = activePreset
    }
    val preset = activePreset ?: lastPreset
    // 调色板在 DOWN 时随预设锁定：手势中编辑调色板不会跳色，下次按下再读新值。
    val activePaletteColors = remember(state.sessionId) {
        val paletteId = activePreset?.paletteId ?: return@remember emptyList()
        alertLibrary.indicatorPaletteArgb(paletteId).toIndicatorColors()
    }

    val sessionActive = sourceButton != null &&
        origin.x.isFinite() && origin.y.isFinite() &&
        finger.x.isFinite() && finger.y.isFinite()
    // 只有 Jelly（bounce > 0）才跑弹簧；其他 Fluid 配方走线性凸起。
    val fluidBounce = (preset?.fluid?.bouncePercent ?: 1f).coerceIn(0f, 1f)
    val useSpring = preset?.family == IndicatorFamily.Fluid && fluidBounce > 0.01f
    // 果冻弹簧的目标凸起（px，不含 basePeek）：由「DOWN 点 → 手指」位移驱动，
    // 在会话内跟随 bulge 更新；弹簧循环只读不写。
    var jellyTarget by remember { mutableFloatStateOf(0f) }
    if (sessionActive && preset != null && useSpring) {
        jellyTarget = dragDistance(
            origin,
            finger,
            with(density) { preset.effectiveMaxDragDp.dp.toPx() },
        ) * preset.peekFactor() * fluidBounce
    } else if (!useSpring) {
        jellyTarget = 0f
    }
    LaunchedEffect(sessionActive) {
        if (!sessionActive) {
            jellyTarget = 0f
            jellyVelocity = 0f
            jellyPosition = 0f
            cometDirection = 1f
            lastTangent = Float.NaN
        }
    }

    // 关开关 / 离开组合都必须把全屏窗口收回去；否则 1×1 窗口会永久停在全屏。
    DisposableEffect(Unit) { onDispose { onVisibilityChanged(false) } }
    LaunchedEffect(indicator.enabled) {
        if (!indicator.enabled) {
            visible = false
            reveal.snapTo(0f)
            onVisibilityChanged(false)
        }
    }

    if (!indicator.enabled) return
    if (preset == null) {
        // 有开关但没有可播预设：不画，也不挂全屏窗。
        if (visible) {
            visible = false
            onVisibilityChanged(false)
        }
        return
    }

    val edge = effectiveButton?.let {
        buttonSwipeEdge(it.bounds(), screenWidthPx, screenHeightPx)
    } ?: nearestSwipeEdge(finger, screenWidthPx, screenHeightPx)
    val crossed = sessionActive && sourceButton != null &&
        crossedSwipeThreshold(origin, finger, sourceButton.slideTriggerDistance.toFloat())

    if (sessionActive) {
        lastOrigin = origin
        lastFinger = finger
        lastEdge = edge
        lastPaletteColors = activePaletteColors
        lastColor = when {
            activePaletteColors.isNotEmpty() -> activePaletteColors.first()

            preset.followButtonColor ->
                sourceButton?.colorSpec?.toMarkColor(scheme) ?: scheme.primary

            else -> preset.color.toMarkColor(scheme)
        }
        lastSecondary = when {
            activePaletteColors.isNotEmpty() -> activePaletteColors.last()
            preset.secondaryColor.isUnset -> lastColor
            else -> preset.secondaryColor.toMarkColor(scheme)
        }
        // 未选描边色 = 跟随本体；调色板优先取首色，避免默认勾出一条主题色描边。
        lastStroke = when {
            !preset.strokeColor.isUnset -> preset.strokeColor.toMarkColor(scheme)
            activePaletteColors.isNotEmpty() -> activePaletteColors.first()
            else -> lastColor
        }
    }

    LaunchedEffect(sessionActive, crossed) {
        when {
            crossed -> {
                if (!visible) {
                    // 先放大窗口再置可见：第一帧就是全屏坐标系，不会先画在 1×1 里被裁掉。
                    onVisibilityChanged(true)
                    visible = true
                    reveal.snapTo(0f)
                    reveal.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = preset.effectiveRevealInMs,
                            easing = LinearOutSlowInEasing,
                        ),
                    )
                } else if (reveal.value < 1f) {
                    // 淡出途中又越过阈值：沿同一条时间线淡回来。
                    reveal.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = preset.effectiveRevealInMs,
                            easing = LinearOutSlowInEasing,
                        ),
                    )
                }
            }

            visible -> {
                // 抬手，或仍按着但退回阈值内：缩回边内 + 淡出，不做整条平移回抽。
                reveal.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = preset.effectiveRevealOutMs,
                        easing = FastOutLinearInEasing,
                    ),
                )
                visible = false
                onVisibilityChanged(false)
            }
        }
    }

    // 相位 / 弹簧只在真的会动时逐帧推进：静态预设不白跑帧。
    val fluidParams = preset.fluid
    val waveParams = preset.wave
    val glowParams = preset.glow
    val rippleParams = preset.ripple
    val fluidPulse = (fluidParams?.pulsePercent ?: 0f) > 0.001f
    val springMoving = useSpring && (
        abs(jellyVelocity) > 0.01f ||
            abs(jellyTarget - jellyPosition) > 0.01f
        )
    val animated = when (preset.family) {
        IndicatorFamily.Fluid -> fluidPulse || springMoving
        IndicatorFamily.Wave -> (waveParams?.flowSpeed ?: 0f) > 0.001f
        IndicatorFamily.Glow -> (glowParams?.pulsePercent ?: 0f) > 0.001f
        IndicatorFamily.Ripple -> (rippleParams?.ringSpeed ?: 0f) > 0.001f
        IndicatorFamily.Comet -> true
    }
    LaunchedEffect(visible, animated, preset.family) {
        if (!visible || !animated) return@LaunchedEffect
        var lastFrame = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastFrame != 0L && now > lastFrame) {
                    val dt = (now - lastFrame) / 1_000_000_000f
                    phase += dt
                    // 果冻弹簧逐步逼近手指位移驱动的目标凸起；其他族不推进弹簧。
                    if (preset.family == IndicatorFamily.Fluid) {
                        val params = preset.fluid ?: FluidIndicator()
                        val (position, velocity) = jellySpringStep(
                            position = jellyPosition,
                            velocity = jellyVelocity,
                            target = jellyTarget,
                            stiffness = params.springStiffness,
                            damping = params.springDamping,
                            dt = dt,
                        )
                        jellyPosition = position
                        jellyVelocity = velocity
                    }
                    // 彗尾方向用真实帧间隔判断，避免触摸回报率变化时阈值失真。
                    if (preset.family == IndicatorFamily.Comet) {
                        val tangent = lastEdge.tangentOf(lastFinger)
                        if (!tangent.isFinite()) {
                            lastTangent = Float.NaN
                        } else if (lastTangent.isFinite()) {
                            val velocity = (tangent - lastTangent) / dt
                            cometDirection = cometTailDirection(
                                current = cometDirection,
                                tangentVelocity = velocity,
                                enterThreshold = SwipeIndicatorDefaults.CometEnterThreshold,
                                exitThreshold = SwipeIndicatorDefaults.CometExitThreshold,
                            )
                            lastTangent = tangent
                        } else {
                            lastTangent = tangent
                        }
                    }
                }
                lastFrame = now
            }
        }
    }

    if (!visible) return

    val progress = reveal.value.coerceIn(0f, 1f)
    if (progress <= 0.001f) return

    val sizeScale = preset.effectiveSizePercent / 100f
    val radius = with(density) { (preset.baseRadiusDp() * sizeScale).dp.toPx() }
    val basePeek = with(density) { (preset.basePeekDp() * sizeScale).dp.toPx() }
    val maxDrag = with(density) { preset.effectiveMaxDragDp.dp.toPx() }
    val strokeWidth = with(density) { preset.effectiveStrokeWidthDp.dp.toPx() }
    val bulge = dragDistance(lastOrigin, lastFinger, maxDrag)
    val linearPeek = indicatorPeek(basePeek, bulge, preset.peekFactor()) * progress
    // 果冻族走弹簧位置：峰值 = 弹簧逼近的目标（px），带过冲与回弹；
    // 弹簧刚建立时从线性值起步，避免出现第一帧的跳变。
    val peek = if (useSpring) {
        val springPeek = basePeek + jellyPosition.coerceAtLeast(-basePeek * 0.6f)
        (if (springPeek <= 0.5f) linearPeek else springPeek * (0.72f + 0.28f * progress))
    } else {
        linearPeek
    }
    if (peek <= 0.5f) return

    val frame = edgeFrame(
        edge = lastEdge,
        safeLeft = safe.left,
        safeTop = safe.top,
        safeRight = safe.right,
        safeBottom = safe.bottom,
        screenWidthPx = screenWidthPx,
        screenHeightPx = screenHeightPx,
    )
    val originTangent = lastEdge.tangentOf(lastOrigin)
        .coerceIn(frame.tangentStart, frame.tangentEnd)
    val fingerTangent = lastEdge.tangentOf(lastFinger)
        .coerceIn(frame.tangentStart, frame.tangentEnd)
    val spanRadius = preset.spanRadius(radius)
    val span = dragSpan(
        originTangent = originTangent,
        fingerTangent = fingerTangent,
        radius = spanRadius,
        maxSpan = spanRadius * 2f + maxDrag,
        safeStart = frame.tangentStart,
        safeEnd = frame.tangentEnd,
    )
    val geometry = FluidGeometry(
        preset = preset,
        frame = frame,
        span = span,
        originTangent = originTangent,
        fingerTangent = fingerTangent,
        radius = radius,
        peek = peek,
        alpha = (preset.effectiveOpacityPercent / 100f) * progress,
        color = lastColor,
        secondary = lastSecondary,
        strokeColor = lastStroke,
        strokeWidthPx = strokeWidth,
        phase = phase,
        paletteColors = lastPaletteColors,
        cometDirection = cometDirection,
        jellyStretch = if (useSpring) {
            (
                jellyVelocity / SwipeIndicatorDefaults.JellyStretchDivisor *
                    (preset.fluid?.stretchPercent ?: 1f) *
                    fluidBounce
                ).coerceIn(
                -SwipeIndicatorDefaults.JellyStretchLimit,
                SwipeIndicatorDefaults.JellyStretchLimit,
            )
        } else {
            0f
        },
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawFluid(geometry)
    }
}
