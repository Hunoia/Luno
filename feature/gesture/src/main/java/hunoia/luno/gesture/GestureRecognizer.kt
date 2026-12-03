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
            session.maxDistance - session.distance() > config.thresholds.touchSlop
        session.reset()
        return if (retreated && result is GestureDecision.Trigger && result.triggerType.isPlainSlideType) {
            GestureDecision.Noop
        } else {
            result
        }
    }

    fun checkTime(timeMs: Long, config: GestureConfig): GestureDecision = GestureStrategyRegistry.onTick(timeMs, config, session)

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
