package hunoia.luno.gridpanel.trend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.TrendBackfillThresholdMillis
import hunoia.luno.config.model.TrendEntry
import hunoia.luno.config.model.TrendMaxNoteLength
import hunoia.luno.config.model.TrendMetric
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.theme.ListSpacing

/**
 * 已保存记录的编辑：字段值、备注、记录时间都可改；删除单独二次确认。
 *
 * 只允许改这一条，不影响指标或其他记录。
 */
@Composable
fun TrendEntryEditDialog(
    metric: TrendMetric,
    entry: TrendEntry,
    onDismiss: () -> Unit,
    onSave: (TrendEntry) -> Unit,
    onDelete: () -> Unit,
) {
    val measured = metric.measuredFields
    var texts by remember(entry.id, metric.fields) {
        mutableStateOf(
            measured.map { field ->
                entry.valueOf(field.id)?.let { formatTrendValue(it, metric.safeDecimals) }.orEmpty()
            },
        )
    }
    var note by remember(entry.id) { mutableStateOf(entry.note) }
    var atMillis by remember(entry.id) { mutableLongStateOf(entry.atMillis) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val focusRequesters = remember(measured.size) { List(measured.size) { FocusRequester() } }
    val parsed = parseTrendFieldValues(metric, texts)
    val future = atMillis > System.currentTimeMillis() + 5 * 60 * 1000L
    val backfilled = atMillis < System.currentTimeMillis() - TrendBackfillThresholdMillis

    AnchoredDialog(
        onDismiss = onDismiss,
        imeAutoShow = true,
    ) { dismiss ->
        fun submitAndClose() {
            val values = parsed.values ?: return
            if (parsed.invalid || future) return
            onSave(
                entry.copy(
                    atMillis = atMillis,
                    fieldValues = values,
                    note = note.take(TrendMaxNoteLength),
                    recordedAt = if (atMillis == entry.atMillis) entry.recordedAt else System.currentTimeMillis(),
                ),
            )
            dismiss()
        }

        LaunchedEffect(entry.id) {
            runCatching { focusRequesters.firstOrNull()?.requestFocus() }
        }

        Text(
            text = stringResource(R.string.trend_entry_edit_title, metric.name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressTextButton(onClick = { showTimePicker = true }) {
                Text(
                    text = stringResource(R.string.trend_record_time_value, trendDateTimeLabel(atMillis)),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (backfilled) {
                Text(
                    text = stringResource(R.string.trend_backfilled),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
        if (future) {
            Text(
                text = stringResource(R.string.trend_record_future_time),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        TrendReadingsForm(
            metric = metric,
            texts = texts,
            onTextChange = { index, value ->
                texts = texts.toMutableList().also { it[index] = value }
            },
            focusRequesters = focusRequesters,
            onDone = ::submitAndClose,
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        )
        LunoDialogField(
            value = note,
            onValueChange = { note = it.take(TrendMaxNoteLength) },
            label = stringResource(R.string.trend_record_note),
            placeholder = stringResource(R.string.trend_record_note_hint),
            singleLine = false,
            minLines = 2,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressTextButton(onClick = { showDeleteConfirm = true }) {
                Text(
                    text = stringResource(R.string.trend_entry_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            SheetActionButtons(
                onDismiss = dismiss,
                onConfirm = ::submitAndClose,
                confirmLabel = stringResource(R.string.trend_record_save),
                confirmEnabled = parsed.values != null && !parsed.invalid && !future,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showTimePicker) {
        TrendDateTimePickerDialog(
            initialMillis = atMillis,
            onDismiss = { showTimePicker = false },
            onConfirm = {
                atMillis = it
                showTimePicker = false
            },
        )
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.trend_entry_delete_confirm_title),
            text = stringResource(R.string.trend_entry_delete_confirm_text, trendDateTimeLabel(atMillis)),
            confirmLabel = stringResource(R.string.trend_entry_delete),
            destructive = true,
            onDismissRequest = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
                onDismiss()
            },
        )
    }
}
