package hunoia.luno.ui.home

import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import hunoia.luno.actions.library.libraryCategoryOf
import hunoia.luno.domain.action.ActionCatalog
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * 主页外壳的功能球与它按页弹出的菜单（原先内联在 `HomeScreen`，按文件体量门禁拆出）。
 *
 * 只承载「当前页的添加动作」这一族 UI；打开 / 关闭状态仍由 `HomeScreen` 持有。
 */

/** 底栏功能球：当前页的「添加」动作；没有可添加内容的页面为 null（整颗球隐藏）。 */
internal class DockFunctionBall(
    val icon: LunoIcon,
    val label: String,
    val onClick: () -> Unit,
)

/** 记录页 + 号：新建习惯 / 待办 / 指标 / 笔记。 */
@Composable
internal fun RecordAddMenu(
    state: LunoMenuState,
    onHabit: () -> Unit,
    onTodo: () -> Unit,
    onMetric: () -> Unit,
    onNote: () -> Unit,
) {
    LunoDropdownMenu(state = state) {
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.records.R.string.habit_add),
            leadingIcon = { Icon(LunoIcons.AddTask.vector, contentDescription = null) },
            onClick = onHabit,
        )
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.records.R.string.todo_add),
            leadingIcon = { Icon(LunoIcons.PlaylistAdd.vector, contentDescription = null) },
            onClick = onTodo,
        )
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.records.R.string.trend_add),
            leadingIcon = { Icon(LunoIcons.AddChart.vector, contentDescription = null) },
            onClick = onMetric,
        )
        LunoDropdownMenuItem(
            text = stringResource(hunoia.luno.records.R.string.note_add),
            leadingIcon = { Icon(LunoIcons.Description.vector, contentDescription = null) },
            onClick = onNote,
        )
    }
}

/** 动作库 + 号的类型菜单：LunoDropdownMenu（同规则页优先级菜单风格），锚定 FAB。 */
@Composable
internal fun LibraryTypeMenu(
    state: LunoMenuState,
    onSelect: (String) -> Unit,
) {
    val grouped = remember {
        ActionCatalog.libraryDefinitions()
            .sortedBy { libraryCategoryOf(it.typeId).ordinal }
    }
    LunoDropdownMenu(state = state) {
        grouped.forEach { def ->
            LunoDropdownMenuItem(
                text = def.name,
                leadingIcon = { LunoIcons.byId(def.iconId)?.let { Icon(it.vector, contentDescription = null) } },
                onClick = { onSelect(def.typeId) },
            )
        }
    }
}
