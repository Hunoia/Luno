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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.config.model.CometIndicator
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.GlowIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import hunoia.luno.config.model.RippleIndicator
import hunoia.luno.config.model.SwipeIndicator
import hunoia.luno.config.model.WaveIndicator
import hunoia.luno.gesture.bounds
import hunoia.luno.ui.theme.toMarkColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** 触钮所在屏幕边（决定流体从哪条边鼓出来）。 */
internal enum class SwipeIndicatorEdge { Left, Right, Top, Bottom }

/**
 * 一条边的局部坐标系：切向坐标 + 向内深度。
 *
 * [edgeOrigin] 是切向 0 点的屏幕坐标；[point] 把「沿边 t、向内 d」换算成屏幕坐标。
 * 切向坐标对左右边是 y、对上下边是 x，[tangentStart]/[tangentEnd] 是安全区范围。
 */
internal data class EdgeFrame(
    val edgeOrigin: Offset,
    val along: Offset,
    val inward: Offset,
    val tangentStart: Float,
    val tangentEnd: Float,
) {
    fun point(tangent: Float, depth: Float): Offset = edgeOrigin + along * tangent + inward * depth
}

internal fun edgeFrame(
    edge: SwipeIndicatorEdge,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
    screenWidthPx: Float,
    screenHeightPx: Float,
): EdgeFrame {
    // 安全区可能被异常 inset 挤压到负值；切向区间必须有序，否则 coerceIn 会抛异常。
    val verticalStart = minOf(safeTop, screenHeightPx - safeBottom)
    val verticalEnd = maxOf(safeTop, screenHeightPx - safeBottom)
    val horizontalStart = minOf(safeLeft, screenWidthPx - safeRight)
    val horizontalEnd = maxOf(safeLeft, screenWidthPx - safeRight)
    return when (edge) {
        SwipeIndicatorEdge.Left -> EdgeFrame(
            edgeOrigin = Offset(safeLeft, 0f),
            along = Offset(0f, 1f),
            inward = Offset(1f, 0f),
            tangentStart = verticalStart,
            tangentEnd = verticalEnd,
        )

        SwipeIndicatorEdge.Right -> EdgeFrame(
            edgeOrigin = Offset(screenWidthPx - safeRight, 0f),
            along = Offset(0f, 1f),
            inward = Offset(-1f, 0f),
            tangentStart = verticalStart,
            tangentEnd = verticalEnd,
        )

        SwipeIndicatorEdge.Top -> EdgeFrame(
            edgeOrigin = Offset(0f, safeTop),
            along = Offset(1f, 0f),
            inward = Offset(0f, 1f),
            tangentStart = horizontalStart,
            tangentEnd = horizontalEnd,
        )

        SwipeIndicatorEdge.Bottom -> EdgeFrame(
            edgeOrigin = Offset(0f, screenHeightPx - safeBottom),
            along = Offset(1f, 0f),
            inward = Offset(0f, -1f),
            tangentStart = horizontalStart,
            tangentEnd = horizontalEnd,
        )
    }
}

internal fun SwipeIndicatorEdge.tangentOf(point: Offset): Float = when (this) {
    SwipeIndicatorEdge.Left, SwipeIndicatorEdge.Right -> point.y
    SwipeIndicatorEdge.Top, SwipeIndicatorEdge.Bottom -> point.x
}

/** 手指离哪条屏幕边最近（没有按钮 bounds 时的兜底）。 */
internal fun nearestSwipeEdge(
    center: Offset,
    screenWidthPx: Float,
    screenHeightPx: Float,
): SwipeIndicatorEdge {
    val left = center.x
    val right = screenWidthPx - center.x
    val top = center.y
    val bottom = screenHeightPx - center.y
    val min = minOf(left, right, top, bottom)
    return when (min) {
        left -> SwipeIndicatorEdge.Left
        right -> SwipeIndicatorEdge.Right
        top -> SwipeIndicatorEdge.Top
        else -> SwipeIndicatorEdge.Bottom
    }
}

/**
 * 指示器跟随 **按钮所在边**，不是手指的即时最近边。
 *
 * 触钮是边缘触区，镜像钮用镜像后的 bounds；拖动中不换边，避免手指靠近角时
 * 指示器整条翻转。
 */
internal fun buttonSwipeEdge(
    bounds: Rect,
    screenWidthPx: Float,
    screenHeightPx: Float,
): SwipeIndicatorEdge {
    val left = bounds.left
    val right = screenWidthPx - bounds.right
    val top = bounds.top
    val bottom = screenHeightPx - bounds.bottom
    val min = minOf(left, right, top, bottom)
    return when (min) {
        left -> SwipeIndicatorEdge.Left
        right -> SwipeIndicatorEdge.Right
        top -> SwipeIndicatorEdge.Top
        else -> SwipeIndicatorEdge.Bottom
    }
}

/**
 * 凸起量由「DOWN 点 → 手指」的总位移驱动（各向同性）。
 *
 * 沿边滑动也会持续把边拉出来；超过 [maxDragPx] 后不再变深，避免长距离拖动时
 * 流体铺满半个屏幕。
 */
internal fun dragDistance(origin: Offset, finger: Offset, maxDragPx: Float): Float {
    if (!origin.x.isFinite() || !origin.y.isFinite()) return 0f
    if (!finger.x.isFinite() || !finger.y.isFinite()) return 0f
    val distance = hypot(finger.x - origin.x, finger.y - origin.y)
    if (!distance.isFinite()) return 0f
    return distance.coerceIn(0f, maxDragPx.coerceAtLeast(0f))
}

/** 本体从安全区边向内的凸起深度。 */
internal fun indicatorPeek(basePeek: Float, bulge: Float, factor: Float): Float = (basePeek + bulge * factor).coerceAtLeast(0f)

/**
 * 果冻弹簧：欠阻尼二阶系统的一步积分。
 *
 * [position] 是当前凸起（0–1 归一化后的目标值附近震荡），[velocity] 是变化率（每秒），
 * [target] 是手指位移驱动的目标凸起，[stiffness] 越大回弹越快，[damping] 越小过冲越大。
 * 返回 (新位置, 新速度)。dt 出界（> 100ms / < 0）时按零步长处理，避免恢复期爆炸。
 */
internal fun jellySpringStep(
    position: Float,
    velocity: Float,
    target: Float,
    stiffness: Float,
    damping: Float,
    dt: Float,
): Pair<Float, Float> {
    if (!dt.isFinite() || dt <= 0f || dt > 0.1f) return position to velocity
    val k = stiffness.coerceIn(40f, 400f)
    val c = damping.coerceIn(4f, 30f)
    val acceleration = (target - position) * k - velocity * c
    val newVelocity = velocity + acceleration * dt
    val newPosition = position + newVelocity * dt
    return newPosition to newVelocity
}

/**
 * 彗尾方向迟滞：手指沿边切向速度（px/s）超过 [enterThreshold] 才换向，
 * 低于 [exitThreshold] 保持上次方向。返回 +1（切向正向）或 -1（切向负向）。
 */
internal fun cometTailDirection(
    current: Float,
    tangentVelocity: Float,
    enterThreshold: Float,
    exitThreshold: Float,
): Float {
    val enter = enterThreshold.coerceAtLeast(exitThreshold + 1f)
    return when {
        tangentVelocity > enter -> 1f
        tangentVelocity < -enter -> -1f
        abs(tangentVelocity) < exitThreshold.coerceAtLeast(0f) -> current
        else -> current
    }
}

internal data class DragSpan(val start: Float, val end: Float) {
    val length: Float get() = (end - start).coerceAtLeast(0f)
}

/**
 * 沿边跨度：覆盖 DOWN 点与当前点并各扩出一个基准半径，形成拖尾；
 * 再限制最大拉伸并夹进安全区，避免快速滑动时拉成一条长带或压到系统栏。
 */
internal fun dragSpan(
    originTangent: Float,
    fingerTangent: Float,
    radius: Float,
    maxSpan: Float,
    safeStart: Float,
    safeEnd: Float,
): DragSpan {
    val safeLo = minOf(safeStart, safeEnd)
    val safeHi = maxOf(safeStart, safeEnd)
    val from = minOf(originTangent, fingerTangent)
    val to = maxOf(originTangent, fingerTangent)
    var start = from - radius
    var end = to + radius
    val cap = maxSpan.coerceAtLeast(1f)
    if (end - start > cap) {
        val center = (start + end) / 2f
        start = center - cap / 2f
        end = center + cap / 2f
    }
    if (start < safeLo) {
        end += safeLo - start
        start = safeLo
    }
    if (end > safeHi) {
        start -= end - safeHi
        end = safeHi
    }
    if (start < safeLo) start = safeLo
    if (end < start) end = start
    return DragSpan(start, end)
}

/** 各族基准半径（dp），再乘预设「大小」百分比。 */
internal fun IndicatorPreset.baseRadiusDp(): Float = when (family) {
    IndicatorFamily.Fluid -> 64f + (fluid?.tipPercent ?: 0f).coerceIn(0f, 1f) * 8f
    IndicatorFamily.Wave -> 80f
    IndicatorFamily.Glow -> 92f
    IndicatorFamily.Ripple -> 76f
    IndicatorFamily.Comet -> 72f
}

/** 刚出现时的最小凸起（dp）：手指还没动也能看出反馈。 */
internal fun IndicatorPreset.basePeekDp(): Float = when (family) {
    IndicatorFamily.Fluid -> 18f - (fluid?.tipPercent ?: 0f).coerceIn(0f, 1f) * 10f
    else -> 8f
}

/** 位移 → 凸起深度的比例（Fluid 的 bulgePercent 在这里生效）。 */
internal fun IndicatorPreset.peekFactor(): Float = when (family) {
    IndicatorFamily.Fluid -> {
        val params = fluid ?: FluidIndicator()
        (0.5f + params.tipPercent.coerceIn(0f, 1f) * 0.1f) * params.bulgePercent
    }

    IndicatorFamily.Wave -> 0.55f

    IndicatorFamily.Glow -> 0.72f

    IndicatorFamily.Ripple -> 0.5f

    IndicatorFamily.Comet -> 0.6f
}

/** 拖尾跨度倍率：Comet 用自己的尾长，Fluid 保持短横条。 */
internal fun IndicatorPreset.spanRadius(radius: Float): Float = radius * when (family) {
    IndicatorFamily.Fluid -> {
        val params = fluid ?: FluidIndicator()
        params.spanPercent * (0.55f + params.tipPercent.coerceIn(0f, 1f) * 0.45f)
    }

    IndicatorFamily.Wave -> 1f

    IndicatorFamily.Glow -> 0.95f

    IndicatorFamily.Ripple -> 1f

    IndicatorFamily.Comet -> (comet?.tailPercent ?: 1.6f)
}

/**
 * 波浪剖面的深度：以手指位置为峰，向跨度两端平滑收敛，再叠一层正弦起伏。
 *
 * 是「贴着边的一条液面」而不是独立图形：两端深度自动回到 0，永远接在边上。
 */
internal fun waveDepth(
    tangent: Float,
    fingerTangent: Float,
    spanStart: Float,
    spanEnd: Float,
    peek: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
): Float {
    val halfLeft = (fingerTangent - spanStart).coerceAtLeast(1f)
    val halfRight = (spanEnd - fingerTangent).coerceAtLeast(1f)
    val k = if (tangent <= fingerTangent) {
        (tangent - fingerTangent) / halfLeft
    } else {
        (tangent - fingerTangent) / halfRight
    }
    val bell = cos(k * PI.toFloat() / 2f).coerceIn(0f, 1f)
    val shape = bell * bell
    val wobble = sin(tangent / wavelength.coerceAtLeast(1f) * 2f * PI.toFloat() + phase * 2.6f) *
        amplitude * shape
    return (peek * shape + wobble).coerceIn(0f, peek * 1.15f)
}

/** 是否已滑过该触钮的滑动触发距离（px）；点按不亮指示条。 */
internal fun crossedSwipeThreshold(
    origin: Offset,
    finger: Offset,
    triggerDistancePx: Float,
): Boolean {
    if (!origin.x.isFinite() || !origin.y.isFinite()) return false
    if (!finger.x.isFinite() || !finger.y.isFinite()) return false
    val dx = finger.x - origin.x
    val dy = finger.y - origin.y
    return dx * dx + dy * dy >= triggerDistancePx * triggerDistancePx
}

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

    val sessionActive = sourceButton != null &&
        origin.x.isFinite() && origin.y.isFinite() &&
        finger.x.isFinite() && finger.y.isFinite()
    // 果冻弹簧的目标凸起（px，不含 basePeek）：由「DOWN 点 → 手指」位移驱动，
    // 在会话内跟随 bulge 更新；弹簧循环只读不写。
    var jellyTarget by remember { mutableFloatStateOf(0f) }
    if (sessionActive && preset != null) {
        jellyTarget = dragDistance(
            origin,
            finger,
            with(density) { preset.effectiveMaxDragDp.dp.toPx() },
        ) * preset.peekFactor()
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
        lastColor = if (preset.followButtonColor) {
            sourceButton?.colorSpec?.toMarkColor(scheme) ?: scheme.primary
        } else {
            preset.color.toMarkColor(scheme)
        }
        lastSecondary = if (preset.secondaryColor.isUnset) {
            lastColor
        } else {
            preset.secondaryColor.toMarkColor(scheme)
        }
        // 未选描边色 = 跟随本体，避免默认勾出一条主题色描边。
        lastStroke = if (preset.strokeColor.isUnset) {
            lastColor
        } else {
            preset.strokeColor.toMarkColor(scheme)
        }
    }

    LaunchedEffect(sessionActive, crossed) {
        if (crossed) {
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
            }
        } else if (!sessionActive && visible) {
            // 缩回边内 + 淡出，不做整条平移回抽。
            reveal.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = preset.effectiveRevealOutMs,
                    easing = FastOutLinearInEasing,
                ),
            )
            visible = false
            onVisibilityChanged(false)
        } else if (visible && reveal.value < 1f) {
            // 淡出途中又按下（还没过阈值）：立刻收起，别留半透明的残影。
            reveal.snapTo(0f)
            visible = false
            onVisibilityChanged(false)
        }
    }

    // 只有连续动画族需要相位；Fluid / Glow 静态时不白重组。
    val animated = preset.family == IndicatorFamily.Wave ||
        preset.family == IndicatorFamily.Ripple ||
        preset.family == IndicatorFamily.Comet ||
        preset.family == IndicatorFamily.Fluid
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
                        val target = jellyTarget
                        val (position, velocity) = jellySpringStep(
                            position = jellyPosition,
                            velocity = jellyVelocity,
                            target = target,
                            stiffness = 260f,
                            damping = 13f,
                            dt = dt,
                        )
                        jellyPosition = position
                        jellyVelocity = velocity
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
    val peek = if (preset.family == IndicatorFamily.Fluid) {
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
    // 彗尾方向迟滞：由手指切向速度驱动换向；弹簧帧之间用相位时钟近似速度。
    if (preset.family == IndicatorFamily.Comet) {
        val tangent = lastEdge.tangentOf(lastFinger)
        if (!tangent.isFinite()) {
            // no-op
        } else if (lastTangent.isFinite()) {
            val velocity = (tangent - lastTangent) / 0.016f
            cometDirection = cometTailDirection(
                current = cometDirection,
                tangentVelocity = velocity,
                enterThreshold = 0.6f,
                exitThreshold = 0.05f,
            )
            lastTangent = tangent
        } else {
            lastTangent = tangent
        }
    } else {
        lastTangent = Float.NaN
        cometDirection = 1f
    }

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
        cometDirection = cometDirection,
        jellyStretch = if (preset.family == IndicatorFamily.Fluid) {
            (jellyVelocity / 900f).coerceIn(-0.35f, 0.35f)
        } else {
            0f
        },
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawFluid(geometry)
    }
}

private data class FluidGeometry(
    val preset: IndicatorPreset,
    val frame: EdgeFrame,
    val span: DragSpan,
    val originTangent: Float,
    val fingerTangent: Float,
    val radius: Float,
    val peek: Float,
    val alpha: Float,
    val color: Color,
    val secondary: Color,
    val strokeColor: Color,
    val strokeWidthPx: Float,
    val phase: Float,
    /** 彗尾方向：+1 = 切向正向，-1 = 切向负向。 */
    val cometDirection: Float = 1f,
    /** 果冻挤压量（-0.35–0.35）：速度越快肩部越被拉宽 / 压窄。 */
    val jellyStretch: Float = 0f,
)

private const val TwoPi = (PI * 2).toFloat()

private fun Path.lineTo(point: Offset) = lineTo(point.x, point.y)

private fun Path.moveTo(point: Offset) = moveTo(point.x, point.y)

private fun Path.cubicTo(control1: Offset, control2: Offset, end: Offset) = cubicTo(control1.x, control1.y, control2.x, control2.y, end.x, end.y)

/** 通用流体剖面：tip=0 是平顶胶囊，tip=1 收成水滴尖。 */
private fun fluidBody(g: FluidGeometry, peek: Float = g.peek): Path {
    val params = g.preset.fluid ?: FluidIndicator()
    val tip = params.tipPercent.coerceIn(0f, 1f)
    // 果冻挤压：速度越快肩部沿切向被拉宽（正）/ 压窄（负），高度由弹簧峰值补偿，
    // 保住「体积感」——拉宽时略压扁，压窄时略拔高。
    val stretch = if (g.preset.family == IndicatorFamily.Fluid) g.jellyStretch.coerceIn(-0.35f, 0.35f) else 0f
    val shoulder = (
        g.radius * params.shoulderPercent.coerceIn(0.1f, 1f) * (1f + stretch)
        ).coerceAtLeast(1f)
    val squash = 1f - stretch * 0.55f
    val bodyPeek = peek * squash
    val corner = (bodyPeek * params.cornerPercent.coerceIn(0f, 1f)).coerceAtLeast(1f)
    val finger = g.fingerTangent
    val start = g.span.start
    val end = g.span.end
    val p = bodyPeek
    return Path().apply {
        moveTo(g.frame.point(start, 0f))
        if (corner > 0.5f && tip < 0.95f) {
            lineTo(g.frame.point(start, p - corner))
            quadraticBezierTo(
                g.frame.point(start, p).x,
                g.frame.point(start, p).y,
                g.frame.point(start + corner, p).x,
                g.frame.point(start + corner, p).y,
            )
        } else {
            lineTo(g.frame.point(start, p))
        }
        val spread = shoulder * (1f - tip * 0.4f)
        val leftShoulder = (finger - spread).coerceAtLeast(start)
        val rightShoulder = (finger + spread).coerceAtMost(end)
        lineTo(g.frame.point(leftShoulder, p))
        cubicTo(
            g.frame.point(finger - shoulder * 0.25f, p * (0.9f + 0.1f * tip)),
            g.frame.point(finger - shoulder * 0.05f, p),
            g.frame.point(finger, p),
        )
        cubicTo(
            g.frame.point(finger + shoulder * 0.05f, p),
            g.frame.point(finger + shoulder * 0.25f, p * (0.9f + 0.1f * tip)),
            g.frame.point(rightShoulder, p),
        )
        lineTo(g.frame.point(end - corner, p))
        if (corner > 0.5f && tip < 0.95f) {
            quadraticBezierTo(
                g.frame.point(end, p).x,
                g.frame.point(end, p).y,
                g.frame.point(end, p - corner).x,
                g.frame.point(end, p - corner).y,
            )
        }
        lineTo(g.frame.point(end, 0f))
        close()
    }
}

/** 贴边的一条窄带：Glow / Neon 的实体。 */
private fun edgeBandPath(g: FluidGeometry, height: Float): Path {
    val inset = (g.radius * 0.15f).coerceAtLeast(1f)
    val start = (g.span.start + inset).coerceAtMost(g.fingerTangent)
    val end = (g.span.end - inset).coerceAtLeast(g.fingerTangent)
    val h = height.coerceAtLeast(1f)
    return Path().apply {
        moveTo(g.frame.point(start, 0f))
        lineTo(g.frame.point(start, h * 0.5f))
        quadraticBezierTo(
            g.frame.point(start, h).x,
            g.frame.point(start, h).y,
            g.frame.point(start + inset * 0.5f, h).x,
            g.frame.point(start + inset * 0.5f, h).y,
        )
        lineTo(g.frame.point(end - inset * 0.5f, h))
        quadraticBezierTo(
            g.frame.point(end, h).x,
            g.frame.point(end, h).y,
            g.frame.point(end, h * 0.5f).x,
            g.frame.point(end, h * 0.5f).y,
        )
        lineTo(g.frame.point(end, 0f))
        close()
    }
}

/**
 * 光刃：`taperPercent` 是真刀形——指尖侧收出锐尖（刃尖），反向渐细成刃尾；
 * `height` 是刃根厚度。刃尖 / 刃尾深度都收敛到 0，永远贴回屏幕边。
 */
private fun bladePath(g: FluidGeometry, height: Float, taper: Float): Path {
    val tip = taper.coerceIn(0f, 1f)
    val h = height.coerceAtLeast(1f)
    val head = g.fingerTangent
    // 刃长 = 光刃配方下的有效跨度（从 DOWN 点到指尖，已经夹进安全区）。
    val tailStart = g.span.start
    val tailLen = (head - tailStart).coerceAtLeast(1f)
    // 刃尖在指尖前方再伸出一小段（拉长 12%），只到安全区为止。
    val tipPoint = (head + tailLen * 0.12f * tip).coerceAtMost(g.span.end)
    // 刃根在指尖稍后方，厚度最大；向两头线性收薄。
    val root = (head - tailLen * 0.18f).coerceAtLeast(tailStart)
    val rootH = h
    val steps = ((tailLen / 4f).toInt()).coerceIn(10, 48)
    return Path().apply {
        // 上刃线：尾（深度 0）→ 刃根（最厚）→ 刃尖（0）
        moveTo(g.frame.point(tailStart, 0f))
        for (index in 1..steps) {
            val fraction = index.toFloat() / steps
            val tangent = tailStart + (root - tailStart) * fraction
            // 尾段：深度按幂函数从 0 长到刃根厚（尾部渐细）
            val depth = rootH * fraction.pow(1f + tip * 1.2f)
            lineTo(g.frame.point(tangent, depth))
        }
        lineTo(g.frame.point(root, rootH))
        for (index in 1..steps) {
            val fraction = index.toFloat() / steps
            val tangent = root + (tipPoint - root) * fraction
            // 刃前段：从刃根厚线性收薄到刃尖 0（锐尖）
            val depth = rootH * (1f - fraction).pow(0.8f + tip * 0.9f)
            lineTo(g.frame.point(tangent, depth))
        }
        // 沿屏幕边折回，闭合成刀形
        lineTo(g.frame.point(tipPoint, 0f))
        lineTo(g.frame.point(tailStart, 0f))
        close()
    }
}

private fun DrawScope.drawFluid(g: FluidGeometry) {
    when (g.preset.family) {
        IndicatorFamily.Fluid -> drawFluidFamily(g)
        IndicatorFamily.Wave -> drawWaveFamily(g)
        IndicatorFamily.Glow -> drawGlowFamily(g)
        IndicatorFamily.Ripple -> drawRippleFamily(g)
        IndicatorFamily.Comet -> drawCometFamily(g)
    }
}

private fun DrawScope.drawFluidFamily(g: FluidGeometry) {
    val params = g.preset.fluid ?: FluidIndicator()
    val pulse = if (params.pulsePercent <= 0.01f) {
        1f
    } else {
        1f + (sin(g.phase * params.pulseSpeed * TwoPi) * params.pulsePercent).coerceIn(-0.5f, 0.5f)
    }
    val peek = (g.peek * pulse).coerceAtLeast(1f)
    val path = fluidBody(g, peek)
    drawBody(g, path, g.color, g.alpha)
}

private fun DrawScope.drawBody(
    g: FluidGeometry,
    path: Path,
    color: Color,
    alpha: Float,
    stroke: Boolean = true,
) {
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(
                color.copy(alpha = alpha),
                color.copy(alpha = alpha * 0.45f),
            ),
            start = g.frame.point(g.fingerTangent, 0f),
            end = g.frame.point(g.fingerTangent, g.peek),
        ),
    )
    if (stroke && g.strokeWidthPx > 0f) {
        drawPath(
            path = path,
            color = g.strokeColor.copy(alpha = alpha),
            style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 波浪族：Wave 是贴边液面，Aurora 是竖向光帘。
 *
 * 光帘：沿切向按光柱间距分布竖直光柱（噪声调 alpha、相位流动），每根光柱
 * 从边向屏内延伸一段渐隐——纵向亮→暗渐变模拟帘坠。参数映射（不新增字段）：
 * `layers` = 帘层数、`wavelengthPercent` = 光柱间距、`verticalDrift` = 向屏内渗透、
 * `secondaryMix` = 层间混色、`amplitudePercent` = 光柱亮度摆动、`flowSpeed` = 流速。
 */
private fun DrawScope.drawWaveFamily(g: FluidGeometry) {
    val params = g.preset.wave ?: WaveIndicator()
    val layers = params.layers.coerceIn(1, 4)
    val isAurora = params.verticalDrift.coerceIn(0f, 1f) > 0.25f
    if (isAurora) {
        drawAuroraCurtain(g, params, layers)
        return
    }
    for (index in 0 until layers) {
        val amplitude = g.radius * params.amplitudePercent.coerceIn(0f, 0.5f) * (1f - index * 0.12f)
        val wavelength = (g.radius * params.wavelengthPercent.coerceIn(0.5f, 4f)).coerceAtLeast(1f)
        val phase = g.phase * params.flowSpeed.coerceIn(0f, 3f) + index * params.phaseSpread
        val path = waveBody(g, amplitude, wavelength, phase, params.verticalDrift)
        val color = lerp(
            g.color,
            g.secondary,
            (params.secondaryMix.coerceIn(0f, 1f) * (index + 1) / layers),
        )
        val alpha = g.alpha * (1f - index * params.alphaFalloff.coerceIn(0f, 1f))
            .coerceIn(0.1f, 1f)
        drawPath(path = path, color = color.copy(alpha = alpha))
        if (index == 0 && g.strokeWidthPx > 0f) {
            drawPath(
                path = path,
                color = g.strokeColor.copy(alpha = g.alpha),
                style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** 极光光帘：竖直光柱 + 纵向渐隐，层间错相位流动。 */
private fun DrawScope.drawAuroraCurtain(g: FluidGeometry, params: WaveIndicator, layers: Int) {
    val span = g.span
    if (span.length <= 1f) return
    val spacing = (g.radius * params.wavelengthPercent.coerceIn(0.5f, 4f)).coerceAtLeast(6f)
    val count = (span.length / spacing).toInt().coerceIn(4, 90)
    val penetration = (g.radius * (0.5f + params.verticalDrift.coerceIn(0.25f, 1f))).coerceIn(8f, g.peek * 2.4f + 24f)
    val steps = 12
    for (layer in 0 until layers) {
        val phase = g.phase * params.flowSpeed.coerceIn(0f, 3f) + layer * params.phaseSpread
        val color = lerp(
            g.color,
            g.secondary,
            (params.secondaryMix.coerceIn(0f, 1f) * (layer + 1) / layers),
        )
        val alpha = g.alpha * (1f - layer * params.alphaFalloff.coerceIn(0f, 1f) * 0.5f)
            .coerceIn(0.08f, 1f)
        val layerDepth = penetration * (1f - layer * 0.18f)
        for (index in 0 until count) {
            val tangent = span.start + span.length * (index + 0.5f) / count
            // 光柱亮度：噪声 × 手指附近的钟形包络 × 幅度摆动（相位流动）。
            val noise = hashNoise01(index * 7.31f + layer * 37.3f)
            val bell = bell01(tangent, g.fingerTangent, span)
            val sway = 0.55f + 0.45f * sin(tangent / spacing * 1.7f + phase * 2.4f)
            val strength = (noise * 0.65f + 0.35f) * bell * sway *
                params.amplitudePercent.coerceIn(0f, 0.5f).let { 0.7f + it * 1.2f }
            if (strength <= 0.02f) continue
            val columnAlpha = (alpha * strength).coerceIn(0f, 1f)
            // 每根光柱是一条纵向渐隐的细梯形：起点在边，终点向屏内渐到 0。
            val halfWidth = spacing * 0.42f
            val path = Path().apply {
                moveTo(g.frame.point(tangent - halfWidth, 0f))
                lineTo(g.frame.point(tangent + halfWidth, 0f))
                for (step in steps downTo 1) {
                    val fraction = step.toFloat() / steps
                    val depth = layerDepth * fraction
                    val width = halfWidth * (0.35f + 0.65f * fraction)
                    lineTo(g.frame.point(tangent + width, depth))
                }
                for (step in 1..steps) {
                    val fraction = step.toFloat() / steps
                    val depth = layerDepth * fraction
                    val width = halfWidth * (0.35f + 0.65f * fraction)
                    lineTo(g.frame.point(tangent - width, depth))
                }
                close()
            }
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    colors = listOf(
                        color.copy(alpha = columnAlpha),
                        color.copy(alpha = columnAlpha * 0.5f),
                        color.copy(alpha = 0f),
                    ),
                    start = g.frame.point(tangent, 0f),
                    end = g.frame.point(tangent, layerDepth),
                ),
            )
        }
    }
}

/** 手指附近的钟形包络：在 [span] 两端与远处都收敛到 0。 */
private fun bell01(tangent: Float, fingerTangent: Float, span: DragSpan): Float {
    val halfLeft = (fingerTangent - span.start).coerceAtLeast(1f)
    val halfRight = (span.end - fingerTangent).coerceAtLeast(1f)
    val k = if (tangent <= fingerTangent) {
        (tangent - fingerTangent) / halfLeft
    } else {
        (tangent - fingerTangent) / halfRight
    }
    val bell = cos(k * PI.toFloat() / 2f).coerceIn(0f, 1f)
    return bell * bell
}

/**
 * 哈希噪声（本地版）：同一输入恒返回同一 0..1 值，不推进随机状态。
 * 与 ParticleEngine 的 `noise01` 同口径，但这里只需要一维散列。
 */
private fun hashNoise01(x: Float): Float {
    val a = sin(x * 12.9898f) * 43758.5453f
    return a - kotlin.math.floor(a)
}

private fun waveBody(
    g: FluidGeometry,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
    drift: Float,
): Path {
    val steps = ((g.span.length / 3f).toInt()).coerceIn(16, 120)
    val driftAmount = drift.coerceIn(0f, 1f)
    return Path().apply {
        moveTo(g.frame.point(g.span.start, 0f))
        for (index in 1..steps) {
            val tangent = g.span.start + g.span.length * (index.toFloat() / steps)
            val base = waveDepth(
                tangent = tangent,
                fingerTangent = g.fingerTangent,
                spanStart = g.span.start,
                spanEnd = g.span.end,
                peek = g.peek,
                amplitude = amplitude,
                wavelength = wavelength,
                phase = phase,
            )
            // 纵向漂移：中段额外凸起，两端仍贴回边，不做整条平移。
            val hump = sin(index.toFloat() / steps * PI.toFloat())
            val depth = (base + driftAmount * g.peek * 0.15f * hump)
                .coerceIn(0f, g.peek * 1.2f)
            lineTo(g.frame.point(tangent, depth))
        }
        lineTo(g.frame.point(g.span.end, 0f))
        close()
    }
}

private fun DrawScope.drawGlowFamily(g: FluidGeometry) {
    val params = g.preset.glow ?: GlowIndicator()
    val haloRadius = (g.radius * params.haloRadiusPercent.coerceIn(0.5f, 3f)).coerceAtLeast(1f)
    val center = g.frame.point(g.fingerTangent, -(haloRadius - g.peek))
    val edgePoint = g.frame.point(g.fingerTangent, 0f)
    val soft = params.haloSoftness.coerceIn(0f, 1f)
    val midStop = (0.35f + soft * 0.4f).coerceIn(0.1f, 0.9f)
    // 光刃（taper > 0.05）：光晕收短变淡，让刀形本体当主角。
    val isBlade = params.taperPercent.coerceIn(0f, 1f) > 0.05f
    if (!isBlade) {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to g.color.copy(alpha = g.alpha * params.glowAlpha.coerceIn(0f, 1f)),
                    midStop to g.color.copy(alpha = g.alpha * params.glowAlpha.coerceIn(0f, 1f) * 0.5f),
                    1f to g.color.copy(alpha = 0f),
                ),
                center = edgePoint,
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = center,
        )
    } else {
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to g.color.copy(alpha = g.alpha * params.glowAlpha.coerceIn(0f, 1f) * 0.5f),
                    1f to g.color.copy(alpha = 0f),
                ),
                center = edgePoint,
                radius = haloRadius * 0.55f,
            ),
            radius = haloRadius * 0.55f,
            center = center,
        )
    }
    val core = params.coreWidthPercent.coerceIn(0f, 1f)
    val mixColor = lerp(g.color, g.secondary, params.secondaryMix.coerceIn(0f, 1f))
    if (isBlade) {
        // 光刃本体：真刀形（刃尖 + 渐细刃尾）。
        val blade = bladePath(g, g.peek * (0.55f + core * 0.45f).coerceAtLeast(0.55f), params.taperPercent)
        drawPath(
            path = blade,
            brush = Brush.linearGradient(
                colors = listOf(
                    mixColor.copy(alpha = 0f),
                    mixColor.copy(alpha = g.alpha * (0.8f + params.coreSharpness.coerceIn(0f, 1f) * 0.2f)),
                    mixColor.copy(alpha = g.alpha),
                ),
                start = g.frame.point(g.span.start, 0f),
                end = g.frame.point(g.fingerTangent, g.peek),
            ),
        )
        // 刃口高光：沿刃背上缘的一条细亮线。
        if (g.strokeWidthPx > 0f) {
            drawPath(
                path = blade,
                color = Color.White.copy(alpha = g.alpha * 0.35f * params.coreSharpness.coerceIn(0f, 1f).let { 0.4f + it * 0.6f }),
                style = Stroke(
                    width = g.strokeWidthPx * 0.6f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    } else {
        if (core > 0.01f) {
            val sharpness = params.coreSharpness.coerceIn(0f, 1f)
            val coreHeight = g.peek * (0.15f + core * 0.6f) * (0.6f + sharpness * 0.4f)
            val path = edgeBandPath(g, coreHeight)
            drawPath(
                path = path,
                color = mixColor.copy(alpha = g.alpha * (0.65f + sharpness * 0.35f)),
            )
        }
        val layers = params.strokeLayers.coerceIn(0, 3)
        if (layers > 0) {
            val path = edgeBandPath(g, g.peek * 0.7f)
            for (index in 0 until layers) {
                val alpha = g.alpha * (0.8f - index * 0.22f)
                drawPath(
                    path = path,
                    color = mixColor.copy(alpha = alpha.coerceAtLeast(0.08f)),
                    style = Stroke(
                        width = (g.strokeWidthPx.coerceAtLeast(1f) * (1f + index * 0.8f)),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
        if (g.strokeWidthPx > 0f) {
            val path = edgeBandPath(g, g.peek * 0.7f)
            drawPath(
                path = path,
                color = g.strokeColor.copy(alpha = g.alpha),
                style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun DrawScope.drawRippleFamily(g: FluidGeometry) {
    val params = g.preset.ripple ?: RippleIndicator()
    val body = fluidBody(g)
    drawPath(body, g.color.copy(alpha = g.alpha * params.bodyAlpha.coerceIn(0f, 1f)))
    clipPath(body) {
        val ringCenter = g.frame.point(
            if (params.originAtDown) g.originTangent else g.fingerTangent,
            0f,
        )
        val ringWidth = (g.radius * params.ringWidthPercent.coerceIn(0f, 0.3f)).coerceAtLeast(1.5f)
        val count = params.ringCount.coerceIn(1, 5)
        for (index in 0 until count) {
            val local = (
                g.phase * params.ringSpeed.coerceIn(0f, 3f) +
                    index * params.ringSpacing.coerceIn(0.2f, 1f)
                ) % 1f
            val ringAlpha = g.alpha * (1f - local) * params.ringFade.coerceIn(0f, 1f)
            if (ringAlpha <= 0.01f) continue
            drawCircle(
                color = g.color.copy(alpha = ringAlpha),
                radius = g.radius * (0.25f + local * 1.05f),
                center = ringCenter,
                style = Stroke(width = ringWidth),
            )
        }
    }
    if (g.strokeWidthPx > 0f) {
        drawPath(
            path = body,
            color = g.strokeColor.copy(alpha = g.alpha),
            style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * 彗星族：头在指尖，尾巴拖在头的运动反方向——尾巴跟随手指沿边的运动方向
 * （带迟滞），向左滑尾在右，向右滑尾在左；静止时保持上次方向。
 */
private fun DrawScope.drawCometFamily(g: FluidGeometry) {
    val params = g.preset.comet ?: CometIndicator()
    val head = g.fingerTangent
    val direction = g.cometDirection.coerceIn(-1f, 1f)
    val tailLength = (g.radius * params.tailPercent.coerceIn(0.5f, 4f)).coerceAtLeast(1f)
    // 尾根在头的运动反方向上；两个方向都要夹进跨度安全区。
    val tailStart = when (direction) {
        -1f -> (head + tailLength).coerceAtMost(g.span.end)
        else -> (head - tailLength).coerceAtLeast(g.span.start)
    }
    val tailSteps = ((tailLength / 4f).toInt()).coerceIn(8, 60)
    val path = Path().apply {
        moveTo(g.frame.point(tailStart, 0f))
        for (index in 0..tailSteps) {
            val fraction = index.toFloat() / tailSteps
            val tangent = tailStart + (head - tailStart) * fraction
            val depth = g.peek * (1f - fraction).pow(1f + params.tailFade.coerceIn(0f, 1f))
            lineTo(g.frame.point(tangent, depth))
        }
        lineTo(g.frame.point(head, 0f))
        close()
    }
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(
                g.color.copy(alpha = 0f),
                g.color.copy(alpha = g.alpha * 0.75f),
            ),
            start = g.frame.point(tailStart, g.peek * 0.5f),
            end = g.frame.point(head, g.peek * 0.5f),
        ),
    )
    val headRadius = (g.radius * params.headSizePercent.coerceIn(0.2f, 2f)).coerceAtLeast(2f)
    val headCenter = g.frame.point(head, g.peek * 0.45f)
    val soft = params.headSoftness.coerceIn(0f, 1f)
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to g.color.copy(alpha = g.alpha),
                (0.35f + soft * 0.35f) to g.color.copy(alpha = g.alpha * 0.65f),
                1f to g.color.copy(alpha = 0f),
            ),
            center = headCenter,
            radius = headRadius,
        ),
        radius = headRadius,
        center = headCenter,
    )
    if (g.strokeWidthPx > 0f) {
        drawPath(
            path = path,
            color = g.strokeColor.copy(alpha = g.alpha * 0.8f),
            style = Stroke(width = g.strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    val sparkles = params.sparkleCount.coerceIn(0, 30)
    if (sparkles > 0) {
        val life = params.sparkleLife.coerceIn(0f, 1f)
        val sparkleSize = (g.radius * params.sparkleSizePercent.coerceIn(0f, 1f)).coerceAtLeast(1f)
        for (index in 0 until sparkles) {
            val local = (g.phase * params.flowSpeed.coerceIn(0f, 3f) + index.toFloat() / sparkles) % 1f
            // 火花从头向尾根方向飞散（local 越大离头越远）。
            val tangent = head + (tailStart - head) * local
            val depth = g.peek * (1f - local) * 0.8f
            val alpha = g.alpha * (1f - local).coerceIn(0f, 1f) * (1f - life * 0.5f)
            drawCircle(
                color = g.secondary.copy(alpha = alpha),
                radius = sparkleSize * (0.5f + (1f - local) * 0.5f),
                center = g.frame.point(tangent, depth),
            )
        }
    }
}
