package hunoia.luno.runtime.gesturepanel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import hunoia.luno.config.model.CometIndicator
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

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
    IndicatorFamily.Fluid -> 18f - (fluid?.tipPercent ?: 0f).coerceIn(0f, 1f) * 2f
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
 * 波浪振幅：先按半径给基准，再按当前凸起给预算。
 *
 * 旧实现振幅只跟半径走，低凸起时正弦比液面还高，峰谷都被 `coerceIn` 削平。
 * 这里把振幅压进 `peek` 的 45% 预算，drift 再占一部分，保证剖面始终有圆润峰谷。
 */
internal fun waveAmplitude(
    radius: Float,
    amplitudePercent: Float,
    peek: Float,
    drift: Float = 0f,
): Float {
    val base = radius * amplitudePercent.coerceIn(0f, 0.5f)
    val budget = peek.coerceAtLeast(0f) *
        SwipeIndicatorDefaults.WaveAmplitudeBudget *
        (1f - drift.coerceIn(0f, 1f) * SwipeIndicatorDefaults.WaveDriftBudget)
    return minOf(base, budget).coerceAtLeast(0f)
}

/**
 * 波浪剖面的深度：以手指位置为峰，向跨度两端平滑收敛，再叠一层正弦起伏。
 *
 * 是「贴着边的一条液面」而不是独立图形：两端深度自动回到 0，永远接在边上。
 * 振幅由 [waveAmplitude] 预先压进预算，这里不再做上界硬夹，避免波峰削平。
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
    crest: Float = 0f,
    slant: Float = 0f,
): Float {
    val slantClamped = slant.coerceIn(-1f, 1f)
    val halfLeft = ((fingerTangent - spanStart) * (1f - slantClamped * 0.5f)).coerceAtLeast(1f)
    val halfRight = ((spanEnd - fingerTangent) * (1f + slantClamped * 0.5f)).coerceAtLeast(1f)
    val k = if (tangent <= fingerTangent) {
        (tangent - fingerTangent) / halfLeft
    } else {
        (tangent - fingerTangent) / halfRight
    }
    val bell = cos(k * PI.toFloat() / 2f).coerceIn(0f, 1f)
    val shape = bell * bell
    val raw = sin(
        tangent / wavelength.coerceAtLeast(1f) * 2f * PI.toFloat() +
            phase * SwipeIndicatorDefaults.WavePhaseRate,
    )
    val exponent = 1f + crest.coerceIn(0f, 1f) * 2f
    val shaped = if (raw >= 0f) raw.pow(exponent) else -(-raw).pow(exponent)
    val wobble = shaped * amplitude * shape
    return (peek * shape + wobble).coerceAtLeast(0f)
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
