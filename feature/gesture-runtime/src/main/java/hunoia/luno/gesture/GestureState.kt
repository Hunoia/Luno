package hunoia.luno.gesture

import android.os.SystemClock
import android.view.ViewConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import hunoia.luno.action.model.Action
import hunoia.luno.config.model.GestureTriggerType
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.isHoldType
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.StoredAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class GestureResolvedActions(
    val button: GestureButton,
    val direction: Int,
    val actionDirection: Int,
    val action: StoredAction?,
    val triggerType: GestureTriggerType,
    val touchPosition: Offset,
    /** 触发这次解析的原始识别结果：透传给 Coordinator 做仲裁/记录，不再就地截留。 */
    val decision: GestureDecision.Trigger,
)

class GestureState(
    private val coroutineScope: CoroutineScope,
    private val buttons: List<GestureButton>,
    private val touchTargetProvider: (List<GestureButton>, Offset, Int, TouchWindowHint?) -> GestureTouchTarget? = { buttons, offset, imePadding, hint ->
        buttons.findTouchTarget(offset, imePadding, hint)
    },
    private val thresholdsProvider: (GestureButton) -> GestureThresholds = { button ->
        GestureThresholds(
            touchSlop = ViewConfiguration.get(AppContext.get()).scaledTouchSlop.toFloat(),
            longPressDelayMs = button.longPressTriggerDelayMs,
            doubleTapDelayMs = button.doubleTapTriggerDelayMs,
            slideHoldDelayMs = button.slideHoldTriggerDelayMs,
            longSlideHoldDelayMs = button.longSlideHoldTriggerDelayMs,
            slideTriggerDistance = button.slideTriggerDistance.toFloat(),
            longSlideTriggerDistance = button.effectiveLongSlideTriggerDistance.toFloat(),
        )
    },
    private val timeProvider: () -> Long = { SystemClock.uptimeMillis() },
) {

    var isCanceled: Boolean by mutableStateOf(false)
        private set

    /** 只在 onDragStart 构建一次：onDrag 每个 ACTION_MOVE 都会走，而内容整个会话不变。 */
    private var sessionConfig: GestureConfig? = null

    var button: GestureButton? by mutableStateOf(null)
        private set
    var effectiveButton: GestureButton? by mutableStateOf(null)
        private set
    var triggerDirection: Int by mutableIntStateOf(0)
        private set
    var actionDirection: Int by mutableIntStateOf(0)
        private set

    /** 指示条 / 跟手反馈在 composition 里直接读这两个坐标：必须是可观察状态，
     * 否则 MOVE 只改普通字段，指示条永远不会重组（表现为“开了但看不到”）。 */
    var origin: Offset by mutableStateOf(Offset.Unspecified)
        private set
    var finger: Offset by mutableStateOf(Offset.Unspecified)
        private set

    /** 本次手势序号：DOWN 时自增，指示条用它锁定本次随机抽到的预设。 */
    var sessionId: Int by mutableIntStateOf(0)
        private set

    var onResolved: (GestureResolvedActions) -> Unit = {}

    private var isMirrorTouchTarget = false

    /** 下一次定时判定（普通长按 / 停留到点）：手指静止没有 MOVE 时也按点触发。 */
    private var checkJob: Job? = null
    private var pendingDoubleTapJob: Job? = null
    private var pendingTapResult: GestureResolvedActions? = null

    /** 上一条 MOVE 的停留就绪类型：抬手模式下的振动边沿判定。 */
    private var lastArmedHoldType: GestureTriggerType? = null

    /** 本次手势已在停留就绪时振过：抬手结算不再补振。 */
    private var holdArmedBuzzed = false

    private val recognizer = GestureRecognizer()

    fun onDragStart(offset: Offset, imePadding: Int, hint: TouchWindowHint? = null) {
        isCanceled = false
        sessionId += 1
        val touchTarget = touchTargetProvider(buttons, offset, imePadding, hint)
        val nextButton = touchTarget?.sourceButton
        val previousPendingTap = pendingTapResult
        if (previousPendingTap != null) {
            pendingDoubleTapJob?.cancel()
            pendingDoubleTapJob = null
            if (nextButton?.id != previousPendingTap.button.id) {
                settlePendingTap()
            }
        }

        origin = offset
        finger = offset
        button = nextButton
        effectiveButton = touchTarget?.effectiveButton
        isMirrorTouchTarget = touchTarget?.isMirror == true

        val b = button ?: run {
            effectiveButton = null
            sessionConfig = null
            recognizer.clearPendingDoubleTap()
            return
        }

        if (previousPendingTap?.button?.id == b.id) {
            pendingTapResult = null
        }

        lastArmedHoldType = null
        holdArmedBuzzed = false
        val config = buildRecognizerConfig(b).also { sessionConfig = it }
        recognizer.onDown(timeProvider(), offset, config)
        scheduleCheck()
    }

    /**
     * 按识别器给出的最近截止时刻排一次定时推进。
     * 手指静止时系统可能不再派发 MOVE，按住停留（SlideHold / LongSlideHold）与普通长按
     * 都必须靠这里到点结算；触发 / 就绪 / 离开条件带后按最新状态重排或停表。
     */
    private fun scheduleCheck() {
        checkJob?.cancel()
        checkJob = null
        val config = sessionConfig ?: return
        val b = button ?: return
        val deadline = recognizer.nextDeadlineMs(config) ?: return
        val waitMs = (deadline - timeProvider()).coerceAtLeast(0L)
        checkJob = coroutineScope.launch {
            delay(waitMs)
            checkJob = null
            val decision = recognizer.checkTime(timeProvider(), config)
            // 抬手模式：到点只标就绪，振动在就绪边沿响一次（静止无 MOVE 时也要补上）。
            val armedHold = recognizer.armedHoldType
            if (armedHold != null && armedHold != lastArmedHoldType) {
                vibrateFor(b, actualTypeFor(b, armedHold, actionDirection))
                holdArmedBuzzed = true
            }
            lastArmedHoldType = armedHold
            if (decision is GestureDecision.Trigger) {
                val (action, actualType) = actionsFor(b, decision)
                if (action.hasMeaningfulAction()) {
                    vibrateFor(b, actualType)
                    val result = if (decision.triggerType == GestureTriggerType.LongPress) {
                        GestureResolvedActions(
                            button = b,
                            direction = 0,
                            actionDirection = 0,
                            action = action,
                            triggerType = actualType,
                            touchPosition = finger,
                            decision = decision,
                        )
                    } else {
                        resolved(b, decision.actionDirection, actualType, action, decision)
                    }
                    onResolved(result)
                    return@launch
                }
            }
            scheduleCheck()
        }
    }

    private fun cancelCheck() {
        checkJob?.cancel()
        checkJob = null
    }

    fun onDrag(dragAmount: Offset): GestureResolvedActions? {
        finger += dragAmount

        val config = sessionConfig ?: return null
        val b = button ?: return null

        val decision = recognizer.onMove(timeProvider(), dragAmount, config)

        triggerDirection = recognizer.triggerDirection
        actionDirection = recognizer.actionDirection

        // 抬手模式：停留到点只标就绪（不点火），振动在就绪边沿响一次。
        val armedHold = recognizer.armedHoldType
        if (armedHold != null && armedHold != lastArmedHoldType) {
            vibrateFor(b, actualTypeFor(b, armedHold, actionDirection))
            holdArmedBuzzed = true
        }
        lastArmedHoldType = armedHold

        val distance = kotlin.math.hypot(
            (finger.x - origin.x).toDouble(),
            (finger.y - origin.y).toDouble(),
        ).toFloat()
        if (distance > config.thresholds.touchSlop) {
            pendingDoubleTapJob?.cancel()
            pendingDoubleTapJob = null
        }

        if (decision is GestureDecision.Trigger && decision.triggerType.isHoldType) {
            val (action, actualType) = actionsFor(b, decision)
            if (action.hasMeaningfulAction()) {
                cancelCheck()
                vibrateFor(b, actualType)
                return resolved(b, decision.actionDirection, actualType, action, decision)
            }
        }
        // 进入 / 离开停留带、滑出 touchSlop 取消长按后，按最新状态重排或停表。
        scheduleCheck()
        return null
    }

    fun onDragEnd(): GestureResolvedActions? {
        cancelCheck()

        val config = sessionConfig ?: return null
        val b = button ?: return null

        val decision = recognizer.onUp(timeProvider(), config)

        when (decision) {
            is GestureDecision.Noop -> {
                reset()
                return null
            }

            is GestureDecision.Trigger -> {
                val (action, actualType) = actionsFor(b, decision)
                // 抬手模式已在停留就绪时振过：同一次手势不补振（否则到点一次、抬手又一次）。
                if (!(config.holdFireOnRelease && holdArmedBuzzed)) {
                    vibrateFor(b, actualType)
                }
                // 传实际回退类型（不是 decision 的名义类型）：面板样式、hold 判定
                // 都按真正执行的动作类型走。
                val result = resolved(b, decision.actionDirection, actualType, action, decision)
                reset()
                return result
            }

            is GestureDecision.PendingDoubleTap -> {
                val (tapActions, _) = actionsFor(b, decision.tapDecision)
                val tapResult = resolved(
                    b,
                    decision.tapDecision.actionDirection,
                    decision.tapDecision.triggerType,
                    tapActions,
                    decision.tapDecision,
                )
                pendingTapResult = tapResult
                pendingDoubleTapJob = coroutineScope.launch {
                    delay(config.thresholds.doubleTapDelayMs)
                    recognizer.clearPendingDoubleTap()
                    if (pendingTapResult == tapResult) settlePendingTap()
                }
                resetSession()
                return null
            }

            is GestureDecision.Cancel -> {
                reset()
                return null
            }
        }
    }

    fun cancel() {
        if (isCanceled) return
        reset()
        isCanceled = true
    }

    fun onDragCancel() {
        recognizer.onCancel()
        pendingTapResult = null
        pendingDoubleTapJob?.cancel()
        pendingDoubleTapJob = null
        reset()
    }

    /** 配置重建 / 管线销毁时调用：取消所有在途定时器，旧会话不再触发动作。 */
    fun dispose() {
        cancel()
    }

    private fun reset() {
        cancelCheck()
        pendingDoubleTapJob?.cancel()
        pendingDoubleTapJob = null
        pendingTapResult = null
        // 任务取消后没有超时兜底，识别器里的「双击待定」必须一起清，
        // 否则下一次单击会被当成双击（G-03）。
        recognizer.clearPendingDoubleTap()
        resetSession()
        isCanceled = false
    }

    private fun settlePendingTap() {
        val result = pendingTapResult
        pendingTapResult = null
        pendingDoubleTapJob?.cancel()
        pendingDoubleTapJob = null
        recognizer.clearPendingDoubleTap()
        if (result != null && result.action.hasMeaningfulAction()) {
            result.button.tryVibrateFor(GestureTriggerType.Tap)
            onResolved(result)
        }
    }

    private fun resetSession() {
        origin = Offset.Unspecified
        finger = Offset.Unspecified
        button = null
        effectiveButton = null
        sessionConfig = null
        isMirrorTouchTarget = false
        triggerDirection = 0
        actionDirection = 0
        lastArmedHoldType = null
        holdArmedBuzzed = false
    }

    private fun resolved(
        button: GestureButton,
        actionDirection: Int,
        triggerType: GestureTriggerType,
        action: StoredAction?,
        decision: GestureDecision.Trigger,
    ): GestureResolvedActions = GestureResolvedActions(
        button = button,
        direction = triggerDirection,
        actionDirection = actionDirection,
        action = action,
        triggerType = triggerType,
        touchPosition = finger,
        decision = decision,
    )

    private fun buildRecognizerConfig(button: GestureButton): GestureConfig {
        val thresholds = thresholdsProvider(button)
        return GestureConfig(
            buttonId = button.id,
            angle = button.angle,
            thresholds = thresholds,
            isMirrorHorizontal = isMirrorTouchTarget,
            hasTapActions = button.tapActions.hasMeaningfulAction(),
            hasDoubleTapActions = button.doubleTapActions.hasMeaningfulAction(),
            hasLongPressActions = button.longPressActions.hasMeaningfulAction(),
            hasActionInDirection = { type, direction ->
                // 回退资格与触发一致：非按住只看滑动俩，按住看四取一（同方向）。
                val types = if (type.isHoldType) {
                    listOf(
                        GestureTriggerType.Slide,
                        GestureTriggerType.LongSlide,
                        GestureTriggerType.SlideHold,
                        GestureTriggerType.LongSlideHold,
                    )
                } else {
                    listOf(GestureTriggerType.Slide, GestureTriggerType.LongSlide)
                }
                types.any { t -> actionByType(button, t, direction).hasMeaningfulAction() }
            },
            holdFireOnRelease = button.holdFireOnRelease,
            holdCancelOnRetreat = button.holdCancelOnRetreat,
        )
    }

    private fun actionsFor(
        button: GestureButton,
        decision: GestureDecision.Trigger,
    ): Pair<StoredAction?, GestureTriggerType> {
        val actualType = actualTypeFor(button, decision.triggerType, decision.actionDirection)
        return actionByType(button, actualType, decision.actionDirection) to actualType
    }

    /** 同方向回退后的实际触发类型；该方向没有任何可用动作时返回名义类型（动作为 null）。 */
    private fun actualTypeFor(
        button: GestureButton,
        type: GestureTriggerType,
        direction: Int,
    ): GestureTriggerType {
        for (candidate in type.sameDirectionFallbackOrder()) {
            if (actionByType(button, candidate, direction).hasMeaningfulAction()) return candidate
        }
        return type
    }

    private fun actionByType(
        button: GestureButton,
        type: GestureTriggerType,
        direction: Int,
    ): StoredAction? = when (type) {
        GestureTriggerType.Tap -> button.tapActions
        GestureTriggerType.DoubleTap -> button.doubleTapActions
        GestureTriggerType.LongPress -> button.longPressActions
        GestureTriggerType.Slide -> button.slideActions.actionBy(direction)
        GestureTriggerType.SlideHold -> button.slideHoldActions.actionBy(direction)
        GestureTriggerType.LongSlide -> button.longSlideActions.actionBy(direction)
        GestureTriggerType.LongSlideHold -> button.longSlideHoldActions.actionBy(direction)
    }

    private fun vibrateFor(button: GestureButton, type: GestureTriggerType) {
        button.tryVibrateFor(type)
    }

    private fun StoredAction?.hasMeaningfulAction(): Boolean = this != null && typeId != Action.NONE_TYPE_ID
}

/**
 * 同方向回退：非按住只在滑动俩之间（Slide↔LongSlide），按住先 hold 后滑动。
 *
 * 主手势与子手势共用同一份顺序：子手势没有独立识别机，但动作选择语义必须一致，
 * 否则「远距离但没配长滑动作」在主手势会回退、在子手势却直接无动作。
 */
internal fun GestureTriggerType.sameDirectionFallbackOrder(): List<GestureTriggerType> = when (this) {
    GestureTriggerType.Slide -> listOf(GestureTriggerType.Slide, GestureTriggerType.LongSlide)

    GestureTriggerType.LongSlide -> listOf(GestureTriggerType.LongSlide, GestureTriggerType.Slide)

    GestureTriggerType.SlideHold -> listOf(
        GestureTriggerType.SlideHold,
        GestureTriggerType.LongSlideHold,
        GestureTriggerType.Slide,
        GestureTriggerType.LongSlide,
    )

    GestureTriggerType.LongSlideHold -> listOf(
        GestureTriggerType.LongSlideHold,
        GestureTriggerType.SlideHold,
        GestureTriggerType.Slide,
        GestureTriggerType.LongSlide,
    )

    else -> listOf(this)
}
