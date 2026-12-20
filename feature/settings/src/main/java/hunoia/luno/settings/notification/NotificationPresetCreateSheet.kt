package hunoia.luno.settings.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import hunoia.luno.settings.R
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.SegmentedRows
import hunoia.luno.ui.component.row.segmentedRows
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconBadgeIconSize
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.SheetContentTopPadding

/** 新建预设：先选岛形态模板，或复制当前全局预设。 */
@Composable
internal fun NotificationPresetCreateSheet(
    onDismiss: () -> Unit,
    onCreateFromForm: (IslandFormId) -> Unit,
    onCopyGlobal: () -> Unit,
) {
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.notification_preset_new_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            Text(
                text = stringResource(R.string.notification_preset_new_from_form),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val rows = segmentedRows {
                IslandFormTemplates.all.forEach { form ->
                    item { shape ->
                        LunoSettingsRow(
                            title = stringResource(form.titleRes),
                            subtitle = stringResource(form.descriptionRes),
                            leading = { FormBadge(form.icon) },
                            shape = shape,
                            onClick = { onCreateFromForm(form.id) },
                        )
                    }
                }
                item { shape ->
                    LunoSettingsRow(
                        title = stringResource(R.string.notification_preset_new_copy_global),
                        leading = { FormBadge(LunoIcons.ContentCopy) },
                        shape = shape,
                        onClick = onCopyGlobal,
                    )
                }
            }
            SegmentedRows(rows)
        }
    }
}

@Composable
private fun FormBadge(icon: LunoIcon) {
    Box(
        modifier = Modifier
            .size(RowIconBadgeSize)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(RowIconBadgeIconSize),
        )
    }
}
