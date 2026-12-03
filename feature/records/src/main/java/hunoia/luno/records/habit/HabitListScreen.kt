package hunoia.luno.records.habit

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.icon.LunoIcons

/**
 * 习惯列表整页：记录中心「查看全部」的落点。
 *
 * 习惯不再占一级 tab；内容复用 [HabitListContent]（今日分组 + 打卡 / 撤销口径单一实现），
 * 这里只补页面骨架与新建入口，避免两份列表逻辑漂移。
 */
@Composable
fun HabitListScreen(
    onBack: () -> Unit,
    onOpenHabit: (habitId: String) -> Unit,
    onNewHabit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LunoPage(
        title = stringResource(R.string.habit_list_title),
        modifier = modifier,
        onBack = onBack,
        actions = {
            PressIconButton(onClick = onNewHabit) {
                Icon(
                    imageVector = LunoIcons.Add.vector,
                    contentDescription = stringResource(R.string.habit_add),
                )
            }
        },
    ) {
        HabitListContent(
            onOpenHabit = onOpenHabit,
            onNewHabit = onNewHabit,
            state = rememberLazyListState(),
        )
    }
}
