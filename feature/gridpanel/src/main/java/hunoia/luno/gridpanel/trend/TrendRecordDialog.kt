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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.TrendBackfillThresholdMillis
import hunoia.luno.config.model.TrendMaxNoteLength
import hunoia.luno.config.model.TrendMetric
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.theme.ListSpacing

/**
 * 快速记录：字段输入 + 可选备注 + 记录时间。
 *
 * 时间默认现在；点时间行可补录任意过去时间。明显早于保存时刻的记录标「补录」，
 * 图表用空心点区分。未来时间禁止保存。
 */
@Composable
fun TrendRecordDialog(
    metric: TrendMetric,
    onDismiss: () -> Unit,
    onSave: (values: Map<String, Double>, atMillis: Long, note: String, recordedAt: Long) -> Unit,
) {
    val measured = metric.measuredFields
    val now = remember { System.currentTimeMillis() }
    var texts by remember(metric.id) { mutableStateOf(List(measured.size) { "" }) }
    var note by remember(metric.id) { mutableStateOf("") }
    var atMillis by remember(metric.id) { mutableLongStateOf(now) }
    var recordedAt by remember(metric.id) { mutableLongStateOf(now) }
    var showTimePicker by remember { mutableStateOf(false) }
    val focusRequesters = remember(measured.size) { List(measured.size) { FocusRequester() } }
    val parsed = parseTrendFieldValues(metric, texts)
    val future = atMillis > System.currentTimeMillis() + 5 * 60 * 1000L
    val backfilled = atMillis < now - TrendBackfillThresholdMillis

    AnchoredDialog(
        onDismiss = onDismiss,
        imeAutoShow = true,
    ) { dismiss ->
        fun submitAndClose() {
            val values = parsed.values ?: return
            if (parsed.invalid || future) return
            onSave(values, atMillis, note, recordedAt)
            dismiss()
        }

        LaunchedEffect(Unit) {
            runCatching { focusRequesters.firstOrNull()?.requestFocus() }
        }

        Text(
            text = stringResource(R.string.trend_record_title, metric.name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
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
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = ::submitAndClose,
            confirmLabel = stringResource(R.string.trend_record_save),
            confirmEnabled = parsed.values != null && !parsed.invalid && !future,
        )
    }

    if (showTimePicker) {
        TrendDateTimePickerDialog(
            initialMillis = atMillis,
            onDismiss = { showTimePicker = false },
            onConfirm = {
                atMillis = it
                recordedAt = System.currentTimeMillis()
                showTimePicker = false
            },
        )
    }
}
