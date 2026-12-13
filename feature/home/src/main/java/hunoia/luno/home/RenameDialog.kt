package hunoia.luno.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.home.R
import hunoia.luno.ui.component.sheet.TextInputDialog

/** 重命名：单字段输入（预填原名），自动聚焦，回车即确认。 */
@Composable
fun RenameDialog(
    target: RenameTarget?,
    onDismissRequest: () -> Unit,
    onConfirm: (RenameTarget, String) -> Unit,
) {
    target ?: return
    TextInputDialog(
        title = stringResource(R.string.rename),
        label = "",
        initialValue = target.name,
        onDismissRequest = onDismissRequest,
        onConfirm = { onConfirm(target, it) },
    )
}
