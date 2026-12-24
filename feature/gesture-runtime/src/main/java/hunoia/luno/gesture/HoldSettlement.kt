package hunoia.luno.gesture

import hunoia.luno.config.model.GestureTriggerType
import kotlin.math.max

/** 停留条件带：距离决定短滑停留 / 长滑停留；None = 不在任何停留带。 */
internal enum class HoldBand {
    None,
    SlideHold,
    LongSlideHold,
}

internal fun holdBandFor(
    distance: Float,
    slideTriggerDistance: Float,
    longSlideTriggerDistance: Float,
): HoldBand = when {
    distance >= longSlideTriggerDistance -> HoldBand.LongSlideHold
    distance >= slideTriggerDistance -> HoldBand.SlideHold
    else -> HoldBand.None
}

internal fun HoldBand.holdTriggerType(): GestureTriggerType? = when (this) {
    HoldBand.None -> null
    HoldBand.SlideHold -> GestureTriggerType.SlideHold
    HoldBand.LongSlideHold -> GestureTriggerType.LongSlideHold
}

/**
 * 抬手模式停留结算：仍在同一条件带内且已停够时长才返回触发类型。
 * 主手势（[GestureRecognizer]）与子手势（[SubGestureState]）共用同一判据，
 * 避免两边对「到点」「离开带」的口径再次分叉。
 */
internal fun settledHoldType(
    nowMs: Long,
    band: HoldBand,
    expected: HoldBand,
    firstReachedMs: Long?,
    delayMs: Long,
): GestureTriggerType? {
    if (expected == HoldBand.None || band != expected) return null
    val first = firstReachedMs ?: return null
    if (nowMs - first < delayMs) return null
    return expected.holdTriggerType()
}

/** 停留就绪后往回滑松手 = 取消。主/子手势共用同一容差口径（取 touchSlop 与 10% 触发距离的较大者）。 */
internal fun isHoldRetreated(
    maxDistance: Float,
    distance: Float,
    touchSlop: Float,
    triggerDistance: Float,
): Boolean {
    val tolerance = max(touchSlop, triggerDistance * HoldRetreatRatio)
    return maxDistance - distance > tolerance
}

private const val HoldRetreatRatio = 0.1f
