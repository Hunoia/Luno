package hunoia.luno.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.R
import hunoia.luno.ui.component.HomeDockSide
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding

/**
 * 「全部页面」弹层：六个一级页 + 当前归属，点已分配页正常切 tab，点未分配页作为当前页打开
 * （底栏没有展开胶囊，返回键回默认主页）。
 */
@Composable
fun AllPagesSheet(
    plan: HomeDockPlan,
    current: MainTab,
    onDismissRequest: () -> Unit,
    onSelect: (MainTab) -> Unit,
) {
    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.dock_all_pages),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
        ) {
            group(subtitle = stringResource(R.string.dock_all_pages_hint)) {
                MainTab.entries.forEach { tab ->
                    val groupLabel = when (plan.sideOf(tab)) {
                        HomeDockSide.NAV -> stringResource(R.string.dock_group_left)
                        HomeDockSide.SECONDARY -> stringResource(R.string.dock_group_right)
                        null -> stringResource(R.string.dock_unassigned)
                    }
                    row(
                        title = stringResource(tab.titleRes),
                        subtitle = groupLabel,
                        icon = tab.icon,
                        onClick = { onSelect(tab) },
                        stateDescription = if (tab == current) {
                            stringResource(R.string.common_selected)
                        } else {
                            null
                        },
                        trailing = if (tab == current) {
                            {
                                Icon(
                                    imageVector = LunoIcons.Check.vector,
                                    contentDescription = null,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}
