package hunoia.luno.ui.component.input

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager

/**
 * 键盘收起后自动清焦点（ui-guidelines §4.1「输入指示」）：输入框不再保持高亮 / 光标，
 * 返回键恢复正常导航，不会出现「键盘没了、输入框还亮着」的半挂态。
 *
 * 所有带输入框的宿主统一调用一次：`LunoPage` / `LunoSheet` / `AnchoredDialog(Content)` /
 * 注释等浮层。它只在 **IME 已翻转为隐藏之后**清焦点，所以与「收起键盘先 `hide()`、
 * 不主动 `clearFocus()`」的时序契约不冲突（见 §3.2 第 7 条：hide 前清焦点会先断
 * `InputConnection`，平台会瞬断键盘再拉回）。
 *
 * **只在「可见 → 隐藏」的翻转上清**，跳过首次组合：宿主刚打开（弹窗 / 页面）时键盘往往还没
 * 起，`imeVisible` 初始就是 false——若首次组合就清，会把刚授予输入框的焦点清掉（`imeAutoShow`
 * 的弹窗踩过：打开瞬间焦点被清、键盘不弹）。故用 `wasVisible` 挡一下，只有 IME **先出现过、
 * 再消失**才清。
 *
 * 派生状态只看「可见 / 不可见」的翻转：IME inset 在键盘动画期间逐帧变化，直接读会让
 * 整屏逐帧重组。
 */
@Composable
fun ClearFocusOnImeHidden() {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(density, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            wasVisible = true
        } else if (wasVisible) {
            // IME 曾出现、现在隐藏 = 真正的「收起」翻转，才清焦点。首次组合（wasVisible 仍
            // false、键盘还没起）不进来，不清掉刚授予的焦点。
            wasVisible = false
            focusManager.clearFocus()
        }
    }
}
