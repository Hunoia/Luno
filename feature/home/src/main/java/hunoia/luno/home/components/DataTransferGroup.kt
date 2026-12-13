package hunoia.luno.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.home.R
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons

/**
 * 主页「数据」组：备份 / 动作深链 / 日志。
 *
 * 三行都指向别的模块的页面，因此只持页面 id（[onOpenPage]），不 import 对方路由。
 */
@Composable
fun DataTransferGroup(
    onOpenPage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    group(
        title = stringResource(R.string.home_section_data),
        modifier = modifier,
    ) {
        row(
            title = stringResource(R.string.backup_settings_entry),
            icon = LunoIcons.SettingsBackupRestore,
            onClick = { onOpenPage("settings.autoBackup") },
        )
        row(
            title = stringResource(hunoia.luno.actions.R.string.action_deep_links),
            icon = LunoIcons.Link,
            onClick = { onOpenPage("actions.select") },
        )
        row(
            title = stringResource(R.string.log_settings_title),
            icon = LunoIcons.BugReport,
            onClick = { onOpenPage("settings.logs") },
        )
    }
}
