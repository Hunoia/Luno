package hunoia.luno.records.todo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.config.model.records.TodoRepeat
import hunoia.luno.config.model.records.TodoRepeatKind
import hunoia.luno.records.R
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.input.WheelColumn
import hunoia.luno.ui.component.input.wheelNumber
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * 待办编辑弹窗（应用内列表页 / 面板部件 / 桌面部件共用）。
 *
 * [todoId] 为空 = 新增；非空 = 编辑（预填文字与提醒）。
 * 输入框下方一行入口：截止 / 提醒 / 重复 / 优先级；截止、提醒、重复点一下在卡片里内联展开
 * 对应选择器 / 规则编辑器，再点一次确认并收起；同一时间只展开一个。优先级单按钮点击切换。
 * 不换页、不嵌套二级弹层（ui-guidelines §3.2-5 / §4.4）。
 * 主取消 / 保存操作行始终位于卡片底部；已完成的待办隐藏提醒入口。
 *
 * 窗口 / 遮罩 / 进出场动画由 [AnchoredDialog] 统一提供；写回 [TodoCenter] 后先播退场再关闭，
 * [onChanged] 在写成功后挂起调用（桌面部件用来等待刷新 worker 启动后再关窗）。
 */
@Composable
fun TodoEditDialog(
    todoId: String?,
    onDismiss: () -> Unit,
    onChanged: suspend () -> Unit = {},
    // true = 宿主是透明 Activity（部件入口），弹层直接铺在 Activity 窗口里，不再套 Compose Dialog。
    inlineHost: Boolean = false,
) {
    val config by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val existing = todoId?.let { config.todoById(it) }
    val state = rememberSaveable(todoId, saver = TodoEntryDialogStateSaver) { TodoEntryDialogState() }
    LaunchedEffect(existing?.id) {
        if (!state.filled && existing != null) {
            state.textValue = TextFieldValue(existing.text, selection = TextRange(existing.text.length))
            state.priority = existing.priority
            state.dueDay = existing.dueDay
            state.reminder = existing.reminder
            state.repeatRaw = encodeTodoRepeat(existing.repeat)
            state.filled = true
        }
    }
    val scope = rememberCoroutineScope()
    val curOnChanged by rememberUpdatedState(onChanged)
    val trimmed = state.textValue.text.trim()
    TodoEntryDialogShell(
        state = state,
        mode = TodoEntryMode.Absolute,
        allowRepeat = existing?.groupRunId == null,
        showReminder = existing?.done != true,
        inlineHost = inlineHost,
        confirmEnabled = trimmed.isNotEmpty(),
        onDismiss = onDismiss,
        onConfirm = { dismiss ->
            val text = state.textValue.text.trim()
            if (text.isNotEmpty()) {
                scope.launch {
                    val repeat = if (existing?.groupRunId == null) decodeTodoRepeat(state.repeatRaw) else null
                    if (existing == null) {
                        TodoCenter.addTodo(
                            TodoItem(
                                text = text,
                                createdAt = System.currentTimeMillis(),
                                reminder = state.reminder,
                                priority = state.priority,
                                dueDay = state.dueDay,
                                repeat = repeat,
                            ),
                        )
                    } else {
                        TodoCenter.updateTodo(
                            existing.copy(
                                text = text,
                                reminder = state.reminder,
                                priority = state.priority,
                                dueDay = state.dueDay,
                                repeat = if (existing.groupRunId == null) repeat else existing.repeat,
                            ),
                        )
                    }
                    curOnChanged()
                    dismiss()
                }
            }
        },
    )
}

/** 重复规则 → 可随 rememberSaveable 保存的短串（空 = 不重复）。 */
internal fun encodeTodoRepeat(repeat: TodoRepeat?): String = when (repeat?.kind) {
    null -> ""
    TodoRepeatKind.DAILY -> "DAILY"
    TodoRepeatKind.WEEKDAYS -> "WEEKDAYS"
    TodoRepeatKind.WEEKLY -> "WEEKLY:" + repeat.weekdays.sorted().joinToString(",")
    TodoRepeatKind.MONTHLY -> "MONTHLY:" + (repeat.dayOfMonth ?: 1)
}

internal fun decodeTodoRepeat(raw: String): TodoRepeat? = when {
    raw == "DAILY" -> TodoRepeat(TodoRepeatKind.DAILY)

    raw == "WEEKDAYS" -> TodoRepeat(TodoRepeatKind.WEEKDAYS)

    raw.startsWith("WEEKLY:") -> TodoRepeat(
        kind = TodoRepeatKind.WEEKLY,
        weekdays = raw.removePrefix("WEEKLY:").split(",").mapNotNull { it.toIntOrNull() }.toSet(),
    ).normalized()

    raw.startsWith("MONTHLY:") -> TodoRepeat(
        kind = TodoRepeatKind.MONTHLY,
        dayOfMonth = raw.removePrefix("MONTHLY:").toIntOrNull() ?: 1,
    ).normalized()

    else -> null
}

/** 重复规则内联编辑：类型预设 + 每周选星期 / 每月选日；点选即生效，底部保存提交。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodoRepeatEditor(
    repeat: TodoRepeat?,
    defaultDayOfMonth: Int,
    onSelect: (TodoRepeat?) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            PressFilterChip(
                selected = repeat == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.todo_repeat_none)) },
            )
            PressFilterChip(
                selected = repeat?.kind == TodoRepeatKind.DAILY,
                onClick = { onSelect(TodoRepeat(TodoRepeatKind.DAILY)) },
                label = { Text(stringResource(R.string.todo_repeat_daily)) },
            )
            PressFilterChip(
                selected = repeat?.kind == TodoRepeatKind.WEEKDAYS,
                onClick = { onSelect(TodoRepeat(TodoRepeatKind.WEEKDAYS)) },
                label = { Text(stringResource(R.string.todo_repeat_weekdays)) },
            )
            PressFilterChip(
                selected = repeat?.kind == TodoRepeatKind.WEEKLY,
                onClick = {
                    onSelect(
                        TodoRepeat(
                            kind = TodoRepeatKind.WEEKLY,
                            weekdays = repeat?.takeIf { it.kind == TodoRepeatKind.WEEKLY }?.weekdays ?: setOf(1),
                        ),
                    )
                },
                label = { Text(stringResource(R.string.todo_repeat_weekly)) },
            )
            PressFilterChip(
                selected = repeat?.kind == TodoRepeatKind.MONTHLY,
                onClick = {
                    onSelect(
                        TodoRepeat(
                            kind = TodoRepeatKind.MONTHLY,
                            dayOfMonth = repeat?.takeIf { it.kind == TodoRepeatKind.MONTHLY }?.dayOfMonth ?: defaultDayOfMonth,
                        ),
                    )
                },
                label = { Text(stringResource(R.string.todo_repeat_monthly)) },
            )
        }
        when (repeat?.kind) {
            TodoRepeatKind.WEEKLY -> {
                val weekdays = repeat.weekdays.ifEmpty { setOf(1) }
                val labels = stringArrayResource(R.array.habit_weekdays)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    (1..7).forEach { day ->
                        PressFilterChip(
                            selected = day in weekdays,
                            onClick = {
                                val next = if (day in weekdays) weekdays - day else weekdays + day
                                if (next.isNotEmpty()) onSelect(repeat.copy(weekdays = next))
                            },
                            label = { Text(labels.getOrElse(day - 1) { day.toString() }) },
                        )
                    }
                }
            }

            TodoRepeatKind.MONTHLY -> {
                val selectedDay = repeat.dayOfMonth ?: defaultDayOfMonth
                val scroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    (1..31).forEach { day ->
                        PressFilterChip(
                            selected = selectedDay == day,
                            onClick = { onSelect(repeat.copy(dayOfMonth = day)) },
                            label = { Text(day.toString()) },
                        )
                    }
                }
            }

            else -> Unit
        }
    }
}

/** 收起态提醒入口只放时间（已过期放状态），完整日期在展开后的滚轮里。 */
@Composable
internal fun reminderEntryLabel(reminder: TodoReminder): String = if (reminder.isPast(System.currentTimeMillis(), ZoneId.systemDefault())) {
    stringResource(R.string.todo_reminder_expired_short)
} else {
    stringResource(R.string.todo_reminder_time, reminder.hour, reminder.minute)
}

/**
 * 截止选择器（展开态）：年 / 月 / 日三列滚轮，全部在同一张卡片里。
 *
 * 可选范围是今天前后一年，允许补录过去到期的任务；年月日联动过滤越界与无效日期。
 */
@Composable
internal fun TodoDueWheels(
    initial: Long?,
    onSelectionChange: (Long) -> Unit,
) {
    val resources = LocalResources.current
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(zone) { LocalDate.now(zone) }
    val minDay = remember(today) { today.minusYears(1) }
    val maxDay = remember(today) { today.plusYears(1) }
    val minEpoch = minDay.toEpochDay()
    val maxEpoch = maxDay.toEpochDay()
    val seed = (initial ?: today.toEpochDay()).coerceIn(minEpoch, maxEpoch)
    val seedDate = remember(seed) { LocalDate.ofEpochDay(seed) }
    var year by rememberSaveable(initial, minEpoch) { mutableIntStateOf(seedDate.year) }
    var month by rememberSaveable(initial, minEpoch) { mutableIntStateOf(seedDate.monthValue) }
    var dayOfMonth by rememberSaveable(initial, minEpoch) { mutableIntStateOf(seedDate.dayOfMonth) }
    val years = remember(minDay, maxDay) { (minDay.year..maxDay.year).toList() }
    val months = remember(year, minDay, maxDay) {
        (1..12).filter { m ->
            val ym = YearMonth.of(year, m)
            !ym.atEndOfMonth().isBefore(minDay) && !ym.atDay(1).isAfter(maxDay)
        }
    }
    val effectiveMonth = month.coerceIn(months.first(), months.last())
    LaunchedEffect(effectiveMonth) {
        if (effectiveMonth != month) month = effectiveMonth
    }
    val days = remember(year, effectiveMonth, minDay, maxDay) {
        (1..YearMonth.of(year, effectiveMonth).lengthOfMonth()).filter { d ->
            val date = LocalDate.of(year, effectiveMonth, d)
            !date.isBefore(minDay) && !date.isAfter(maxDay)
        }
    }
    val effectiveDay = dayOfMonth.coerceIn(days.first(), days.last())
    LaunchedEffect(effectiveDay) {
        if (effectiveDay != dayOfMonth) dayOfMonth = effectiveDay
    }
    val selectedEpochDay = LocalDate.of(year, effectiveMonth, effectiveDay).toEpochDay()
    LaunchedEffect(selectedEpochDay) { onSelectionChange(selectedEpochDay) }

    val yearLabel = remember(resources) {
        { value: Int -> resources.getString(R.string.todo_due_year, value) }
    }
    val monthLabel = remember(resources) {
        { value: Int -> resources.getString(R.string.todo_due_month, value) }
    }
    val dayLabel = remember(resources) {
        { value: Int -> resources.getString(R.string.todo_due_day, value) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ListSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        key(years) {
            WheelColumn(
                values = years,
                initialIndex = years.indexOf(year).coerceAtLeast(0),
                onSelected = { year = years[it] },
                label = yearLabel,
                modifier = Modifier.weight(1.4f),
            )
        }
        key(year) {
            WheelColumn(
                values = months,
                initialIndex = months.indexOf(effectiveMonth).coerceAtLeast(0),
                onSelected = { month = months[it] },
                label = monthLabel,
                modifier = Modifier.weight(1f),
            )
        }
        key(year, effectiveMonth) {
            WheelColumn(
                values = days,
                initialIndex = days.indexOf(effectiveDay).coerceAtLeast(0),
                onSelected = { dayOfMonth = days[it] },
                label = dayLabel,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 提醒选择器（展开态）：日期 / 时 / 分三列滚轮，全部在同一张卡片里。
 *
 * 今天只列未来时间：时列从当前小时开始，分列在当前小时只给下一分钟起；
 * 今天已经没有未来分钟时日期列直接从明天开始。滚轮本身滚不到过去，
 * 不再需要单独的“已过期”状态行或确认校验。
 */
@Composable
internal fun TodoReminderWheels(
    initial: TodoReminder?,
    onSelectionChange: (TodoReminder) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val zone = remember { ZoneId.systemDefault() }
    // 展开时取一次“现在”：滚轮列不随后续分钟跳动收缩；本次弹窗内选到的时间始终是未来。
    val nowDateTime = remember { LocalDateTime.now(zone) }
    val nowMillis = remember(nowDateTime) { nowDateTime.atZone(zone).toInstant().toEpochMilli() }
    val todayEpochDay = nowDateTime.toLocalDate().toEpochDay()
    val earliestTodayMinute = nowDateTime.hour * 60 + nowDateTime.minute + 1
    val todayHasFuture = earliestTodayMinute < TodoReminder.MinutesPerDay
    val firstDay = if (todayHasFuture) todayEpochDay else todayEpochDay + 1
    val days = remember(firstDay) { (0 until ReminderDayCount).map { firstDay + it } }
    val fallback = remember(nowDateTime, days) {
        val oneHourLater = nowDateTime.plusHours(1)
        TodoReminder(
            day = oneHourLater.toLocalDate().toEpochDay().coerceIn(days.first(), days.last()),
            minuteOfDay = oneHourLater.hour * 60 + oneHourLater.minute,
        )
    }
    // 已过期或超出一年的旧提醒不作初值；收起态仍显示“已过期”，展开后默认“一小时后”。
    val seed = initial
        ?.takeIf { !it.isPast(nowMillis, zone) && it.day in days.first()..days.last() }
        ?: fallback
    var day by rememberSaveable(initial, firstDay) { mutableLongStateOf(seed.day) }
    var minuteOfDay by rememberSaveable(initial, firstDay) { mutableIntStateOf(seed.minuteOfDay) }
    val firstHour = earliestTodayMinute / 60
    val firstMinute = earliestTodayMinute % 60
    val effectiveMinuteOfDay = if (day == todayEpochDay) {
        minuteOfDay.coerceAtLeast(earliestTodayMinute)
            .coerceAtMost(TodoReminder.MinutesPerDay - 1)
    } else {
        minuteOfDay.coerceIn(0, TodoReminder.MinutesPerDay - 1)
    }
    val selected = TodoReminder(day = day, minuteOfDay = effectiveMinuteOfDay)
    val selectedHour = selected.hour
    val selectedMinute = selected.minute
    val hours = remember(day, todayEpochDay, firstHour) {
        if (day == todayEpochDay) (firstHour..23).toList() else (0..23).toList()
    }
    val minutes = remember(day, todayEpochDay, selectedHour, firstHour, firstMinute) {
        if (day == todayEpochDay && selectedHour == firstHour) {
            (firstMinute..59).toList()
        } else {
            (0..59).toList()
        }
    }
    // 日期切回今天时把选中值夹到第一个合法分钟；显示与回调都用 effective 值。
    LaunchedEffect(effectiveMinuteOfDay) {
        if (effectiveMinuteOfDay != minuteOfDay) minuteOfDay = effectiveMinuteOfDay
    }
    LaunchedEffect(selected) { onSelectionChange(selected) }

    val todayLabel = stringResource(R.string.todo_reminder_day_today)
    val tomorrowLabel = stringResource(R.string.todo_reminder_day_tomorrow)
    val dayLabel = remember(todayEpochDay, todayLabel, tomorrowLabel, context) {
        { epochDay: Long ->
            when (epochDay - todayEpochDay) {
                0L -> todayLabel

                1L -> tomorrowLabel

                else -> {
                    val date = LocalDate.ofEpochDay(epochDay)
                    resources.getString(
                        R.string.todo_reminder_day_date,
                        date.monthValue,
                        date.dayOfMonth,
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ListSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        key(firstDay) {
            WheelColumn(
                values = days,
                initialIndex = days.indexOf(day).coerceAtLeast(0),
                onSelected = { day = days[it] },
                label = dayLabel,
                modifier = Modifier.weight(1.6f),
            )
        }
        key(day) {
            WheelColumn(
                values = hours,
                initialIndex = hours.indexOf(selectedHour).coerceAtLeast(0),
                onSelected = { hour -> minuteOfDay = hours[hour] * 60 + selectedMinute },
                label = ::wheelNumber,
                modifier = Modifier.weight(1f),
            )
        }
        key(day, selectedHour) {
            WheelColumn(
                values = minutes,
                initialIndex = minutes.indexOf(selectedMinute).coerceAtLeast(0),
                onSelected = { minute -> minuteOfDay = selectedHour * 60 + minutes[minute] },
                label = ::wheelNumber,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 日期列向前给多少天：一年足够覆盖「写个待办顺便定个日子」，再多滚轮也不好找。 */
private const val ReminderDayCount = 365
