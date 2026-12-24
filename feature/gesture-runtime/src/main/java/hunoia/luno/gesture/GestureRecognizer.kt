package hunoia.luno.gesture

import androidx.compose.ui.geometry.Offset
import hunoia.luno.config.model.GestureTriggerType
import hunoia.luno.config.model.isPlainSlideType

/**
 * 手势识别器：只推进会话状态并遍历 [GestureStrategyRegistry]。
 *
 * 具体 triggerType 的识别规则在策略里，新增手势类型不再修改本类。
 */
class GestureRecognizer {

    private val session = GestureSession()

    val origin: Offset get() = session.origin
    val finger: Offset get() = session.finger
    val triggerDirection: Int get() = session.triggerDirection
    val actionDirection: Int get() = session.actionDirection

    /** 抬手模式下已就绪的停留类型（只用于振动反馈）；null = 无。 */
    val armedHoldType: GestureTriggerType? get() = session.armedHoldType

    /** 本次会话的普通长按是否已被拖动取消（超过 touchSlop）。 */
    val isLongPressCanceled: Boolean get() = session.isLongPressCanceled

    fun onDown(timeMs: Long, position: Offset, config: GestureConfig): GestureDecision {
        session.origin = position
        session.finger = position
        session.downTimeMs = timeMs
        session.directTriggered = false
        session.isLongPressCanceled = false
        session.slideHoldFirstReachedMs = null
        session.longSlideHoldFirstReachedMs = null
        session.armedHoldType = null
        session.holdArmed = false
        session.maxDistance = 0f
        GestureStrategyRegistry.onDown(timeMs, position, config, session)
        return GestureDecision.Noop
    }

    fun onMove(timeMs: Long, delta: Offset, config: GestureConfig): GestureDecision {
        session.finger = Offset(session.finger.x + delta.x, session.finger.y + delta.y)
        val distance = session.distance()
        if (distance > session.maxDistance) session.maxDistance = distance
        if (distance > config.thresholds.touchSlop) {
            session.isLongPressCanceled = true
            session.pendingButtonId = null
        }
        session.updateDirections(config)
        return GestureStrategyRegistry.onMove(timeMs, delta, config, session)
    }

    fun onUp(timeMs: Long, config: GestureConfig): GestureDecision {
        if (session.directTriggered) {
            session.reset()
            return GestureDecision.Noop
        }
        val result = GestureStrategyRegistry.onUp(timeMs, config, session)
        // 停留已就绪后往回滑松手 = 取消：不把「反悔」结算成一次普通滑动。
        // 继续往外滑时松手距离就是本次最远距离，仍按普通滑动结算。
        val retreated = config.holdCancelOnRetreat &&
            session.holdArmed &&
            isHoldRetreated(
                maxDistance = session.maxDistance,
                distance = session.distance(),
                touchSlop = config.thresholds.touchSlop,
                triggerDistance = config.thresholds.slideTriggerDistance,
            )
        session.reset()
        return if (retreated && result is GestureDecision.Trigger && result.triggerType.isPlainSlideType) {
            GestureDecision.Noop
        } else {
            result
        }
    }

    fun checkTime(timeMs: Long, config: GestureConfig): GestureDecision = GestureStrategyRegistry.onTick(timeMs, config, session)

    /**
     * 下一次需要推进的时间点（毫秒，绝对时钟）：普通长按到点、或当前停留带已停够时长。
     * 手指静止时系统可能不再派发 MOVE，调用方按这个截止时刻排定时器并调 [checkTime]。
     * null = 没有待结算的定时判定（已直接触发 / 已就绪抬手模式 / 长按已被拖动取消）。
     */
    fun nextDeadlineMs(config: GestureConfig): Long? {
        if (session.directTriggered) return null
        var next: Long? = null
        fun consider(candidate: Long?) {
            val current = next
            if (candidate != null && (current == null || candidate < current)) next = candidate
        }
        val thresholds = config.thresholds
        val band = holdBandFor(
            session.distance(),
            thresholds.slideTriggerDistance,
            thresholds.longSlideTriggerDistance,
        )
        if (band == HoldBand.LongSlideHold &&
            session.armedHoldType != GestureTriggerType.LongSlideHold &&
            config.hasActionInDirection(GestureTriggerType.LongSlideHold, session.actionDirection)
        ) {
            session.longSlideHoldFirstReachedMs?.let {
                consider(it + thresholds.longSlideHoldDelayMs)
            }
        }
        if (band == HoldBand.SlideHold &&
            session.armedHoldType != GestureTriggerType.SlideHold &&
            config.hasActionInDirection(GestureTriggerType.SlideHold, session.actionDirection)
        ) {
            session.slideHoldFirstReachedMs?.let {
                consider(it + thresholds.slideHoldDelayMs)
            }
        }
        if (config.hasLongPressActions && !session.isLongPressCanceled) {
            consider(session.downTimeMs + thresholds.longPressDelayMs)
        }
        return next
    }

    fun onCancel(): GestureDecision {
        // 取消必须同时结束「双击待定」：否则 pendingButtonId 会活过会话，
        // 之后的一次单击会被当成双击（执行错误动作）。
        session.pendingButtonId = null
        session.reset()
        return GestureDecision.Cancel
    }

    /** 双击等待过期：清掉待定按钮，下一次点按按单击处理。 */
    fun clearPendingDoubleTap() {
        session.pendingButtonId = null
    }
}
