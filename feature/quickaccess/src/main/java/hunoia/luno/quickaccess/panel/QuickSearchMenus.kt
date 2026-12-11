package hunoia.luno.quickaccess.panel

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import hunoia.luno.quickaccess.R
import hunoia.luno.quickaccess.query.SearchAction
import hunoia.luno.quickaccess.query.SearchActionLabel
import hunoia.luno.quickaccess.query.SearchResult
import hunoia.luno.quickaccess.query.isPinnable
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.rememberLunoMenuState

/**
 * 结果操作菜单：锚定行尾 3 点/钉住按钮，业务动作 + 通用 Pin。
 *
 * **上下文菜单例外**：结果行的点按是主操作（执行结果），菜单只能由长按 / 行尾 3 点打开，
 * 因此这里保留受控的 `expanded` 入口，不改成「按下即开 + carry」——否则行本身的点击会被
 * 菜单抢走。菜单打开后，第二次按下仍然走同一套按下即高亮 / 滑动选择。
 */
@Composable
internal fun ResultActionMenu(
    result: SearchResult,
    query: String,
    pinned: Boolean,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onAction: (SearchAction, String) -> Unit,
    onTogglePin: (String, String) -> Unit,
    clipPinned: Boolean? = null,
    onToggleClipPin: (() -> Unit)? = null,
) {
    val items = buildList {
        result.actions.forEach { item ->
            add(MenuActionItem(item.label) { onAction(item.action, query) })
        }
        if (clipPinned != null && onToggleClipPin != null) {
            add(
                MenuActionItem(
                    SearchActionLabel.Res(
                        if (clipPinned) R.string.quick_search_unpin else R.string.quick_search_pin,
                    ),
                ) { onToggleClipPin() },
            )
        }
        if (result.isPinnable() && query.isNotBlank()) {
            add(
                MenuActionItem(
                    SearchActionLabel.Res(
                        if (pinned) R.string.search_action_unpin else R.string.search_action_pin,
                    ),
                ) { onTogglePin(query, result.key) },
            )
        }
    }
    if (items.isEmpty()) return
    val state = rememberLunoMenuState()
    // 受控入口与内部打开态双向同步：调用方置 true 时在行尾锚点打开；菜单自己关掉时回报。
    LaunchedEffect(expanded) {
        if (expanded) state.openAt(null) else state.dismiss()
    }
    LaunchedEffect(state.isOpen) {
        if (!state.isOpen && expanded) onDismiss()
    }
    LunoDropdownMenu(state = state) {
        items.forEach { item ->
            LunoDropdownMenuItem(
                text = item.label.resolve(),
                onClick = item.onClick,
            )
        }
    }
}

private data class MenuActionItem(
    val label: SearchActionLabel,
    val onClick: () -> Unit,
)

/** 历史卡三点菜单：只提供删除，破坏性红色项。 */
@Composable
internal fun HistoryActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    val state = rememberLunoMenuState()
    LaunchedEffect(expanded) {
        if (expanded) state.openAt(null) else state.dismiss()
    }
    LaunchedEffect(state.isOpen) {
        if (!state.isOpen && expanded) onDismiss()
    }
    LunoDropdownMenu(state = state) {
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.design.R.string.delete),
            onClick = onDelete,
            isError = true,
        )
    }
}

@Composable
private fun SearchActionLabel.resolve(): String = when (this) {
    is SearchActionLabel.Res -> stringResource(id)
    is SearchActionLabel.Literal -> text
}
