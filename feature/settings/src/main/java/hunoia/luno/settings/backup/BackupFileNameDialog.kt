package hunoia.luno.settings.backup

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import hunoia.luno.core.backup.BackupFileNameTemplate
import hunoia.luno.settings.R
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons

/**
 * 编辑备份文件名模板：输入框 + 占位符说明 + 实时预览。
 *
 * 单独成文件：把一个可变状态（草稿）从设置页里拆出，避免页面状态散落触发门禁。
 */
@Composable
internal fun FileNameTemplateDialog(
    titleRes: Int,
    initial: String,
    appName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    val preview = BackupFileNameTemplate.render(draft, appName, System.currentTimeMillis())
    val focusRequester = remember { FocusRequester() }
    AnchoredDialog(onDismiss = onDismiss, imeAutoShow = true) { dismiss ->
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        // 窗口拿到焦点后再请求焦点，键盘由 AnchoredDialog 内置的 ShowImeOnOpen 拉起。
        FocusWhenWindowReady(focusRequester)
        LunoDialogField(
            value = draft,
            onValueChange = { draft = it },
            label = stringResource(R.string.auto_backup_file_name_field_label),
            focusRequester = focusRequester,
        )
        Text(
            text = stringResource(R.string.auto_backup_file_name_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.auto_backup_file_name_preview, preview),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(draft)
                dismiss()
            },
        )
    }
}
