package hunoia.luno.records.trend

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.TrendBackfillThresholdMillis
import hunoia.luno.config.model.records.TrendMetric
import hunoia.luno.records.R
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.LunoDateTimePickerDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons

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

        focusRequesters.firstOrNull()?.let { FocusWhenWindowReady(it) }

        Text(
            text = stringResource(R.string.trend_record_title, metric.name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        TrendRecordTimeRow(
            atMillis = atMillis,
            backfilled = backfilled,
            onPickTime = { showTimePicker = true },
        )
        TrendFutureTimeWarning(show = future)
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
        TrendNoteField(note = note, onNoteChange = { note = it })
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = ::submitAndClose,
            confirmLabel = stringResource(R.string.trend_record_save),
            confirmEnabled = parsed.values != null && !parsed.invalid && !future,
        )
    }

    if (showTimePicker) {
        LunoDateTimePickerDialog(
            title = stringResource(R.string.trend_record_time_title),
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
