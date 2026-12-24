package hunoia.luno.records.todo

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoPriority
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.config.model.records.TodoRepeat
import hunoia.luno.config.model.records.TodoRepeatKind
import hunoia.luno.records.R
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.ui.RecordOptionEntry
import hunoia.luno.ui.component.PressFilterChip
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
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * 待办编辑弹窗（应用内列表页 / 面板部件 / 桌面部件共用）。
 *
 * [todoId] 为空 = 新增；非空 = 编辑（预填文字与提醒）。
 * 输入框下方一行三个入口：截止 / 提醒 / 优先级。截止与提醒点一下把对应滚轮**内联展开**在卡片里，
 * 再点一次确认并收起；两者同一时间只展开一个。优先级是单按钮，点击直接在高 / 低之间切换。
 * 不换页、不嵌套二级弹层（ui-guidelines §3.2-5 / §4.4）。
 * 主取消 / 保存操作行始终位于卡片底部；已完成的待办隐藏提醒入口。
 *
 * 窗口 / 遮罩 / 进出场动画由 [AnchoredDialog] 统一提供；写回 [TodoCenter] 后先播退场再关闭，
 * [onChanged] 在写成功后调用（桌面部件用来立即刷新）。
 */
@Composable
fun TodoEditDialog(
    todoId: String?,
    onDismiss: () -> Unit,
    onChanged: () -> Unit = {},
    // true = 宿主是透明 Activity（部件入口），弹层直接铺在 Activity 窗口里，不再套 Compose Dialog。
    inlineHost: Boolean = false,
) {
    val config by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val existing = todoId?.let { config.todoById(it) }
    var textValue by rememberSaveable(todoId, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var priority by rememberSaveable(todoId) { mutableStateOf(existing?.priority ?: TodoPriority.Low) }
    var dueDay by rememberSaveable(todoId) { mutableStateOf(existing?.dueDay) }
    // 数据流到达后回填：首帧 config 尚未加载（existing=null），直接初始化会得到空串 / 默认优先级 / 空截止日。
    var filled by rememberSaveable(todoId) { mutableStateOf(false) }
    LaunchedEffect(existing?.id) {
        if (!filled && existing != null) {
            textValue = TextFieldValue(existing.text, selection = TextRange(existing.text.length))
            priority = existing.priority
            dueDay = existing.dueDay
            filled = true
        }
    }
    var reminder by rememberSaveable(todoId, stateSaver = ReminderSaver) {
        mutableStateOf(existing?.reminder)
    }
    var reminderFilled by rememberSaveable(todoId) { mutableStateOf(false) }
    LaunchedEffect(existing?.id) {
        if (!reminderFilled && existing != null) {
            reminder = existing.reminder
            reminderFilled = true
        }
    }
    var reminderExpanded by rememberSaveable(todoId) { mutableStateOf(false) }
    var reminderDraft by rememberSaveable(todoId, stateSaver = ReminderSaver) {
        mutableStateOf<TodoReminder?>(null)
    }
    val repeatState = rememberSaveable(todoId, saver = TodoRepeatEditStateSaver) { TodoRepeatEditState() }
    LaunchedEffect(existing?.id) {
        if (!repeatState.filled && existing != null) {
            repeatState.raw = encodeTodoRepeat(existing.repeat)
            repeatState.filled = true
        }
    }
    val repeat = decodeTodoRepeat(repeatState.raw)
    val todayDayOfMonth = remember { LocalDate.now(ZoneId.systemDefault()).dayOfMonth }
    var dueDraft by rememberSaveable(todoId) { mutableStateOf<Long?>(null) }
    var dueExpanded by rememberSaveable(todoId) { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val trimmed = textValue.text.trim()
    val focusRequester = remember { FocusRequester() }
    val curOnChanged by rememberUpdatedState(onChanged)
    // 卡片高度上限取稳定值（屏幕高），不取 imePadding 内的实时高度：
    // 键盘动画期间后者逐帧变小，卡片会跟着逐帧重排（§3.2-8）。键盘占位由 imePadding 的父约束夹住。
    val maxCardHeight = (LocalConfiguration.current.screenHeightDp.dp - PageGutter * 2)
        .coerceAtLeast(TodoDialogMinHeight)
    val mainScroll = rememberScrollState()

    val content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = { dismiss ->
        fun submit() {
            if (trimmed.isEmpty()) return
            // 不收键盘：关窗时 AnchoredDialog 统一 hide + 等 IME 落定，键盘和卡片同一段退场。
            val text = trimmed
            val targetDue = if (dueExpanded) dueDraft ?: dueDay else dueDay
            val targetReminder = if (reminderExpanded) reminderDraft ?: reminder else reminder
            scope.launch {
                if (existing == null) {
                    TodoCenter.addTodo(
                        TodoItem(
                            text = text,
                            createdAt = System.currentTimeMillis(),
                            reminder = targetReminder,
                            priority = priority,
                            dueDay = targetDue,
                            repeat = if (existing?.groupRunId == null) repeat else null,
                        ),
                    )
                } else {
                    TodoCenter.updateTodo(
                        existing.copy(
                            text = text,
                            reminder = targetReminder,
                            priority = priority,
                            dueDay = targetDue,
                            repeat = if (existing.groupRunId == null) repeat else existing.repeat,
                        ),
                    )
                }
                curOnChanged()
                dismiss()
            }
        }

        // 展开任一滚轮不打断输入态：不收键盘、不清焦点（曾试着等 IME 收起再展开，键盘下滑和卡片
        // 长高叠在一起更卡）。键盘在场时卡片整体被 imePadding 顶到键盘上方，超高由卡片内滚动兜底。
        fun toggleDue() {
            if (dueExpanded) {
                // 第二次点截止 = 确认当前滚轮选择并收起；没收到滚轮回调就保留原值。
                dueDraft?.let { dueDay = it }
                dueDraft = null
                dueExpanded = false
            } else {
                if (reminderExpanded) {
                    reminderDraft?.let { reminder = it }
                    reminderDraft = null
                    reminderExpanded = false
                }
                repeatState.expanded = false
                dueDraft = null
                dueExpanded = true
            }
        }

        fun toggleReminder() {
            if (reminderExpanded) {
                // 第二次点闹钟 = 确认当前滚轮选择并收起；没收到滚轮回调就保留原值。
                reminderDraft?.let { reminder = it }
                reminderDraft = null
                reminderExpanded = false
            } else {
                if (dueExpanded) {
                    dueDraft?.let { dueDay = it }
                    dueDraft = null
                    dueExpanded = false
                }
                repeatState.expanded = false
                reminderDraft = null
                reminderExpanded = true
            }
        }

        fun toggleRepeat() {
            if (repeatState.expanded) {
                repeatState.expanded = false
            } else {
                if (dueExpanded) {
                    dueDraft?.let { dueDay = it }
                    dueDraft = null
                    dueExpanded = false
                }
                if (reminderExpanded) {
                    reminderDraft?.let { reminder = it }
                    reminderDraft = null
                    reminderExpanded = false
                }
                repeatState.expanded = true
            }
        }

        // 自动聚焦：等窗口真正拿到焦点后再请求，冷启动首帧请求会被 Compose 丢掉、拿不到编辑
        // 会话（IME 收到 inputType=NULL，键盘不弹）。键盘由 AnchoredDialog /
        // AnchoredDialogContent 内置的 ShowImeOnOpen 在聚焦后显式拉起。
        FocusWhenWindowReady(focusRequester)

        LunoDialogField(
            value = textValue,
            onValueChange = { textValue = it },
            placeholder = stringResource(R.string.todo_text_hint),
            focusRequester = focusRequester,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        TodoEntryRow(
            dueDay = dueDay,
            dueShown = if (dueExpanded) dueDraft ?: dueDay else dueDay,
            dueExpanded = dueExpanded,
            onDueToggle = { toggleDue() },
            onDueClear = {
                dueDay = null
                dueDraft = null
                dueExpanded = false
            },
            reminder = reminder,
            reminderShown = if (reminderExpanded) reminderDraft ?: reminder else reminder,
            reminderExpanded = reminderExpanded,
            showReminder = existing?.done != true,
            onReminderToggle = { toggleReminder() },
            onReminderClear = {
                reminder = null
                reminderDraft = null
                reminderExpanded = false
            },
            priority = priority,
            onPriorityToggle = {
                priority = if (priority == TodoPriority.High) TodoPriority.Low else TodoPriority.High
            },
        )
        // 组内子项不支持单条 repeat（避免与组周期叠加出重复），组卡派生的待办隐藏重复入口。
        if (existing?.groupRunId == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MinInteractiveSize),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecordOptionEntry(
                    imageVector = LunoIcons.Repeat.vector,
                    label = repeat?.let { todoRepeatLabel(it) },
                    expanded = repeatState.expanded,
                    active = repeat != null || repeatState.expanded,
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    onClick = { toggleRepeat() },
                    onClickLabel = stringResource(
                        when {
                            repeatState.expanded -> R.string.todo_repeat_collapse
                            repeat == null -> R.string.todo_repeat_add
                            else -> R.string.todo_repeat_edit
                        },
                    ),
                    onClear = if (repeat != null) ({ repeatState.raw = "" }) else null,
                    clearLabel = if (repeat != null) stringResource(R.string.todo_repeat_clear) else null,
                )
            }
            if (repeatState.expanded) {
                TodoRepeatEditor(
                    repeat = repeat,
                    defaultDayOfMonth = todayDayOfMonth,
                    onSelect = { repeatState.raw = encodeTodoRepeat(it) },
                )
            }
        }
        // 展开 / 收起：滚轮留在原卡里，主操作行始终是底部的取消 / 保存。
        if (dueExpanded) {
            TodoDueWheels(
                initial = dueDay,
                onSelectionChange = { dueDraft = it },
            )
        }
        if (reminderExpanded) {
            TodoReminderWheels(
                initial = reminder,
                onSelectionChange = { reminderDraft = it },
            )
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = { submit() },
            confirmLabel = stringResource(R.string.todo_save),
            confirmEnabled = trimmed.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    // 展开提醒后卡片变高（大字体下更高），统一保留滚动兜底；滚轮自己是嵌套滚动的子节点，
    // 拖动优先由滚轮消费，不会和卡片的 verticalScroll 抢手势。
    // 高度过渡用 animateContentSize 而不是 AnimatedContent 的 SizeTransform：后者在
    // verticalScroll 的无限高度约束下会把新内容按「当前动画高度」测量，卡片停在半程、
    // 子项被压成 0 高后互相叠在一起（实机复现过）。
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
            // 进场就让窗口自己拉起键盘：和卡片上滑同一段动画（见 AnchoredDialog 的 imeAutoShow）。
            imeAutoShow = true,
            cardModifier = cardModifier,
            content = content,
        )
    }
}

/** 重复编辑的集中状态（一个状态类型：草稿串 / 是否已回填 / 是否展开）。 */
@androidx.compose.runtime.Stable
internal class TodoRepeatEditState {
    var raw by mutableStateOf("")
    var filled by mutableStateOf(false)
    var expanded by mutableStateOf(false)
}

private val TodoRepeatEditStateSaver = listSaver<TodoRepeatEditState, Any>(
    save = { listOf(it.raw, it.filled, it.expanded) },
    restore = {
        TodoRepeatEditState().apply {
            raw = it[0] as String
            filled = it[1] as Boolean
            expanded = it[2] as Boolean
        }
    },
)

/** 重复规则 → 可随 rememberSaveable 保存的短串（空 = 不重复）。 */
private fun encodeTodoRepeat(repeat: TodoRepeat?): String = when (repeat?.kind) {
    null -> ""
    TodoRepeatKind.DAILY -> "DAILY"
    TodoRepeatKind.WEEKDAYS -> "WEEKDAYS"
    TodoRepeatKind.WEEKLY -> "WEEKLY:" + repeat.weekdays.sorted().joinToString(",")
    TodoRepeatKind.MONTHLY -> "MONTHLY:" + (repeat.dayOfMonth ?: 1)
}

private fun decodeTodoRepeat(raw: String): TodoRepeat? = when {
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

/**
 * 输入框下方的单行入口：截止 / 提醒 / 优先级。
 *
 * 截止与提醒沿用旧提醒入口的无底色图标风格：圆形图标底 + 简短值，已设置时入口内带清除键；
 * 未设置只显示图标（语义由无障碍标签给出）。优先级是单个无底色按钮，只显示高 / 低。
 */
@Composable
private fun TodoEntryRow(
    dueDay: Long?,
    dueShown: Long?,
    dueExpanded: Boolean,
    onDueToggle: () -> Unit,
    onDueClear: () -> Unit,
    reminder: TodoReminder?,
    reminderShown: TodoReminder?,
    reminderExpanded: Boolean,
    showReminder: Boolean,
    onReminderToggle: () -> Unit,
    onReminderClear: () -> Unit,
    priority: TodoPriority,
    onPriorityToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dueText = dueShown?.let { dueLabel(it) }
    val dueToggleLabel = stringResource(
        when {
            dueExpanded -> R.string.todo_due_confirm_collapse
            dueDay == null -> R.string.todo_due_add
            else -> R.string.todo_due_edit
        },
    )
    val reminderText = reminderShown?.let { reminderEntryLabel(it) }
    val reminderToggleLabel = stringResource(
        when {
            reminderExpanded -> R.string.todo_reminder_confirm_collapse
            reminder == null -> R.string.todo_reminder_add
            else -> R.string.todo_reminder_edit
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinInteractiveSize),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RecordOptionEntry(
            imageVector = LunoIcons.DateRange.vector,
            label = dueText,
            expanded = dueExpanded,
            active = dueDay != null || dueExpanded,
            labelColor = scheme.onSurface,
            onClick = onDueToggle,
            onClickLabel = dueToggleLabel,
            onClear = if (dueDay != null) onDueClear else null,
            clearLabel = if (dueDay != null) {
                stringResource(R.string.todo_due_date_clear)
            } else {
                null
            },
        )
        // 已完成的待办不提醒：隐藏闹钟入口。
        if (showReminder) {
            Spacer(Modifier.width(CardInnerSpacing))
            RecordOptionEntry(
                imageVector = LunoIcons.Alarm.vector,
                label = reminderText,
                expanded = reminderExpanded,
                active = reminder != null || reminderExpanded,
                labelColor = if (reminderShown?.isPast(System.currentTimeMillis(), ZoneId.systemDefault()) == true) {
                    scheme.error
                } else {
                    scheme.onSurface
                },
                onClick = onReminderToggle,
                onClickLabel = reminderToggleLabel,
                onClear = if (reminder != null) onReminderClear else null,
                clearLabel = if (reminder != null) {
                    stringResource(R.string.todo_reminder_clear)
                } else {
                    null
                },
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            modifier = Modifier
                .widthIn(min = MinInteractiveSize)
                .heightIn(min = MinInteractiveSize)
                .pressClickable(
                    onClickLabel = stringResource(R.string.todo_priority_toggle),
                    onClick = onPriorityToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = priorityLabel(priority),
                style = MaterialTheme.typography.bodyMedium,
                color = if (priority == TodoPriority.High) scheme.primary else scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 收起态提醒入口只放时间（已过期放状态），完整日期在展开后的滚轮里。 */
@Composable
private fun reminderEntryLabel(reminder: TodoReminder): String = if (reminder.isPast(System.currentTimeMillis(), ZoneId.systemDefault())) {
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
private fun TodoDueWheels(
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
private fun TodoReminderWheels(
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

/** 卡片最小高度：给输入框、入口行和底部按钮留出可点空间。 */
private val TodoDialogMinHeight = 240.dp

/** `TodoReminder?` 的 Bundle 友好编码：`day:minuteOfDay`，空串 = 无提醒。 */
private val ReminderSaver: Saver<TodoReminder?, String> = Saver(
    save = { reminder ->
        reminder?.let { "${it.day}:${it.minuteOfDay}" } ?: ""
    },
    restore = { raw ->
        if (raw.isEmpty()) {
            null
        } else {
            val separator = raw.indexOf(':')
            if (separator <= 0) {
                null
            } else {
                val day = raw.substring(0, separator).toLongOrNull()
                val minute = raw.substring(separator + 1).toIntOrNull()
                if (day != null && minute != null) TodoReminder(day, minute) else null
            }
        }
    },
)
