package hunoia.luno.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.home.R
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons

@Composable
fun DataTransferGroup(
    onBackupSettingsClick: () -> Unit,
    onActionSelectClick: () -> Unit,
    onLogSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    group(
        title = stringResource(R.string.home_section_data),
        modifier = modifier,
    ) {
        row(
            title = stringResource(R.string.backup_settings_entry),
            icon = LunoIcons.SettingsBackupRestore,
            onClick = onBackupSettingsClick,
        )
        row(
            title = stringResource(hunoia.luno.actions.R.string.action_deep_links),
            icon = LunoIcons.Link,
            onClick = onActionSelectClick,
        )
        row(
            title = stringResource(R.string.log_settings_title),
            icon = LunoIcons.BugReport,
            onClick = onLogSettingsClick,
        )
    }
}
