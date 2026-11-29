package hunoia.luno.ui.component.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/**
 * 下拉 / 长按菜单的唯一实现（ui-guidelines §4.4.1）。
 *
 * 这里只做**登记**：把内容交给窗口根的 [LunoMenuHost]，由它统一渲染遮罩 + 卡片。
 * 调用点仍然紧挨着触发器写（`LunoMenuButton(state) { … }` + `LunoDropdownMenu(state) { … }`），
 * 但组合位置被提升到整窗最上层——这是「外部点击只关菜单、不穿透」与「按下即开 carry」
 * 同时成立的前提（见 [LunoMenuHost] 的说明）。
 *
 * 交互（§4.4.1）：
 * - 触发器 **DOWN** 即开（`Modifier.lunoMenuTrigger`），`MenuPressTimeoutMillis` 内滑动
 *   超过 touch slop 则让给列表滚动；
 * - 手指不抬起直接滑到目标行松手提交（carry），换行 `hapticMove`；carry 只滑选、不滚卡片；
 * - 卡内第二次按下：短菜单按下即高亮；可滚菜单不铺按下块，拖动一律归滚动
 *   （越过 touch slop 结束按下、松手不提交），点按才选中；
 * - 卡内空白（内衬 / 分割线）按下不关闭；卡外按下松手只关闭菜单，不提交、不穿透。
 *
 * 条目用 [LunoDropdownMenuItem]；[LunoMenuScope] 目前只承载状态。
 */
@Composable
fun LunoDropdownMenu(
    state: LunoMenuState,
    content: @Composable LunoMenuScope.() -> Unit,
) {
    val host = LocalLunoMenuHost.current
    if (host == null) {
        // 窗口根漏挂 LunoMenuHost 是接线错误，不能静默「菜单永远不出现」。
        error("LunoDropdownMenu 必须在 LunoMenuHost 内组合（ui-guidelines §4.4.1）")
    }
    val scope = remember(state) { LunoMenuScope(state) }
    // 每次重组都把最新内容写回宿主（内容里的状态读取在宿主组合里生效）。
    SideEffect { host.entries[state] = LunoMenuEntry(scope, content) }
    DisposableEffect(state) {
        onDispose { host.entries.remove(state) }
    }
}
