package hunoia.luno.ui.component.menu

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import hunoia.luno.bridge.ui.hapticMove
import hunoia.luno.bridge.ui.hapticTap
import hunoia.luno.ui.theme.MenuPressTimeoutMillis
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 下拉菜单触发器（行 / 图标按钮）：**按下即开**，手指不抬起直接滑到目标行松手选中
 * （ui-guidelines §4.4.1，FlClash `_PopupPressRecognizer` 同款）。
 *
 * 手势分三段：
 * 1. 按下后 [MenuPressTimeoutMillis] 内滑动超过 touch slop → **不展开**，交给父级列表滚动；
 * 2. 超时未滑动 → 在按压点下方展开，进入 carry；100ms 内抬手 → 视为点按展开；
 * 3. carry 期间把 MOVE / UP 的窗口坐标转发给 [LunoMenuState]，命中行显示按下块、松手提交。
 *
 * 第 3 段带 [menuPressMoved] 闸门：**打开菜单的那次按下只有滑过 touch slop 才算滑选**。
 * 卡片可能盖住按点（高菜单上下都放不下时只能贴边），没有这道闸门时，按住超过按压超时
 * 再抬手会把手指底下那一项顺手选掉——用户只是想打开菜单。没动就抬手 = 只是打开，
 * 菜单保持打开、不提交、也不高亮。
 *
 * [inScrollable] 为 false（宿主确定不在滚动容器里，如停靠栏）时立即展开，不做滚动让位；
 * [LunoMenuButton] 默认 true，列表行内的 ⋮ 起手滑动不误触打开。
 *
 * 这里**不挂 `clickable`**：菜单动作在按下时就已完成，再走一次点击会重复打开；
 * 无障碍的点击入口是 [semantics] 里的 `onClick`（锚在行尾，不带 carry）。
 */
@Composable
fun Modifier.lunoMenuTrigger(
    state: LunoMenuState,
    enabled: Boolean = true,
    inScrollable: Boolean = true,
): Modifier {
    val view = LocalView.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val pressTimeout = if (inScrollable) MenuPressTimeoutMillis else 0L
    if (!enabled) {
        return this
    }
    return this
        .onGloballyPositioned { coords = it }
        .semantics(mergeDescendants = true) {
            onClick {
                val bounds: Rect = coords?.boundsInWindow() ?: Rect.Zero
                state.openAt(bounds.bottomLeft)
                true
            }
        }
        .pointerInput(state, pressTimeout) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val downWindow = coords?.localToWindow(down.position) ?: down.position
                // 不在列表里（图标按钮）时立即展开，不做滚动让位。
                val outcome = if (pressTimeout <= 0L) {
                    null
                } else {
                    withTimeoutOrNull(pressTimeout) {
                        awaitPressOutcome(down.id, down.position)
                    }
                }
                if (outcome == PressOutcome.Scrolled) {
                    return@awaitEachGesture
                }
                view.hapticTap()
                state.openAt(downWindow)
                if (outcome == PressOutcome.Tapped) {
                    return@awaitEachGesture
                }
                // carry：手指一直按着，把位移转给菜单做滑选。
                // 打开菜单的那次按下**只有滑过 touch slop 才算滑选**：卡片可能盖住按点，
                // 没动就抬手只是「打开」，不能把手指底下那一项顺手选掉（FlClash 同款）。
                val slopPx = viewConfiguration.touchSlop
                var moved = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val window = coords?.localToWindow(change.position) ?: change.position
                    if (change.changedToUpIgnoreConsumed()) {
                        if (moved) {
                            state.release(window)?.let { id ->
                                state.commit(id)
                            }
                        } else {
                            state.cancelPress()
                        }
                        change.consume()
                        break
                    }
                    if (!moved && menuPressMoved(downWindow, window, slopPx)) {
                        moved = true
                    }
                    if (moved) {
                        val before = state.pressedId
                        state.press(window)
                        if (state.pressedId != before) {
                            view.hapticMove()
                        }
                    }
                    // 菜单已开即模态：没到 slop 也吞掉，别让下层列表跟着滚。
                    change.consume()
                }
            }
        }
}

/**
 * 按压超时前的观察：滑动 → 交给列表滚动；抬手 → 点按；超时 → 进入 carry。
 * 返回 null 由 [withTimeoutOrNull] 表示「保持按住」。
 */
private suspend fun AwaitPointerEventScope.awaitPressOutcome(
    pointerId: PointerId,
    downPosition: Offset,
): PressOutcome {
    while (true) {
        val event = awaitPointerEvent()
        val change: PointerInputChange = event.changes.firstOrNull { it.id == pointerId }
            ?: return PressOutcome.Scrolled
        if ((change.position - downPosition).getDistance() > viewConfiguration.touchSlop) {
            return PressOutcome.Scrolled
        }
        if (change.changedToUpIgnoreConsumed()) {
            // Tapped：把抬手吃掉。菜单在 DOWN 时已经打开，父级 clickable / itemDrag
            // 若也收到这次抬手就会重复执行（典型：剪贴板卡片 ⋮ 点了又触发复制）。
            change.consume()
            return PressOutcome.Tapped
        }
    }
}

private enum class PressOutcome {
    /** 滑动超过 touch slop：交给父级列表滚动，不展开。 */
    Scrolled,

    /** 超时前抬手：点按展开（无 carry）。 */
    Tapped,
}
