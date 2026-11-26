package hunoia.luno.quickaccess.panel

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.quickaccess.R
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.AnchoredDialog

/**
 * 图文双模式「每次询问」的选择器：点引擎时问一次走文字搜索还是分享图片。
 *
 * 用 [AnchoredDialog] 而不是下拉菜单：两个选项语义不同（一个开网页、一个拉起选图），
 * 需要能读完整描述，菜单行放不下。选中即执行，不设确认按钮。
 */
@Composable
internal fun ContentModeDialog(
    onDismiss: () -> Unit,
    onTextSearch: () -> Unit,
    onShareImage: () -> Unit,
) {
    AnchoredDialog(onDismiss = { onDismiss() }) { dismiss ->
        Text(
            text = stringResource(R.string.search_engine_content_ask_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        group {
            selectableRow(
                title = stringResource(R.string.search_engine_content_text),
                subtitle = stringResource(R.string.search_engine_content_text_desc),
                selected = false,
                onSelectedChange = {
                    dismiss()
                    onTextSearch()
                },
            )
            selectableRow(
                title = stringResource(R.string.search_engine_content_image),
                subtitle = stringResource(R.string.search_engine_content_image_desc),
                selected = false,
                onSelectedChange = {
                    dismiss()
                    onShareImage()
                },
            )
        }
    }
}
