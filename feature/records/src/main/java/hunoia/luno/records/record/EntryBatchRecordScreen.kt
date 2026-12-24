package hunoia.luno.records.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryFormulaResult
import hunoia.luno.config.model.records.EntryInputMode
import hunoia.luno.config.model.records.evaluateEntryFormula
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.records.trend.trendDateText
import hunoia.luno.records.trend.trendTimeText
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.sheet.LunoDateTimePickerDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * 批量记录：一屏填多个计数项，**共用一个记录时间**，保存时一次写盘。
 *
 * 只列「直接录入」的计数项：步进是胶囊加减、打卡是一次点击、随记是文本，
 * 都不适合用键盘批量录。默认只列今天还没记的计数项，可切到全部。
 */
@Composable
fun EntryBatchRecordScreen(
    onBack: () -> Unit,
) {
    val config by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val today = rememberTodayEpochDay()
    var onlyPending by remember { mutableStateOf(true) }
    var atMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showTimePicker by remember { mutableStateOf(false) }
    var inputs by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }

    val entries = remember(config, onlyPending, today) {
        config.entries
            .filter { !it.archived && it.form == EntryForm.COUNT && it.inputMode == EntryInputMode.Direct }
            .filter { entry -> !onlyPending || config.eventsOfDay(entry.id, today).isEmpty() }
    }

    fun textsFor(entry: Entry): List<String> {
        val measured = entry.effectiveFields.filter { it.isMeasured }
        return inputs[entry.id] ?: List(measured.size) { "" }
    }

    fun save() {
        val recordedAt = System.currentTimeMillis()
        if (atMillis > recordedAt + 5 * 60 * 1000L) {
            showToast(R.string.trend_record_future_time)
            return
        }
        val day = Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate().toEpochDay()
        val events = mutableListOf<EntryEvent>()
        var invalid = false
        entries.forEach { entry ->
            val measured = entry.effectiveFields.filter { it.isMeasured }
            val texts = textsFor(entry)
            if (texts.all { it.isBlank() }) return@forEach
            val parsed = parseEntryFieldValues(entry, measured, texts)
            if (parsed.invalid || parsed.values == null) {
                invalid = true
                return@forEach
            }
            val values = parsed.values ?: return@forEach
            events += EntryEvent.of(
                entryId = entry.id,
                ts = atMillis,
                value = if (measured.size == 1) values.values.firstOrNull() else values["f1"],
                values = values,
                recordedAt = recordedAt,
                day = day,
            )
        }
        if (invalid) {
            showToast(R.string.trend_record_invalid_number)
            return
        }
        if (events.isEmpty()) {
            showToast(R.string.entry_batch_empty)
            return
        }
        scope.launch {
            val added = EntryCenter.addEvents(events)
            showToast(if (added > 0) R.string.entry_batch_saved else R.string.trend_record_full)
            onBack()
        }
    }

    LunoPage(
        title = stringResource(R.string.entry_batch_title),
        onBack = onBack,
        actions = {
            LunoIconButton(
                icon = LunoIcons.Check,
                contentDescription = stringResource(R.string.trend_save),
                onClick = ::save,
            )
        },
    ) {
        column(bottomContentPadding = ContentBottom) {
            block {
                section {
                    switchRow(
                        title = stringResource(R.string.entry_batch_only_pending),
                        checked = onlyPending,
                        onCheckedChange = { onlyPending = it },
                    )
                    row(
                        title = stringResource(R.string.entry_batch_time),
                        subtitle = batchDateTimeLabel(atMillis, zone),
                        onClick = { showTimePicker = true },
                    )
                }
            }
            if (entries.isEmpty()) {
                block {
                    EmptyState(message = stringResource(R.string.entry_batch_empty))
                }
            }
            entries.forEach { entry ->
                block {
                    section(title = entry.name) {
                        BatchEntryRows(
                            entry = entry,
                            texts = textsFor(entry),
                            onTextsChange = { inputs = inputs + (entry.id to it) },
                        )
                    }
                }
            }
        }
    }

    if (showTimePicker) {
        LunoDateTimePickerDialog(
            title = stringResource(R.string.trend_record_time_title),
            initialMillis = atMillis,
            onDismiss = { showTimePicker = false },
            onConfirm = {
                atMillis = it
                showTimePicker = false
            },
        )
    }
}

/** 单个计数项的批量输入行：测量字段各一行，派生字段在同一组里给预览。 */
@Composable
private fun LunoGroupScope.BatchEntryRows(
    entry: Entry,
    texts: List<String>,
    onTextsChange: (List<String>) -> Unit,
) {
    val measured = entry.effectiveFields.filter { it.isMeasured }
    val focusRequesters = remember(entry.id, measured.size) { List(measured.size) { FocusRequester() } }
    val parsed = parseEntryFieldValues(entry, measured, texts)
    texts.forEachIndexed { index, text ->
        val isLast = index == texts.lastIndex
        val field: EntryField = measured.getOrNull(index) ?: return@forEachIndexed
        val invalid = batchTextInvalid(text)
        inputRow(
            label = batchFieldLabel(entry, index, field),
            value = text,
            onValueChange = { value ->
                onTextsChange(texts.toMutableList().also { it[index] = value })
            },
            placeholder = stringResource(R.string.trend_record_hint),
            subtitle = if (invalid) stringResource(R.string.trend_record_invalid_number) else "",
            isError = invalid,
            focusRequester = focusRequesters.getOrNull(index),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onDone = {},
                onNext = {
                    if (!isLast) runCatching { focusRequesters.getOrNull(index + 1)?.requestFocus() }
                },
            ),
            trailing = entry.unit.takeIf { it.isNotBlank() }?.let { unit -> { Text(unit) } },
        )
    }
    val derived = entry.effectiveFields.filter { it.isDerived }
    if (derived.isNotEmpty()) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
                    verticalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    val measuredIds = measured.map { it.id }
                    derived.forEach { field ->
                        val value = parsed.values?.let { values ->
                            (evaluateEntryFormula(values, field.formula, measuredIds) as? EntryFormulaResult.Ok)?.value
                        }
                        val preview = value?.let { formatTrendValue(it, entry.decimals) + entry.unit } ?: "—"
                        Text(
                            text = stringResource(
                                R.string.trend_formula_preview,
                                field.name.trim().ifEmpty { stringResource(R.string.trend_field_default_derived) },
                                preview,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun batchTextInvalid(text: String): Boolean {
    val trimmed = text.trim().replace(',', '.')
    return trimmed.isNotEmpty() && trimmed.toDoubleOrNull()?.takeIf { it.isFinite() } == null
}

@Composable
private fun batchFieldLabel(entry: Entry, index: Int, field: EntryField): String = field.name.trim().ifEmpty {
    if (entry.effectiveFields.count { it.isMeasured } == 1) entry.name else stringResource(R.string.trend_slot_value, index + 1)
}

private fun batchDateTimeLabel(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val dateTime = Instant.ofEpochMilli(atMillis).atZone(zone)
    return trendDateText(dateTime.toLocalDate(), java.time.LocalDate.now(zone)) + " " + trendTimeText(atMillis, zone)
}
