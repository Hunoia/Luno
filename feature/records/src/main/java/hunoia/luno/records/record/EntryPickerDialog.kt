package hunoia.luno.records.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.Entry
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.theme.BadgeIconSize
import hunoia.luno.ui.theme.SheetListMaxHeight
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.toColor

/**
 * 记录项选择弹窗：给面板内置部件（历史 / 热力图 / 记数）添加时指定目标记录项。
 * 选中即回调，由调用方把 entryId 写进 `Kind.Internal.params`（architecture §9.2）。
 */
@Composable
fun EntryPickerDialog(
    entries: List<Entry>,
    onSelect: (Entry) -> Unit,
    onDismiss: () -> Unit,
    titleRes: Int = R.string.entry_pick_title,
) {
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.entry_pick_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = SheetListMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                entries.forEach { entry ->
                    LunoSettingsRow(
                        title = entry.name,
                        modifier = Modifier.fillMaxWidth(),
                        leading = {
                            Box(
                                Modifier
                                    .size(BadgeIconSize)
                                    .clip(CircleShape)
                                    .background(entry.colorSpec.toColor()),
                            )
                        },
                        trailing = {},
                        shape = SmallShape,
                        onClick = {
                            onSelect(entry)
                            dismiss()
                        },
                    )
                }
            }
        }
        PressTextButton(
            onClick = dismiss,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(hunoia.luno.design.R.string.cancel))
        }
    }
}
