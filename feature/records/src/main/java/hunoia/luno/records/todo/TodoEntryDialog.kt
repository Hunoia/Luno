package hunoia.luno.records.todo

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.TodoGroupMaxOffsetDays
import hunoia.luno.config.model.records.TodoGroupTemplateItem
import hunoia.luno.config.model.records.TodoPriority
import hunoia.luno.config.model.records.TodoRelativeReminder
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.records.R
import hunoia.luno.records.ui.RecordOptionEntry
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.input.WheelColumn
import hunoia.luno.ui.component.input.wheelNumber
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.AnchoredDialogContent
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.MotionContentIn
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import java.time.LocalDate
import java.time.ZoneId

/** 弹窗当前内联展开的入口：同一时间只展开一个。 */
internal enum class TodoEntrySection { Due, Reminder, Repeat }

/** 弹窗的日期语义：单条待办用绝对日期，待办组条目用相对天数。 */
internal enum class TodoEntryMode { Absolute, Relative }

/**
 * 待办编辑弹窗 / 待办组条目弹窗共用的集中状态（一个状态类型，见 architecture §8.4）。
 * absolute 与 relative 字段按 [TodoEntryMode] 取用，互不干扰。
 */
@Stable
internal class TodoEntryDialogState {
    var textValue by mutableStateOf(TextFieldValue(""))
    var priority by mutableStateOf(TodoPriority.Low)
    var dueDay by mutableStateOf<Long?>(null)
    var reminder by mutableStateOf<TodoReminder?>(null)
    var dueOffsetDays by mutableStateOf<Int?>(null)
    var relativeReminder by mutableStateOf<TodoRelativeReminder?>(null)
    var repeatRaw by mutableStateOf("")
    var expanded by mutableStateOf<TodoEntrySection?>(null)
    var dueDraftDay by mutableStateOf<Long?>(null)
    var dueDraftOffset by mutableStateOf<Int?>(null)
    var reminderDraft by mutableStateOf<TodoReminder?>(null)
    var relativeReminderDraft by mutableStateOf<TodoRelativeReminder?>(null)
    var filled by mutableStateOf(false)
}

private fun encodeReminderValue(reminder: TodoReminder?): String = reminder?.let { "${it.day}:${it.minuteOfDay}" } ?: ""

private fun decodeReminderValue(raw: String): TodoReminder? {
    if (raw.isEmpty()) return null
    val separator = raw.indexOf(':')
    if (separator <= 0) return null
    val day = raw.substring(0, separator).toLongOrNull() ?: return null
    val minute = raw.substring(separator + 1).toIntOrNull() ?: return null
    return TodoReminder(day, minute)
}

private fun encodeRelativeReminder(reminder: TodoRelativeReminder?): String = reminder?.let { "${it.offsetDays}:${it.minuteOfDay}" } ?: ""

private fun decodeRelativeReminder(raw: String): TodoRelativeReminder? {
    if (raw.isEmpty()) return null
    val separator = raw.indexOf(':')
    if (separator <= 0) return null
    val day = raw.substring(0, separator).toIntOrNull() ?: return null
    val minute = raw.substring(separator + 1).toIntOrNull() ?: return null
    return TodoRelativeReminder(day, minute)
}

internal val TodoEntryDialogStateSaver = listSaver<TodoEntryDialogState, Any>(
    save = { state ->
        listOf(
            state.textValue.text,
            state.textValue.selection.start,
            state.textValue.selection.end,
            state.priority.name,
            state.dueDay ?: Long.MIN_VALUE,
            encodeReminderValue(state.reminder),
            state.dueOffsetDays ?: -1,
            encodeRelativeReminder(state.relativeReminder),
            state.repeatRaw,
            state.expanded?.name ?: "",
            state.dueDraftDay ?: Long.MIN_VALUE,
            state.dueDraftOffset ?: -1,
            encodeReminderValue(state.reminderDraft),
            encodeRelativeReminder(state.relativeReminderDraft),
            state.filled,
        )
    },
    restore = { values ->
        TodoEntryDialogState().apply {
            val text = values[0] as String
            textValue = TextFieldValue(
                text,
                selection = TextRange(values[1] as Int, values[2] as Int),
            )
            priority = runCatching { TodoPriority.valueOf(values[3] as String) }.getOrDefault(TodoPriority.Low)
            dueDay = (values[4] as Long).takeIf { it != Long.MIN_VALUE }
            reminder = decodeReminderValue(values[5] as String)
            dueOffsetDays = (values[6] as Int).takeIf { it >= 0 }
            relativeReminder = decodeRelativeReminder(values[7] as String)
            repeatRaw = values[8] as String
            expanded = (values[9] as String).takeIf { it.isNotEmpty() }?.let {
                runCatching { TodoEntrySection.valueOf(it) }.getOrNull()
            }
            dueDraftDay = (values[10] as Long).takeIf { it != Long.MIN_VALUE }
            dueDraftOffset = (values[11] as Int).takeIf { it >= 0 }
            reminderDraft = decodeReminderValue(values[12] as String)
            relativeReminderDraft = decodeRelativeReminder(values[13] as String)
            filled = values[14] as Boolean
        }
    },
)

/**
 * 待办编辑弹窗与待办组条目弹窗共用的骨架：
 * 文字输入 + 同一行入口（截止 / 提醒 / 重复 / 优先级）+ 内联展开区 + 底部取消 / 保存。
 *
 * 重复与截止 / 提醒同排在入口行内（FlowRow 自动换行），不再单独占一行；
 * 相对日期模式（待办组条目）把绝对滚轮替换成「第 N 天」滚轮，并且不显示重复入口。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodoEntryDialogShell(
    state: TodoEntryDialogState,
    mode: TodoEntryMode,
    allowRepeat: Boolean,
    showReminder: Boolean,
    inlineHost: Boolean,
    confirmEnabled: Boolean,
    onConfirm: (dismiss: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val repeat = decodeTodoRepeat(state.repeatRaw)
    val todayDayOfMonth = remember { LocalDate.now(ZoneId.systemDefault()).dayOfMonth }
    val focusRequester = remember { FocusRequester() }
    val maxCardHeight = (LocalConfiguration.current.screenHeightDp.dp - PageGutter * 2)
        .coerceAtLeast(TodoEntryDialogMinHeight)
    val mainScroll = rememberScrollState()

    fun commitExpanded() {
        when (state.expanded) {
            TodoEntrySection.Due -> if (mode == TodoEntryMode.Absolute) {
                state.dueDraftDay?.let { state.dueDay = it }
            } else {
                state.dueDraftOffset?.let { state.dueOffsetDays = it }
            }

            TodoEntrySection.Reminder -> if (mode == TodoEntryMode.Absolute) {
                state.reminderDraft?.let { state.reminder = it }
            } else {
                state.relativeReminderDraft?.let { state.relativeReminder = it }
            }

            TodoEntrySection.Repeat, null -> Unit
        }
        state.expanded = null
    }

    fun toggleSection(section: TodoEntrySection) {
        if (state.expanded == section) {
            commitExpanded()
        } else {
            commitExpanded()
            state.dueDraftDay = null
            state.dueDraftOffset = null
            state.reminderDraft = null
            state.relativeReminderDraft = null
            state.expanded = section
        }
    }

    val dueSet = if (mode == TodoEntryMode.Absolute) state.dueDay != null else state.dueOffsetDays != null
    val dueText = when {
        mode == TodoEntryMode.Absolute -> {
            val shown = if (state.expanded == TodoEntrySection.Due) state.dueDraftDay ?: state.dueDay else state.dueDay
            shown?.let { dueLabel(it) }
        }

        else -> {
            val shown = if (state.expanded == TodoEntrySection.Due) state.dueDraftOffset ?: state.dueOffsetDays else state.dueOffsetDays
            shown?.let { relativeDayLabel(it) }
        }
    }
    val dueExpanded = state.expanded == TodoEntrySection.Due
    val dueToggleLabel = stringResource(
        when {
            dueExpanded -> R.string.todo_due_confirm_collapse
            !dueSet -> R.string.todo_due_add
            else -> R.string.todo_due_edit
        },
    )
    val reminderSet = if (mode == TodoEntryMode.Absolute) state.reminder != null else state.relativeReminder != null
    val reminderShown = when {
        mode == TodoEntryMode.Absolute -> {
            if (state.expanded == TodoEntrySection.Reminder) state.reminderDraft ?: state.reminder else state.reminder
        }

        else -> {
            if (state.expanded == TodoEntrySection.Reminder) {
                state.relativeReminderDraft ?: state.relativeReminder
            } else {
                state.relativeReminder
            }
        }
    }
    val reminderExpanded = state.expanded == TodoEntrySection.Reminder
    val reminderToggleLabel = stringResource(
        when {
            reminderExpanded -> R.string.todo_reminder_confirm_collapse
            !reminderSet -> R.string.todo_reminder_add
            else -> R.string.todo_reminder_edit
        },
    )
    val repeatExpanded = state.expanded == TodoEntrySection.Repeat

    val content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = { dismiss ->
        fun submit() {
            if (!confirmEnabled) return
            commitExpanded()
            onConfirm(dismiss)
        }

        FocusWhenWindowReady(focusRequester)
        LunoDialogField(
            value = state.textValue,
            onValueChange = { state.textValue = it },
            placeholder = stringResource(R.string.todo_text_hint),
            focusRequester = focusRequester,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap),
        ) {
            RecordOptionEntry(
                imageVector = LunoIcons.DateRange.vector,
                label = dueText,
                expanded = dueExpanded,
                active = dueSet || dueExpanded,
                labelColor = scheme.onSurface,
                onClick = { toggleSection(TodoEntrySection.Due) },
                onClickLabel = dueToggleLabel,
                onClear = if (dueSet) {
                    {
                        if (mode == TodoEntryMode.Absolute) {
                            state.dueDay = null
                            state.dueDraftDay = null
                        } else {
                            state.dueOffsetDays = null
                            state.dueDraftOffset = null
                        }
                        if (state.expanded == TodoEntrySection.Due) state.expanded = null
                    }
                } else {
                    null
                },
                clearLabel = if (dueSet) stringResource(R.string.todo_due_date_clear) else null,
            )
            if (showReminder) {
                val reminderLabelColor = if (
                    mode == TodoEntryMode.Absolute &&
                    (reminderShown as? TodoReminder)?.isPast(System.currentTimeMillis(), ZoneId.systemDefault()) == true
                ) {
                    scheme.error
                } else {
                    scheme.onSurface
                }
                RecordOptionEntry(
                    imageVector = LunoIcons.Alarm.vector,
                    label = when (mode) {
                        TodoEntryMode.Absolute -> (reminderShown as? TodoReminder)?.let { reminderEntryLabel(it) }
                        TodoEntryMode.Relative -> (reminderShown as? TodoRelativeReminder)?.let { relativeReminderEntryLabel(it) }
                    },
                    expanded = reminderExpanded,
                    active = reminderSet || reminderExpanded,
                    labelColor = reminderLabelColor,
                    onClick = { toggleSection(TodoEntrySection.Reminder) },
                    onClickLabel = reminderToggleLabel,
                    onClear = if (reminderSet) {
                        {
                            if (mode == TodoEntryMode.Absolute) {
                                state.reminder = null
                                state.reminderDraft = null
                            } else {
                                state.relativeReminder = null
                                state.relativeReminderDraft = null
                            }
                            if (state.expanded == TodoEntrySection.Reminder) state.expanded = null
                        }
                    } else {
                        null
                    },
                    clearLabel = if (reminderSet) stringResource(R.string.todo_reminder_clear) else null,
                )
            }
            if (allowRepeat) {
                RecordOptionEntry(
                    imageVector = LunoIcons.Repeat.vector,
                    label = repeat?.let { todoRepeatLabel(it) },
                    expanded = repeatExpanded,
                    active = repeat != null || repeatExpanded,
                    labelColor = scheme.onSurface,
                    onClick = { toggleSection(TodoEntrySection.Repeat) },
                    onClickLabel = stringResource(
                        when {
                            repeatExpanded -> R.string.todo_repeat_collapse
                            repeat == null -> R.string.todo_repeat_add
                            else -> R.string.todo_repeat_edit
                        },
                    ),
                    onClear = if (repeat != null) {
                        {
                            state.repeatRaw = ""
                            if (state.expanded == TodoEntrySection.Repeat) state.expanded = null
                        }
                    } else {
                        null
                    },
                    clearLabel = if (repeat != null) stringResource(R.string.todo_repeat_clear) else null,
                )
            }
            Box(
                modifier = Modifier
                    .widthIn(min = MinInteractiveSize)
                    .heightIn(min = MinInteractiveSize)
                    .pressClickable(
                        onClickLabel = stringResource(R.string.todo_priority_toggle),
                        onClick = {
                            state.priority = if (state.priority == TodoPriority.High) TodoPriority.Low else TodoPriority.High
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = priorityLabel(state.priority),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.priority == TodoPriority.High) scheme.primary else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        when (state.expanded) {
            TodoEntrySection.Due -> if (mode == TodoEntryMode.Absolute) {
                TodoDueWheels(initial = state.dueDay, onSelectionChange = { state.dueDraftDay = it })
            } else {
                TodoRelativeDueWheel(initial = state.dueOffsetDays, onSelectionChange = { state.dueDraftOffset = it })
            }

            TodoEntrySection.Reminder -> if (mode == TodoEntryMode.Absolute) {
                TodoReminderWheels(initial = state.reminder, onSelectionChange = { state.reminderDraft = it })
            } else {
                TodoRelativeReminderWheels(
                    initial = state.relativeReminder,
                    onSelectionChange = { state.relativeReminderDraft = it },
                )
            }

            TodoEntrySection.Repeat -> if (allowRepeat) {
                TodoRepeatEditor(
                    repeat = repeat,
                    defaultDayOfMonth = todayDayOfMonth,
                    onSelect = { state.repeatRaw = encodeTodoRepeat(it) },
                )
            }

            null -> Unit
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = { submit() },
            confirmLabel = stringResource(R.string.todo_save),
            confirmEnabled = confirmEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    val cardModifier = Modifier
        .heightIn(max = maxCardHeight)
        .animateContentSize(animationSpec = tween(MotionContentIn))
        .verticalScroll(mainScroll)
    if (inlineHost) {
        AnchoredDialogContent(
            onDismiss = onDismiss,
            cardModifier = cardModifier,
            startOnIme = true,
            content = content,
        )
    } else {
        AnchoredDialog(
            onDismiss = onDismiss,
            imeAutoShow = true,
            cardModifier = cardModifier,
            content = content,
        )
    }
}

/** 待办组条目弹窗：复用待办编辑弹窗骨架，日期改用相对天数（第 N 天），不含单条重复。 */
@Composable
internal fun TodoGroupItemDialog(
    item: TodoGroupTemplateItem,
    onDismiss: () -> Unit,
    onSave: (TodoGroupTemplateItem) -> Unit,
) {
    val initial = remember(item.id) {
        TodoEntryDialogState().apply {
            textValue = TextFieldValue(item.text, selection = TextRange(item.text.length))
            priority = item.priority
            dueOffsetDays = item.dueOffsetDays
            relativeReminder = item.reminder
            filled = true
        }
    }
    val state = rememberSaveable(item.id, saver = TodoEntryDialogStateSaver) { initial }
    val trimmed = state.textValue.text.trim()
    TodoEntryDialogShell(
        state = state,
        mode = TodoEntryMode.Relative,
        allowRepeat = false,
        showReminder = true,
        inlineHost = false,
        confirmEnabled = trimmed.isNotEmpty(),
        onDismiss = onDismiss,
        onConfirm = { dismiss ->
            val text = state.textValue.text.trim()
            if (text.isNotEmpty()) {
                onSave(
                    item.copy(
                        text = text,
                        priority = state.priority,
                        dueOffsetDays = state.dueOffsetDays,
                        reminder = state.relativeReminder,
                    ),
                )
                dismiss()
            }
        },
    )
}

@Composable
private fun relativeDayLabel(offsetDays: Int): String = stringResource(R.string.todo_group_day_offset, offsetDays.coerceIn(0, TodoGroupMaxOffsetDays))

@Composable
private fun relativeReminderEntryLabel(reminder: TodoRelativeReminder): String {
    val safe = reminder.normalized()
    return stringResource(
        R.string.todo_group_reminder_summary,
        safe.offsetDays,
        safe.minuteOfDay / 60,
        safe.minuteOfDay % 60,
    )
}

/** 相对截止滚轮：单列「第 N 天」（以加入当天为第 0 天）。 */
@Composable
private fun TodoRelativeDueWheel(
    initial: Int?,
    onSelectionChange: (Int) -> Unit,
) {
    val resources = LocalResources.current
    val days = remember { (0..TodoGroupMaxOffsetDays).toList() }
    val seed = (initial ?: 0).coerceIn(0, TodoGroupMaxOffsetDays)
    val dayLabel = remember(resources) {
        { value: Int -> resources.getString(R.string.todo_group_day_offset, value) }
    }
    LaunchedEffect(seed) { onSelectionChange(seed) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ListSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WheelColumn(
            values = days,
            initialIndex = seed,
            onSelected = { onSelectionChange(days[it]) },
            label = dayLabel,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 相对提醒滚轮：第 N 天 / 时 / 分三列，默认 09:00。 */
@Composable
private fun TodoRelativeReminderWheels(
    initial: TodoRelativeReminder?,
    onSelectionChange: (TodoRelativeReminder) -> Unit,
) {
    val resources = LocalResources.current
    val seed = remember(initial) { (initial ?: TodoRelativeReminder()).normalized() }
    var offsetDays by rememberSaveable(initial) { mutableIntStateOf(seed.offsetDays) }
    var minuteOfDay by rememberSaveable(initial) { mutableIntStateOf(seed.minuteOfDay) }
    val days = remember { (0..TodoGroupMaxOffsetDays).toList() }
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }
    val selected = TodoRelativeReminder(offsetDays, minuteOfDay).normalized()
    val selectedHour = selected.minuteOfDay / 60
    val selectedMinute = selected.minuteOfDay % 60
    LaunchedEffect(selected) { onSelectionChange(selected) }
    val dayLabel = remember(resources) {
        { value: Int -> resources.getString(R.string.todo_group_day_offset, value) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ListSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WheelColumn(
            values = days,
            initialIndex = offsetDays,
            onSelected = { offsetDays = days[it] },
            label = dayLabel,
            modifier = Modifier.weight(1.4f),
        )
        WheelColumn(
            values = hours,
            initialIndex = selectedHour,
            onSelected = { hour -> minuteOfDay = hours[hour] * 60 + selectedMinute },
            label = ::wheelNumber,
            modifier = Modifier.weight(1f),
        )
        WheelColumn(
            values = minutes,
            initialIndex = selectedMinute,
            onSelected = { minute -> minuteOfDay = selectedHour * 60 + minutes[minute] },
            label = ::wheelNumber,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 卡片最小高度：给输入框、入口行和底部按钮留出可点空间。 */
private val TodoEntryDialogMinHeight = 240.dp
