package hunoia.luno.records.record

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import hunoia.luno.records.ui.RecordOptionEntry
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.input.WheelColumn
import hunoia.luno.ui.component.input.wheelNumber
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MotionContentIn
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 记录项快速记录 / 编辑弹窗：支持多测量字段、派生公式预览、备注与记录时间。
 *
 * 同一套弹窗覆盖计数与随记两种记录方式，采用待办弹窗同款结构：
 * 输入框在上，下方一行入口按钮（时间 / 备注）；点时间内联展开日期 / 时 / 分滚轮，点备注内联展开输入框，
 * 同一时间只展开一个，不嵌套二级弹层。时间不做未来限制，可选并保存未来时间。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryRecordDialog(
    entry: Entry,
    initialEvent: EntryEvent? = null,
    onDismiss: () -> Unit,
    onSave: (EntryEvent) -> Unit,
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
    var atMillis by rememberSaveable(entry.id, initialEvent?.id) { mutableLongStateOf(initialEvent?.ts ?: now) }
    var recordedAt by rememberSaveable(entry.id, initialEvent?.id) { mutableLongStateOf(initialEvent?.recordedAt ?: now) }
    var timeExpanded by rememberSaveable(entry.id, initialEvent?.id) { mutableStateOf(false) }
    var timeDraft by rememberSaveable(entry.id, initialEvent?.id) { mutableStateOf<Long?>(null) }
    var noteExpanded by rememberSaveable(entry.id, initialEvent?.id) { mutableStateOf(false) }
    val focusRequesters = remember(measured.size) { List(measured.size) { FocusRequester() } }
    val noteFocusRequester = remember { FocusRequester() }
    val parsed = parseEntryFieldValues(entry, measured, texts)
    val canSave = if (isNote) bodyText.trim().isNotEmpty() else parsed.values != null
    val saveEnabled = canSave && !parsed.invalid
    val timeShown = if (timeExpanded) timeDraft ?: atMillis else atMillis
    val backfilled = timeShown < now - EntryBackfillThresholdMillis
    // 卡片高度上限取稳定值（屏幕高），键盘动画期间不逐帧重排（同 TodoEditDialog）。
    val maxCardHeight = (LocalConfiguration.current.screenHeightDp.dp - PageGutter * 2)
        .coerceAtLeast(RecordDialogMinHeight)
    val mainScroll = rememberScrollState()

    LaunchedEffect(noteExpanded) {
        if (noteExpanded) runCatching { noteFocusRequester.requestFocus() }
    }

    fun toggleTime() {
        if (timeExpanded) {
            timeDraft?.let {
                atMillis = it
                recordedAt = System.currentTimeMillis()
            }
            timeDraft = null
            timeExpanded = false
        } else {
            noteExpanded = false
            timeDraft = null
            timeExpanded = true
        }
    }

    fun toggleNote() {
        if (noteExpanded) {
            noteExpanded = false
        } else {
            if (timeExpanded) {
                timeDraft?.let {
                    atMillis = it
                    recordedAt = System.currentTimeMillis()
                }
                timeDraft = null
                timeExpanded = false
            }
            noteExpanded = true
        }
    }

    AnchoredDialog(
        onDismiss = onDismiss,
        // 计数 / 随记都要一打开就拉起键盘：随记是纯文本输入，更需要直接进入输入态。
        // 不能条件式关闭（如 !isNote），否则随记形态不弹键盘（InputDialogAutoKeyboardGateTest 拦截）。
        imeAutoShow = true,
        cardModifier = Modifier
            .heightIn(max = maxCardHeight)
            .animateContentSize(animationSpec = tween(MotionContentIn))
            .verticalScroll(mainScroll),
    ) { dismiss ->
        fun submitAndClose() {
            if (!saveEnabled) return
            val ts = if (timeExpanded) timeDraft ?: atMillis else atMillis
            val day = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
            val eventRecordedAt = when {
                initialEvent != null && initialEvent.ts == ts -> initialEvent.recordedAt
                ts != atMillis -> System.currentTimeMillis()
                else -> recordedAt
            }
            val event = if (isNote) {
                EntryEvent.of(
                    entryId = entry.id,
                    ts = ts,
                    text = bodyText.trim().take(EntryMaxTextLength),
                    tags = selectedTags.toList(),
                    recordedAt = eventRecordedAt,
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
                    recordedAt = eventRecordedAt,
                    day = day,
                )
            }
            val next = if (initialEvent != null) event.copy(id = initialEvent.id) else event
            onSave(next)
            dismiss()
        }

        if (isNote) {
            // 冷启动首帧 requestFocus 会被 Compose 丢掉、拿不到编辑会话（键盘不弹）：
            // 等窗口拿到焦点后再请求，键盘由 AnchoredDialog 内置的 ShowImeOnOpen 显式拉起。
            FocusWhenWindowReady(noteFocusRequester)
            LunoDialogField(
                value = bodyText,
                onValueChange = { bodyText = it.take(EntryMaxTextLength) },
                label = stringResource(R.string.entry_note_add),
                placeholder = stringResource(R.string.entry_note_empty),
                singleLine = false,
                minLines = 3,
                focusRequester = noteFocusRequester,
            )
        } else {
            focusRequesters.firstOrNull()?.let { FocusWhenWindowReady(it) }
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
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val backfilledLabel = stringResource(R.string.trend_backfilled)
            val timeLabel = if (backfilled) {
                recordDateTimeLabel(timeShown) + " · " + backfilledLabel
            } else {
                recordDateTimeLabel(timeShown)
            }
            RecordOptionEntry(
                imageVector = LunoIcons.Alarm.vector,
                label = timeLabel,
                expanded = timeExpanded,
                active = timeExpanded,
                labelColor = if (backfilled) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                onClick = ::toggleTime,
                onClickLabel = stringResource(R.string.trend_record_time_title),
                onClear = null,
                clearLabel = null,
            )
            if (!isNote) {
                Spacer(Modifier.width(CardInnerSpacing))
                val noteLabel = noteText.trim().ifEmpty { null }
                    ?: stringResource(R.string.trend_record_note)
                RecordOptionEntry(
                    imageVector = LunoIcons.Description.vector,
                    label = noteLabel,
                    expanded = noteExpanded,
                    active = noteExpanded || noteText.isNotBlank(),
                    labelColor = if (noteText.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    onClick = ::toggleNote,
                    onClickLabel = stringResource(R.string.trend_record_note),
                    onClear = if (noteText.isNotEmpty()) {
                        { noteText = "" }
                    } else {
                        null
                    },
                    clearLabel = if (noteText.isNotEmpty()) {
                        stringResource(R.string.trend_record_note_clear)
                    } else {
                        null
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (timeExpanded) {
            EntryRecordTimeWheels(
                initialMillis = atMillis,
                onSelectionChange = { timeDraft = it },
            )
        }
        if (!isNote && noteExpanded) {
            LunoDialogField(
                value = noteText,
                onValueChange = { noteText = it.take(EntryMaxNoteLength) },
                label = stringResource(R.string.trend_record_note),
                placeholder = stringResource(R.string.trend_record_note_hint),
                singleLine = false,
                minLines = 2,
                focusRequester = noteFocusRequester,
            )
        }

        if (isNote && entry.tags.isNotEmpty()) {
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

        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = ::submitAndClose,
            confirmLabel = stringResource(R.string.trend_record_save),
            confirmEnabled = saveEnabled,
        )
    }
}

/** 记录时间滚轮：日期 / 时 / 分三列，可选任意日期与未来时刻（不做未来限制）。 */
@Composable
private fun EntryRecordTimeWheels(
    initialMillis: Long,
    onSelectionChange: (Long) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val resources = LocalResources.current
    val initial = remember(initialMillis) { Instant.ofEpochMilli(initialMillis).atZone(zone) }
    val seedDay = remember(initial) { initial.toLocalDate().toEpochDay() }
    var day by rememberSaveable(initialMillis) { mutableLongStateOf(seedDay) }
    var hour by rememberSaveable(initialMillis) { mutableIntStateOf(initial.hour) }
    var minute by rememberSaveable(initialMillis) { mutableIntStateOf(initial.minute) }
    val days = remember { (RecordTimeMinDay..RecordTimeMaxDay).toList() }
    val today = remember { LocalDate.now(zone).toEpochDay() }
    val todayLabel = resources.getString(R.string.todo_reminder_day_today)
    val tomorrowLabel = resources.getString(R.string.todo_reminder_day_tomorrow)
    val dayLabel: (Long) -> String = remember(resources, today, todayLabel, tomorrowLabel) {
        { epochDay ->
            when (epochDay - today) {
                0L -> todayLabel

                1L -> tomorrowLabel

                else -> {
                    val date = LocalDate.ofEpochDay(epochDay)
                    resources.getString(
                        R.string.trend_record_day_date,
                        date.year,
                        date.monthValue,
                        date.dayOfMonth,
                    )
                }
            }
        }
    }
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }
    val selectedMillis = remember(day, hour, minute, zone) {
        LocalDate.ofEpochDay(day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    }
    LaunchedEffect(selectedMillis) { onSelectionChange(selectedMillis) }

    key(initialMillis) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WheelColumn(
                values = days,
                initialIndex = (day - RecordTimeMinDay)
                    .coerceIn(0L, days.lastIndex.toLong())
                    .toInt(),
                onSelected = { day = days[it] },
                label = dayLabel,
                modifier = Modifier.weight(1.6f),
            )
            WheelColumn(
                values = hours,
                initialIndex = hour.coerceIn(0, hours.lastIndex),
                onSelected = { hour = it },
                label = ::wheelNumber,
                modifier = Modifier.weight(1f),
            )
            WheelColumn(
                values = minutes,
                initialIndex = minute.coerceIn(0, minutes.lastIndex),
                onSelected = { minute = it },
                label = ::wheelNumber,
                modifier = Modifier.weight(1f),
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

/** 卡片最小高度：给输入框、入口行和底部按钮留出可点空间。 */
private val RecordDialogMinHeight = 240.dp

/** 滚轮日期范围（宽范围，仅用于生成列表，不代表未来限制）。 */
private val RecordTimeMinDay = LocalDate.of(1970, 1, 1).toEpochDay()
private val RecordTimeMaxDay = LocalDate.of(2100, 12, 31).toEpochDay()
