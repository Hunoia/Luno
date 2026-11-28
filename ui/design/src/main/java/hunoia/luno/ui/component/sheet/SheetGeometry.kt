package hunoia.luno.ui.component.sheet

import hunoia.luno.ui.theme.SheetFullThrow
import hunoia.luno.ui.theme.SheetHardestThrow
import hunoia.luno.ui.theme.SheetLargeFraction
import hunoia.luno.ui.theme.SheetMediumFraction
import hunoia.luno.ui.theme.SheetRubberBandCoefficient
import hunoia.luno.ui.theme.SheetThrownRatio
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 底部弹层的停靠点（ui-guidelines §4.4，FlClash `snapSheetDetents` 同档）：
 * 中段先露一截，上拉到大段看全。
 *
 * [Hidden] 是拖拽锚点（整卡滑出屏幕），只由宿主内部使用——[LunoSheet] 的
 * `initialDetent` 只接受 [Medium] / [Large]。
 */
enum class SheetDetent { Hidden, Medium, Large }

/**
 * 两个停靠点对应的**卡片高度上限**（px）。
 *
 * 卡片实际高度 = `min(内容高, cap)`（由布局包住内容得到）：短内容贴合内容高，长内容夹在
 * [medium] / [large]。这样既保留「内容感知」，又不需要为了量内容高而多测一趟。
 *
 * @param available 卡片可用高度（屏高扣掉状态栏 / 顶边距 / 底部 inset）
 * @param stretch 上拉越过 [large] 后还能橡皮筋拉伸多少（`min(available - large, 100dp)`）
 */
internal data class SheetCaps(
    val medium: Float,
    val large: Float,
    val available: Float,
    val stretch: Float,
) {
    val span: Float get() = (large - medium).coerceAtLeast(0f)
}

/**
 * 停靠点上限——纯函数，JVM 单测覆盖。
 *
 * @param screenHeightPx 弹层窗口高（含系统栏；键盘不改变窗口高）
 * @param topInsetPx 状态栏 + 顶部留白：卡片不钻到状态栏底下
 * @param bottomInsetPx 导航栏 ∪ 键盘底边：卡片停在其上沿
 * @param stretchExtentPx 橡皮筋最大行程（dp 转 px）
 */
internal fun sheetCaps(
    screenHeightPx: Float,
    topInsetPx: Float,
    bottomInsetPx: Float,
    stretchExtentPx: Float = 0f,
): SheetCaps {
    val available = (screenHeightPx - topInsetPx - bottomInsetPx).coerceAtLeast(0f)
    val large = min(screenHeightPx * SheetLargeFraction, available).coerceAtLeast(0f)
    val medium = min(screenHeightPx * SheetMediumFraction, large).coerceAtLeast(0f)
    val stretch = (available - large).coerceIn(0f, stretchExtentPx.coerceAtLeast(0f))
    return SheetCaps(medium = medium, large = large, available = available, stretch = stretch)
}

/**
 * 内容比中段还矮 = 单段：两段合一，只能下拉关闭（上拉没有行程）。
 *
 * 判据是卡片**实测高**（`min(内容高, cap)`）：撑到中段上限就是长内容，没撑到就是短内容。
 */
internal fun sheetSingle(cardHeightPx: Float, caps: SheetCaps): Boolean = cardHeightPx < caps.medium - EpsilonPx

/**
 * 浮起进度：cap = medium 时 1（四角圆、左右 / 底各内缩），cap = large 时 0
 * （通栏、贴底、上圆下直）。拖拽 / 停靠动画里连续变化，不在某处硬切。
 *
 * 单段（`span = 0`）恒为浮卡：内容贴合内容高，卡片就是一张小浮卡。
 */
internal fun sheetFloatProgress(cardHeightPx: Float, caps: SheetCaps): Float {
    if (caps.span <= EpsilonPx) return 1f
    return ((caps.large - cardHeightPx) / caps.span).coerceIn(0f, 1f)
}

/** medium 时左右各内缩 [insetPx]：用**等比**缩放表达（只缩 X 会把文字横向压扁）。 */
internal fun sheetCardScale(float: Float, widthPx: Float, insetPx: Float): Float {
    if (widthPx <= 0f) return 1f
    return (1f - 2f * insetPx * float / widthPx).coerceIn(0f, 1f)
}

/**
 * 橡皮筋（FlClash `_rubberBand`）：越拉越沉，最多 [extentPx]。
 *
 * @param overshootPx 手指越过停靠点的位移（正数）
 * @param extentPx 可拉伸行程
 */
internal fun sheetRubberBand(overshootPx: Float, extentPx: Float): Float {
    if (overshootPx <= 0f || extentPx <= 0f) return 0f
    return (1f - 1f / (overshootPx * SheetRubberBandCoefficient / extentPx + 1f)) * extentPx
}

/** [sheetRubberBand] 的反函数：把「已经拉出来的高度」折回手指位移，抓取时不跳。 */
internal fun sheetOvershootOf(stretchPx: Float, extentPx: Float): Float {
    if (stretchPx <= 0f || extentPx <= 0f) return 0f
    val reach = min(stretchPx, extentPx * 0.99f)
    return extentPx / SheetRubberBandCoefficient * reach / (extentPx - reach)
}

/**
 * 松手收口：按投影位置挑**最近**的停靠点（FlClash `_dragEnd`）。
 *
 * @return 停靠点下标；-1 = 全都不如「关闭」近
 */
internal fun sheetProjectedStop(stops: List<Float>, projectedPx: Float): Int {
    var target = -1
    var distance = abs(projectedPx)
    for (index in stops.indices) {
        val away = abs(stops[index] - projectedPx)
        if (away < distance) {
            distance = away
            target = index
        }
    }
    return target
}

/** 弹簧的初速与阻尼比（FlClash `_launch`）。 */
internal data class SheetLaunch(val velocity: Float, val ratio: Float)

/** UIKit 的展示弹簧：mass 3 / stiffness 1000。 */
private const val SheetStiffness = 1000f / 3f

private val SheetOmega = sqrt(SheetStiffness)

/**
 * 甩动到目标的初速：朝目标的甩动按距离归一（最多 [SheetHardestThrow]），反方向的丢掉；
 * 收口时阻尼比降到 [SheetThrownRatio]（冲过停靠点一点，iOS 同款）。
 */
internal fun sheetLaunch(distancePx: Float, velocityPx: Float, overshoots: Boolean): SheetLaunch {
    if (distancePx == 0f || velocityPx == 0f || velocityPx.sign != distancePx.sign) {
        return SheetLaunch(velocity = 0f, ratio = 1f)
    }
    val reach = SheetOmega * abs(distancePx)
    val strength = abs(velocityPx) / reach
    if (!overshoots) {
        return SheetLaunch(velocity = velocityPx.sign * min(strength, 1f) * reach, ratio = 1f)
    }
    return SheetLaunch(
        velocity = velocityPx.sign * min(strength, SheetHardestThrow) * reach,
        ratio = 1f - (1f - SheetThrownRatio) * min(strength / SheetFullThrow, 1f),
    )
}

/**
 * 临界 / 欠阻尼弹簧的**闭式解**（FlClash `_SheetSpring`）：给 `offset(0) = from - to`、
 * `velocity(0) = velocity`，返回 `to` 方向上的残差。
 *
 * 为什么不用 `spring()` 动画：停靠收口要「跟手打断 + 从当前位移继续」，需要拿到每帧的
 * 位移**和速度**；`Animatable` 只给位移。闭式解还能精确落在目标上，不会差一个容差。
 *
 * 时间单位是**秒**（相对收口开始）。
 */
internal class SheetSpring(
    from: Float,
    private val to: Float,
    velocity: Float,
    private val ratio: Float,
    private val distanceTolerance: Float = 0.5f,
    private val velocityTolerance: Float = 10f,
) {
    private val start = from - to
    private val initialVelocity = velocity
    private val damped = SheetOmega * sqrt((1f - ratio * ratio).coerceAtLeast(0f))

    fun offset(seconds: Float): Float {
        if (ratio >= 1f) {
            return (start + (initialVelocity + SheetOmega * start) * seconds) *
                exp(-SheetOmega * seconds)
        }
        val sine = (initialVelocity + ratio * SheetOmega * start) / damped
        return exp(-ratio * SheetOmega * seconds) *
            (start * cos(damped * seconds) + sine * sin(damped * seconds))
    }

    /** 绝对位移：起点 [from]、终点 [to]，落定那一帧精确等于 [to]。 */
    fun x(seconds: Float): Float = if (isDone(seconds)) to else to + offset(seconds)

    fun velocity(seconds: Float): Float {
        if (ratio >= 1f) {
            return (initialVelocity - SheetOmega * (initialVelocity + SheetOmega * start) * seconds) *
                exp(-SheetOmega * seconds)
        }
        val sine = (initialVelocity + ratio * SheetOmega * start) / damped
        val decay = ratio * SheetOmega
        return exp(-decay * seconds) *
            (
                (sine * damped - decay * start) * cos(damped * seconds) -
                    (start * damped + decay * sine) * sin(damped * seconds)
                )
    }

    fun isDone(seconds: Float): Boolean = abs(offset(seconds)) < distanceTolerance &&
        abs(velocity(seconds)) < velocityTolerance
}

/** 浮点误差容差（px）：停靠点判定按它判等。 */
internal const val EpsilonPx = 0.5f
