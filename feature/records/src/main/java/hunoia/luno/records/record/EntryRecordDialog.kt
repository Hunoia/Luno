package hunoia.luno.records.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryBackfillThresholdMillis
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryFormulaResult
import hunoia.luno.config.model.records.EntryMaxNoteLength
import hunoia.luno.config.model.records.EntryMaxTextLength
import hunoia.luno.config.model.records.EntryMaxValue
import hunoia.luno.config.model.records.evaluateEntryFormula
import hunoia.luno.config.model.records.fieldValue
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.records.R
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.records.trend.roundTrendValue
import hunoia.luno.records.trend.trendDateText
import hunoia.luno.records.trend.trendTimeText
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoDateTimePickerDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.toColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 记录项快速记录 / 编辑弹窗：支持多测量字段、派生公式预览、备注、补录时间与删除。
 *
 * 同一套弹窗覆盖 NUMBER 与 NOTE 两种记录方式，避免详情页 / 列表页 / 卡片各写一份录入。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryRecordDialog(
    entry: Entry,
    initialEvent: EntryEvent? = null,
    onDismiss: () -> Unit,
    onSave: (EntryEvent) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val isNote = entry.form == hunoia.luno.config.model.records.EntryForm.NOTE
    val measured = remember(entry) {
        entry.effectiveFields.filter { it.isMeasured }.ifEmpty { listOf(EntryField(id = "f1")) }
    }
    val now = remember { System.currentTimeMillis() }
    var texts by remember(entry.id, initialEvent?.id) {
        mutableStateOf(
            measured.map { field ->
                initialEvent?.fieldValue(field.id)?.let { formatTrendValue(it, entry.decimals) }.orEmpty()
            },
        )
    }
    var noteText by remember(entry.id, initialEvent?.id) {
        mutableStateOf(initialEvent?.note.orEmpty())
    }
    var bodyText by remember(entry.id, initialEvent?.id) {
        mutableStateOf(initialEvent?.text.orEmpty())
    }
    var selectedTags by remember(entry.id, initialEvent?.id) {
        mutableStateOf(initialEvent?.tags.orEmpty().toSet())
    }
    var atMillis by remember(entry.id, initialEvent?.id) { mutableLongStateOf(initialEvent?.ts ?: now) }
    var recordedAt by remember(entry.id, initialEvent?.id) { mutableLongStateOf(initialEvent?.recordedAt ?: now) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val focusRequesters = remember(measured.size) { List(measured.size) { FocusRequester() } }
    val parsed = parseEntryFieldValues(entry, measured, texts)
    val future = atMillis > System.currentTimeMillis() + 5 * 60 * 1000L
    val backfilled = atMillis < now - EntryBackfillThresholdMillis
    val canSave = if (isNote) bodyText.trim().isNotEmpty() else parsed.values != null
    val saveEnabled = canSave && !parsed.invalid && !future

    AnchoredDialog(
        onDismiss = onDismiss,
        imeAutoShow = !isNote,
    ) { dismiss ->
        fun submitAndClose() {
            if (!saveEnabled) return
            val ts = atMillis
            val day = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
            val event = if (isNote) {
                EntryEvent.of(
                    entryId = entry.id,
                    ts = ts,
                    text = bodyText.trim().take(EntryMaxTextLength),
                    tags = selectedTags.toList(),
                    recordedAt = if (initialEvent != null && initialEvent.ts == ts) initialEvent.recordedAt else recordedAt,
                    day = day,
                )
            } else {
                val values = parsed.values ?: return
                EntryEvent.of(
                    entryId = entry.id,
                    ts = ts,
                    value = if (measured.size == 1) values.values.firstOrNull() else values["f1"],
                    values = values,
                    note = noteText.trim().take(EntryMaxNoteLength).ifBlank { null },
                    recordedAt = if (initialEvent != null && initialEvent.ts == ts) initialEvent.recordedAt else recordedAt,
                    day = day,
                )
            }
            val next = if (initialEvent != null) event.copy(id = initialEvent.id) else event
            onSave(next)
            dismiss()
        }

        if (initialEvent != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (isNote) R.string.entry_edit_title else R.string.trend_entry_edit_title,
                        entry.name,
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (onDelete != null) {
                    LunoIconButton(
                        icon = LunoIcons.Delete,
                        contentDescription = stringResource(R.string.trend_entry_delete),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = { showDeleteConfirm = true },
                    )
                }
            }
        } else {
            Text(
                text = stringResource(
                    if (isNote) R.string.entry_note_add else R.string.trend_record_title,
                    entry.name,
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        EntryRecordTimeRow(
            atMillis = atMillis,
            backfilled = backfilled,
            onPickTime = { showTimePicker = true },
        )
        if (future) {
            Text(
                text = stringResource(R.string.trend_record_future_time),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (isNote) {
            LunoDialogField(
                value = bodyText,
                onValueChange = { bodyText = it.take(EntryMaxTextLength) },
                label = stringResource(R.string.entry_note_add),
                placeholder = stringResource(R.string.entry_note_empty),
                singleLine = false,
                minLines = 3,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            )
            if (entry.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    entry.tags.forEach { tag ->
                        val selected = tag in selectedTags
                        val accent = entry.colorSpec.toColor()
                        Box(
                            modifier = Modifier
                                .heightIn(min = hunoia.luno.ui.theme.SubMinInteractiveSize)
                                .clip(hunoia.luno.ui.theme.CapsuleShape)
                                .background(
                                    if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                )
                                .pressClickable(
                                    onClick = {
                                        selectedTags = if (selected) selectedTags - tag else selectedTags + tag
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = hunoia.luno.ui.theme.RowLeadingGap),
                            )
                        }
                    }
                }
            }
        } else {
            focusRequesters.firstOrNull()?.let { FocusWhenWindowReady(it) }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ListSpacing),
            ) {
                texts.forEachIndexed { index, text ->
                    val isLast = index == texts.lastIndex
                    val field = measured.getOrNull(index) ?: return@forEachIndexed
                    LunoDialogField(
                        value = text,
                        onValueChange = { newValue ->
                            texts = texts.toMutableList().also { it[index] = newValue }
                        },
                        label = measuredFieldLabel(entry, measured, index, field),
                        placeholder = stringResource(
                            if (entry.inputMode == hunoia.luno.config.model.records.EntryInputMode.Step) {
                                R.string.entry_step_delta_hint
                            } else {
                                R.string.trend_record_hint
                            },
                        ),
                        trailing = entry.unit.takeIf { it.isNotBlank() }?.let { unit -> { Text(unit) } },
                        focusRequester = focusRequesters.getOrNull(index),
                        isError = fieldInvalid(text),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitAndClose() },
                            onNext = {
                                if (!isLast) runCatching { focusRequesters.getOrNull(index + 1)?.requestFocus() }
                            },
                        ),
                    )
                }
                if (parsed.invalid) {
                    Text(
                        text = stringResource(R.string.trend_record_invalid_number),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                val measuredIds = measured.map { it.id }
                entry.effectiveFields.filter { it.isDerived }.forEach { field ->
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
                LunoDialogField(
                    value = noteText,
                    onValueChange = { noteText = it.take(EntryMaxNoteLength) },
                    label = stringResource(R.string.trend_record_note),
                    placeholder = stringResource(R.string.trend_record_note_hint),
                    singleLine = false,
                    minLines = 2,
                )
            }
        }

        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = ::submitAndClose,
            confirmLabel = stringResource(R.string.trend_record_save),
            confirmEnabled = saveEnabled,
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

    if (showDeleteConfirm && initialEvent != null && onDelete != null) {
        ConfirmDialog(
            title = stringResource(R.string.trend_entry_delete_confirm_title),
            text = stringResource(R.string.trend_entry_delete_confirm_text, recordDateTimeLabel(atMillis)),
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

@Composable
private fun EntryRecordTimeRow(
    atMillis: Long,
    backfilled: Boolean,
    onPickTime: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ListSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressTextButton(onClick = onPickTime) {
            Text(
                text = stringResource(R.string.trend_record_time_value, recordDateTimeLabel(atMillis)),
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
}

@Composable
private fun measuredFieldLabel(
    entry: Entry,
    measured: List<EntryField>,
    index: Int,
    field: EntryField,
): String {
    // 步进录入的值是「本次增量」，不是绝对累计：写清楚免得用户以为在改当天总数。
    if (entry.inputMode == hunoia.luno.config.model.records.EntryInputMode.Step) {
        return stringResource(R.string.entry_step_delta)
    }
    return field.name.trim().ifEmpty {
        if (measured.size == 1) entry.name else stringResource(R.string.trend_slot_value, index + 1)
    }
}

private fun fieldInvalid(text: String): Boolean {
    val trimmed = text.trim().replace(',', '.')
    return trimmed.isNotEmpty() && trimmed.toDoubleOrNull()?.takeIf { it.isFinite() } == null
}

internal data class EntryParsedValues(
    val values: Map<String, Double>?,
    val invalid: Boolean,
)

internal fun parseEntryFieldValues(
    entry: Entry,
    measured: List<EntryField>,
    texts: List<String>,
): EntryParsedValues {
    val values = LinkedHashMap<String, Double>()
    var invalid = false
    texts.forEachIndexed { index, text ->
        val field = measured.getOrNull(index) ?: return@forEachIndexed
        val trimmed = text.trim().replace(',', '.')
        if (trimmed.isEmpty()) return@forEachIndexed
        val parsed = trimmed.toDoubleOrNull()?.takeIf { it.isFinite() && kotlin.math.abs(it) <= EntryMaxValue }
        if (parsed == null) {
            invalid = true
            return@forEachIndexed
        }
        values[field.id] = roundTrendValue(parsed, entry.decimals)
    }
    return EntryParsedValues(values = values.takeIf { it.isNotEmpty() }, invalid = invalid)
}

private fun recordDateTimeLabel(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val dateTime = Instant.ofEpochMilli(atMillis).atZone(zone)
    val today = LocalDate.now(zone)
    return trendDateText(dateTime.toLocalDate(), today) + " " + trendTimeText(atMillis, zone)
}
