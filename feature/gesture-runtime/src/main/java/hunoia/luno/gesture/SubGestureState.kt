package hunoia.luno.gesture

import android.annotation.SuppressLint
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import hunoia.luno.action.model.Action
import hunoia.luno.config.model.GestureTriggerType
import hunoia.luno.config.model.data.SubGesture
import hunoia.luno.config.model.data.SubGestureSettings
import hunoia.luno.core.domain.StoredAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val MAX_SUB_GESTURE_DEPTH = 3

data class SubGestureResolvedActions(
    val subGesture: SubGesture,
    val direction: Int,
    val action: StoredAction?,
    val triggerType: GestureTriggerType,
    val touchPosition: Offset,
    /** 合成的识别结果（子手势无独立识别机，方向即动作方向）。 */
    val decision: GestureDecision.Trigger,
)

/**
 * 进入子手势会话的结果。
 *
 * `Disabled` / `Missing` 不能静默：两者在配置里都「看得见」——禁用是用户自己关的开关，
 * 悬空引用是目标被删——送到执行层只会被当成 `Action.SubGesture` 空操作，表现为点了没反应。
 */
enum class SubGestureEntry {
    /** 已进入会话。 */
    Entered,

    /** 目标子手势被禁用（开关关掉，但仍可选、可被引用）。 */
    Disabled,

    /** 引用的子手势已不存在。 */
    Missing,

    /** 不是子手势动作，或超过嵌套深度：静默忽略。 */
    Ignored,
}

class SubGestureState(
    private val scope: CoroutineScope,
    private val subGestureSettings: SubGestureSettings,
    /**
     * 子手势模式切换通知：`(进入, 初始点, 子手势, 释手进入)`。
     * [subGesture] 为 null = 退出模式；进入时给整个子手势，overlay 据此以初始点为
     * 圆心画扇区边界线 + 短/长滑范围圆（[SubGesture.showAngleGuide] 关闭时不画）。
     * [releaseEntry] = 手指已抬起才进入（抬手触发 / 面板点选 / 悬浮球点按）：窗口用
     * 全屏触摸窗接管第二次按下；按着进入时窗口只做视觉，保持小方块。
     */
    private val onModeChanged: (
        inSubGesture: Boolean,
        center: Offset,
        subGesture: SubGesture?,
        releaseEntry: Boolean,
    ) -> Unit,
    /** 会话内重新按下：判定圆心已换到新按点，示意跟着搬过去。 */
    private val onCenterChanged: (Offset) -> Unit = {},
    /** 单调时间源；默认 `SystemClock.uptimeMillis`，单测注入假时钟以验证按住类触发。 */
    private val nowMs: () -> Long = SystemClock::uptimeMillis,
    /** 定时到点直接触发（非抬手模式）的结果出口：手指静止时也要能点火。 */
    private val onResolved: (SubGestureResolvedActions) -> Unit = {},
) {
    var activeSubGesture by mutableStateOf<SubGesture?>(null)
        private set
    var subGestureAccum by mutableStateOf(Offset.Zero)
        private set
    var origin by mutableStateOf(Offset.Unspecified)
        private set
    var finger by mutableStateOf(Offset.Unspecified)
        private set
    var subGestureDepth by mutableIntStateOf(0)
        private set
    var lastResolvedActionSubGesture by mutableStateOf<SubGesture?>(null)
        private set
    private var timeoutJob by mutableStateOf<Job?>(null)
    private var holdTickJob: Job? = null

    /** null = 未开始计时（不用 0 作哨兵：注入时钟可能从 0 开始）。 */
    private var slideHoldFirstTriggerMs: Long? = null
    private var longSlideHoldFirstTriggerMs: Long? = null
    private var directTriggered = false

    /** 抬手模式下已就绪的停留类型（只用于振动反馈，点火仍由 [onDragEnd] 按抬手时刻重算）；同一时刻最多一种。 */
    private var armedHoldType: GestureTriggerType? = null

    /** 上一条 onDrag 的 armed 类型：抬手模式下的振动边沿判定（离开带置 null 会复位）。 */
    private var lastArmedHoldType: GestureTriggerType? = null

    /** 本次手势已在停留就绪时振过：抬手结算不补振（否则到点一次、抬手又一次）。 */
    private var holdArmedBuzzed = false

    /** 本次会话停留曾就绪（离开条件带也不清）：抬手模式下据此判断「已承诺停留」。 */
    private var holdArmedOnce = false

    /** 本次会话到达过的最远距离（px）：松手距离明显小于它 = 往回滑。 */
    private var maxDistance = 0f

    val isActive: Boolean get() = activeSubGesture != null

    /**
     * 进入子手势会话。
     * @param holdFire 进入时**手指是否还按着**：true = 同一只手指继续拖（触钮停留/滑动进入、
     *   面板项长按点火），触摸窗只做视觉；false = 手指已抬/无手指（面板项点选、悬浮球点按），
     *   触摸窗才是触摸源。两种入口的振动各自可关（[SubGesture.holdFireVibrate] / [SubGesture.overlayVibrate]）。
     */
    fun tryEnterSubGesture(
        action: StoredAction,
        touchPosition: Offset,
        holdFire: Boolean = false,
    ): SubGestureEntry {
        if (action.typeId != "internal.subGesture") return SubGestureEntry.Ignored
        val id = (action.params["id"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            ?: return SubGestureEntry.Ignored
        val target = subGestureSettings.subGestures.firstOrNull { it.id == id }
            ?: return SubGestureEntry.Missing
        // 禁用 = 仍可选、可被引用，只在实际触发时说清楚（开关语义取「禁用」而不是「不存在」）。
        if (!target.enabled) return SubGestureEntry.Disabled
        if (subGestureDepth >= MAX_SUB_GESTURE_DEPTH) return SubGestureEntry.Ignored
        activeSubGesture = target
        origin = validOrUnspecified(touchPosition)
        finger = origin
        subGestureAccum = Offset.Zero
        slideHoldFirstTriggerMs = null
        longSlideHoldFirstTriggerMs = null
        directTriggered = false
        armedHoldType = null
        lastArmedHoldType = null
        holdArmedBuzzed = false
        holdArmedOnce = false
        maxDistance = 0f
        subGestureDepth += 1
        cancelHoldTick()
        scheduleTimeout()
        if (holdFire) target.tryVibrateHoldFire() else target.tryVibrateOverlay()
        onModeChanged(true, origin, target, !holdFire)
        return SubGestureEntry.Entered
    }

    fun onDragStart(offset: Offset): Boolean {
        if (!isActive) return false
        // 触摸窗里再按下：会话级反馈（与方向动作的四个振动开关分开）。
        activeSubGesture?.tryVibratePress()
        origin = validOrUnspecified(offset)
        finger = origin
        subGestureAccum = Offset.Zero
        slideHoldFirstTriggerMs = null
        longSlideHoldFirstTriggerMs = null
        directTriggered = false
        armedHoldType = null
        lastArmedHoldType = null
        holdArmedBuzzed = false
        holdArmedOnce = false
        maxDistance = 0f
        cancelHoldTick()
        restartTimeout()
        if (origin.hasFiniteCoordinates()) onCenterChanged(origin)
        return true
    }

    fun onDrag(dragAmount: Offset): SubGestureResolvedActions? {
        if (!isActive) return null
        finger = if (finger.hasFiniteCoordinates()) finger + dragAmount else dragAmount
        subGestureAccum = if (origin.hasFiniteCoordinates() && finger.hasFiniteCoordinates()) finger - origin else subGestureAccum + dragAmount
        val sg = activeSubGesture ?: return null
        val distance = kotlin.math.hypot(subGestureAccum.x, subGestureAccum.y)
        if (distance > maxDistance) maxDistance = distance
        val band = holdBandFor(distance, sg.triggerDistance.toFloat(), sg.effectiveLongSlideTriggerDistance.toFloat())
        syncHoldBand(band)
        if (!directTriggered && band != HoldBand.None) {
            val firstReached = holdFirstReachedMs(band)
            val delayMs = holdDelayMs(sg, band)
            val type = band.holdTriggerType()
            if (firstReached != null && delayMs != null && type != null &&
                nowMs() - firstReached >= delayMs
            ) {
                val direction = sg.angle.directionOf(subGestureAccum)
                val (action, actualType) = actionsFor(sg, type, direction)
                if (action.hasMeaningfulAction()) {
                    // 抬手模式：到点只标就绪（供振动），点火推迟到 onDragEnd 按抬手时刻重算。
                    if (sg.holdFireOnRelease) {
                        armedHoldType = type
                        holdArmedOnce = true
                    } else {
                        directTriggered = true
                        cancelHoldTick()
                        return resolve(sg, direction, actualType)
                    }
                }
            }
        }
        syncArmedVibration(sg)
        scheduleHoldTick(sg)
        return null
    }

    /** 按当前条件带更新「进入带时刻」与离开带时的 armed 复位（与主手势策略同口径）。 */
    private fun syncHoldBand(band: HoldBand) {
        if (band == HoldBand.LongSlideHold) {
            if (longSlideHoldFirstTriggerMs == null) longSlideHoldFirstTriggerMs = nowMs()
        } else {
            longSlideHoldFirstTriggerMs = null
            if (armedHoldType == GestureTriggerType.LongSlideHold) armedHoldType = null
        }
        if (band == HoldBand.SlideHold) {
            if (slideHoldFirstTriggerMs == null) slideHoldFirstTriggerMs = nowMs()
        } else {
            slideHoldFirstTriggerMs = null
            if (armedHoldType == GestureTriggerType.SlideHold) armedHoldType = null
        }
    }

    private fun holdFirstReachedMs(band: HoldBand): Long? = when (band) {
        HoldBand.LongSlideHold -> longSlideHoldFirstTriggerMs
        HoldBand.SlideHold -> slideHoldFirstTriggerMs
        HoldBand.None -> null
    }

    private fun holdDelayMs(sg: SubGesture, band: HoldBand): Long? = when (band) {
        HoldBand.LongSlideHold -> sg.longSlideHoldTriggerDelayMs
        HoldBand.SlideHold -> sg.slideHoldTriggerDelayMs
        HoldBand.None -> null
    }

    /** 抬手模式：停留到点只标就绪（不点火），振动在就绪边沿响一次。 */
    private fun syncArmedVibration(sg: SubGesture) {
        if (!sg.holdFireOnRelease) return
        val armed = armedHoldType
        if (armed != null && armed != lastArmedHoldType) {
            sg.tryVibrateFor(armed)
            holdArmedBuzzed = true
        }
        lastArmedHoldType = armed
    }

    /**
     * 手指静止时系统可能不再派发 MOVE：按当前条件带的到点时刻排定时器，
     * 到点直接结算（抬手模式只补振动就绪，直接模式点火并走 [onResolved]）。
     */
    private fun scheduleHoldTick(sg: SubGesture) {
        cancelHoldTick()
        if (!isActive || directTriggered) return
        val distance = kotlin.math.hypot(subGestureAccum.x, subGestureAccum.y)
        val band = holdBandFor(distance, sg.triggerDistance.toFloat(), sg.effectiveLongSlideTriggerDistance.toFloat())
        if (band == HoldBand.None) return
        val type = band.holdTriggerType() ?: return
        if (armedHoldType == type) return
        val firstReached = holdFirstReachedMs(band) ?: return
        val delayMs = holdDelayMs(sg, band) ?: return
        val waitMs = (firstReached + delayMs - nowMs()).coerceAtLeast(0L)
        holdTickJob = scope.launch {
            delay(waitMs)
            holdTickJob = null
            onHoldTick()
        }
    }

    private fun cancelHoldTick() {
        holdTickJob?.cancel()
        holdTickJob = null
    }

    private fun onHoldTick() {
        if (!isActive) return
        val sg = activeSubGesture ?: return
        val distance = kotlin.math.hypot(subGestureAccum.x, subGestureAccum.y)
        val band = holdBandFor(distance, sg.triggerDistance.toFloat(), sg.effectiveLongSlideTriggerDistance.toFloat())
        if (band == HoldBand.None) return
        val type = band.holdTriggerType() ?: return
        val firstReached = holdFirstReachedMs(band) ?: return
        val delayMs = holdDelayMs(sg, band) ?: return
        if (directTriggered) return
        if (nowMs() - firstReached < delayMs) {
            scheduleHoldTick(sg)
            return
        }
        val direction = sg.angle.directionOf(subGestureAccum)
        val (action, actualType) = actionsFor(sg, type, direction)
        if (!action.hasMeaningfulAction()) return
        if (sg.holdFireOnRelease) {
            armedHoldType = type
            holdArmedOnce = true
            syncArmedVibration(sg)
            return
        }
        directTriggered = true
        val resolved = resolve(sg, direction, actualType)
        onResolved(resolved)
    }

    fun onDragEnd(): SubGestureResolvedActions? {
        if (!isActive) return null
        if (directTriggered) {
            clear()
            return null
        }
        val sg = activeSubGesture ?: return null
        val distance = kotlin.math.hypot(subGestureAccum.x, subGestureAccum.y)
        val direction = sg.angle.directionOf(subGestureAccum)
        // 抬手模式：先在抬手时刻按所在条件带重算停留结算；没触发再落普通滑动（滑远松手=滑动）。
        if (sg.holdFireOnRelease) {
            val settled = settleHoldOnRelease(sg, distance, direction)
            if (settled != null) return settled
        }
        // 停留已就绪后往回滑松手 = 取消：不把「反悔」结算成一次普通滑动。
        // 继续往外滑时松手距离就是本次最远距离，仍按普通滑动结算。
        val retreated = sg.holdCancelOnRetreat &&
            holdArmedOnce &&
            isHoldRetreated(
                maxDistance = maxDistance,
                distance = distance,
                touchSlop = 0f,
                triggerDistance = sg.triggerDistance.toFloat(),
            )
        val nominalType = when {
            retreated -> null
            distance >= sg.effectiveLongSlideTriggerDistance -> GestureTriggerType.LongSlide
            distance >= sg.triggerDistance -> GestureTriggerType.Slide
            else -> null
        }
        if (nominalType != null) {
            val (action, actualType) = actionsFor(sg, nominalType, direction)
            if (action.hasMeaningfulAction()) {
                return resolve(sg, direction, actualType)
            }
        }
        subGestureAccum = Offset.Zero
        return null
    }

    /**
     * 抬手模式下的停留结算（与触钮 `GestureStrategy.settleHoldOnRelease` 同语义）：
     * 判据在抬手时刻重算——仍在同一条件带（计时非 null，离开带已被清）+ 已停够 +
     * 该方向有动作才点火。不读 [armedHoldType]：手指完全静止时可能一个 MOVE 都收不到，
     * armed 永远推进不到位；而「进入条件带的时刻」在抬手时仍然有效，点火不依赖振动是否响过。
     */
    private fun settleHoldOnRelease(
        sg: SubGesture,
        distance: Float,
        direction: Int,
    ): SubGestureResolvedActions? {
        val band = holdBandFor(distance, sg.triggerDistance.toFloat(), sg.effectiveLongSlideTriggerDistance.toFloat())
        if (band == HoldBand.None) return null
        val delayMs = holdDelayMs(sg, band) ?: return null
        val type = settledHoldType(
            nowMs = nowMs(),
            band = band,
            expected = band,
            firstReachedMs = holdFirstReachedMs(band),
            delayMs = delayMs,
        ) ?: return null
        val (action, actualType) = actionsFor(sg, type, direction)
        if (!action.hasMeaningfulAction()) return null
        return resolve(sg, direction, actualType)
    }

    fun onDragCancel() {
        if (!isActive) return
        clear()
    }

    fun clear(notifyService: Boolean = true) {
        activeSubGesture = null
        lastResolvedActionSubGesture = null
        origin = Offset.Unspecified
        subGestureAccum = Offset.Zero
        finger = Offset.Unspecified
        slideHoldFirstTriggerMs = null
        longSlideHoldFirstTriggerMs = null
        directTriggered = false
        armedHoldType = null
        lastArmedHoldType = null
        holdArmedBuzzed = false
        holdArmedOnce = false
        maxDistance = 0f
        subGestureDepth = 0
        timeoutJob?.cancel()
        timeoutJob = null
        cancelHoldTick()
        if (notifyService) onModeChanged(false, Offset.Unspecified, null, false)
    }

    /** 配置重建 / 管线销毁时调用：取消定时器并通知服务退出当前子手势模式。 */
    fun dispose() {
        cancelHoldTick()
        if (isActive) {
            clear(notifyService = true)
        } else {
            timeoutJob?.cancel()
            timeoutJob = null
            activeSubGesture = null
            subGestureDepth = 0
        }
    }

    private fun scheduleTimeout() {
        timeoutJob?.cancel()
        val ms = activeSubGesture?.timeoutMs ?: return
        timeoutJob = scope.launch {
            delay(ms)
            // 超时自动收会话：先把子手势留下（clear 会清掉 activeSubGesture），再清。
            val expired = activeSubGesture
            clear()
            expired?.tryVibrateTimeout()
        }
    }

    private fun restartTimeout() {
        scheduleTimeout()
    }

    @SuppressLint("MissingPermission")
    private fun resolve(
        subGesture: SubGesture,
        direction: Int,
        triggerType: GestureTriggerType,
    ): SubGestureResolvedActions {
        val action = actionByType(subGesture, triggerType, direction)
        lastResolvedActionSubGesture = subGesture
        activeSubGesture = null
        timeoutJob?.cancel()
        timeoutJob = null
        cancelHoldTick()
        val touchPosition = when {
            finger.hasFiniteCoordinates() -> finger
            origin.hasFiniteCoordinates() -> origin
            else -> Offset.Unspecified
        }
        origin = Offset.Unspecified
        subGestureAccum = Offset.Zero
        finger = Offset.Unspecified
        slideHoldFirstTriggerMs = null
        longSlideHoldFirstTriggerMs = null
        armedHoldType = null
        lastArmedHoldType = null
        holdArmedOnce = false
        maxDistance = 0f
        // 抬手模式已在停留就绪时振过：同一次手势不补振（否则到点一次、抬手又一次）。
        // 手指静止收不到 MOVE 时 holdArmedBuzzed 为 false，抬手结算仍会振（补偿），与触钮一致。
        if (!(subGesture.holdFireOnRelease && holdArmedBuzzed)) {
            subGesture.tryVibrateFor(triggerType)
        }
        holdArmedBuzzed = false
        directTriggered = false
        onModeChanged(false, Offset.Unspecified, null, false)
        return SubGestureResolvedActions(
            subGesture,
            direction,
            action,
            triggerType,
            touchPosition,
            GestureDecision.Trigger(triggerType, direction, direction),
        )
    }

    /**
     * 同方向回退与主手势一致：返回（动作，实际类型）。
     * 震动与解析结果按实际类型走，不按名义类型。
     */
    private fun actionsFor(
        subGesture: SubGesture,
        primary: GestureTriggerType,
        direction: Int,
    ): Pair<StoredAction?, GestureTriggerType> {
        for (type in primary.sameDirectionFallbackOrder()) {
            val action = actionByType(subGesture, type, direction)
            if (action.hasMeaningfulAction()) return action to type
        }
        return null to primary
    }

    private fun actionByType(
        subGesture: SubGesture,
        type: GestureTriggerType,
        direction: Int,
    ): StoredAction? = when (type) {
        GestureTriggerType.Slide -> subGesture.slideActionFor(direction)
        GestureTriggerType.SlideHold -> subGesture.slideHoldActionFor(direction)
        GestureTriggerType.LongSlide -> subGesture.longSlideActionFor(direction)
        GestureTriggerType.LongSlideHold -> subGesture.longSlideHoldActionFor(direction)
        else -> null
    }

    private fun Offset.hasFiniteCoordinates(): Boolean = x.isFinite() && y.isFinite()

    private fun validOrUnspecified(offset: Offset): Offset = if (offset.hasFiniteCoordinates()) offset else Offset.Unspecified

    private fun StoredAction?.hasMeaningfulAction(): Boolean = this != null && typeId != Action.NONE_TYPE_ID
}
