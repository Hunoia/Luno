package hunoia.luno.records

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.hapticTick
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.trendEntry
import hunoia.luno.notes.NotesSummaryTile
import hunoia.luno.records.R
import hunoia.luno.records.calendar.CalendarAgendaSection
import hunoia.luno.records.calendar.rememberCalendarAgendaState
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.HabitCenter
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.domain.TrendCenter
import hunoia.luno.records.habit.HabitTodayTile
import hunoia.luno.records.habit.PendingHabitCheck
import hunoia.luno.records.habit.groupHabitsToday
import hunoia.luno.records.habit.toPendingCheck
import hunoia.luno.records.ledger.LedgerSummaryTile
import hunoia.luno.records.todo.TodoCard
import hunoia.luno.records.todo.TodoEditDialog
import hunoia.luno.records.todo.TodoUrgency
import hunoia.luno.records.todo.groupPending
import hunoia.luno.records.todo.rememberNow
import hunoia.luno.records.trend.TrendRecordDialog
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.rememberLunoUndoState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.SectionBadge
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import kotlinx.coroutines.launch
import java.time.ZoneId

private const val CenterPreviewCount = 5

/**
 * 记录中心：替换原趋势 tab 的跨域执行面。
 *
 * 习惯/待办只展示「今天」的摘要与轻操作：习惯「查看全部」进二级列表页，待办切到待办 tab；
 * 趋势是主内容。摘要用三个环替代整句统计，趋势卡用全宽 sparkline 替代文字串；所有写入
 * 走各自 domain 门面。
 */
@Composable
fun RecordCenterScreen(
    onOpenHabit: (String) -> Unit,
    onOpenMetric: (String) -> Unit,
    onOpenHabitList: () -> Unit,
    onOpenTodosTab: () -> Unit,
    onNewHabit: () -> Unit,
    onNewMetric: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLedger: () -> Unit = {},
    onQuickAddLedger: () -> Unit = onOpenLedger,
    onOpenNotes: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = ListItemVerticalPadding,
) {
    val habitConfig by HabitCenter.habitConfig.collectAsStateWithLifecycle(initialValue = HabitCenter.latestHabitConfig())
    val todoConfig by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val trendConfig by TrendCenter.trendConfig.collectAsStateWithLifecycle(initialValue = TrendCenter.latestTrendConfig())
    val today = rememberTodayEpochDay()
    val now = rememberNow()
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    // 日程状态上提到页面层：列表项回收不重查，靠 ContentObserver / resume 刷新。
    val calendarAgendaState = rememberCalendarAgendaState()

    val habitGroups = remember(habitConfig, today) { groupHabitsToday(habitConfig, today) }
    val pendingTodos = remember(todoConfig.todos, now) {
        groupPending(todoConfig.todos.filterNot { it.done }, now)
            .filter { it.urgency == TodoUrgency.Overdue || it.urgency == TodoUrgency.Today }
            .flatMap { it.todos }
    }
    val overdueTodos = remember(pendingTodos) {
        pendingTodos.filter { todo ->
            groupPending(listOf(todo), now).any { it.urgency == TodoUrgency.Overdue }
        }
    }
    val trendRows = remember(trendConfig, today, zone) {
        trendConfig.metrics.map { metric ->
            val entries = trendConfig.entriesOf(metric.id)
            val recordedToday = entries.any { epochDayOf(it.atMillis, zone) == today }
            metric to recordedToday
        }
    }
    val recordedTodayByMetric = remember(trendRows) { trendRows.associate { it.first.id to it.second } }
    val habitDone = habitGroups.done.size
    val habitTotal = habitDone + habitGroups.due.size
    // 今天没有应打卡的习惯时也要留入口：判据用「有没有习惯」，不是「今天有没有事」。
    val habitCount = remember(habitConfig) { habitConfig.habits.size }
    val todoDoneToday = remember(todoConfig.todos, today, zone) {
        todoConfig.todos.count { todo ->
            todo.done && todo.completedAt?.let { epochDayOf(it, zone) == today } == true
        }
    }
    val metricDone = trendRows.count { it.second }

    var pendingHabit by remember { mutableStateOf<PendingHabitCheck?>(null) }
    var editingTodoId by remember { mutableStateOf<String?>(null) }
    var recordingMetricId by remember { mutableStateOf<String?>(null) }
    val undo = rememberLunoUndoState<CenterUndo>()

    fun complete(todo: hunoia.luno.config.model.records.TodoItem) {
        scope.launch {
            TodoCenter.toggleTodo(todo.id, true)
            undo.offer(
                CenterUndo(text = todo.text, kind = CenterUndoKind.Complete) {
                    scope.launch { TodoCenter.toggleTodo(todo.id, false) }
                },
            )
        }
    }

    val recordingMetric = recordingMetricId?.let { trendConfig.metricById(it) }
    val hasAny = habitTotal > 0 || pendingTodos.isNotEmpty() || trendConfig.metrics.isNotEmpty()
    // 方形卡列数：常规两列，大字号单列（判据见 recordGridColumns）。
    val gridColumns = recordGridColumns(LocalDensity.current.fontScale)

    Box(modifier = modifier.fillMaxSize()) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
        ) {
            lazy {
                if (hasAny) {
                    item(key = "record_summary") {
                        group {
                            item { shape ->
                                RecordSummaryGauges(
                                    shape = shape,
                                    habitDone = habitDone,
                                    habitTotal = habitTotal,
                                    todoDone = todoDoneToday,
                                    todoTotal = pendingTodos.size + todoDoneToday,
                                    todoOverdue = overdueTodos.size,
                                    metricDone = metricDone,
                                    metricTotal = trendConfig.metrics.size,
                                )
                            }
                        }
                    }
                } else {
                    item(key = "record_empty") {
                        EmptyState(
                            message = stringResource(R.string.record_center_empty),
                            action = {
                                PressTextButton(onClick = onNewMetric) {
                                    Text(stringResource(R.string.trend_add))
                                }
                            },
                        )
                    }
                }
                if (todoConfig.calendarAgendaEnabled) {
                    item(key = "record_calendar_agenda") {
                        CalendarAgendaSection(state = calendarAgendaState, daysAhead = 7)
                    }
                }
                // 记账 + 笔记聚合：同组两张双列卡；完整流水 / 列表在各自 tab。
                item(key = "record_ledger_notes") {
                    RecordTilePair(
                        columns = gridColumns,
                        first = { modifier ->
                            LedgerSummaryTile(
                                onOpen = onOpenLedger,
                                onQuickAdd = onQuickAddLedger,
                                modifier = modifier.heightIn(min = RecordTileMinHeight),
                            )
                        },
                        second = { modifier ->
                            NotesSummaryTile(
                                onOpen = onOpenNotes,
                                modifier = modifier.heightIn(min = RecordTileMinHeight),
                            )
                        },
                    )
                }
                if (habitCount > 0) {
                    item(key = "record_habits_header") {
                        // 习惯不再占一级 tab：整页入口恒在（回滑 / 全部完成时也能进完整列表）。
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, habitCount)
                        LunoSectionTitle(
                            title = stringResource(R.string.habit_list_title),
                            trailing = {
                                Box(
                                    modifier = Modifier.pressClickable(
                                        onClickLabel = viewAllLabel,
                                        onClick = onOpenHabitList,
                                    ),
                                ) {
                                    SectionBadge(text = viewAllLabel)
                                }
                            },
                        )
                    }
                    if (habitGroups.due.isNotEmpty()) {
                        item(key = "record_habits_grid") {
                            RecordTileGrid(
                                items = habitGroups.due.take(CenterPreviewCount),
                                columns = gridColumns,
                            ) { row, tileModifier ->
                                HabitTodayTile(
                                    row = row,
                                    onOpen = { onOpenHabit(row.habitId) },
                                    onCheck = {
                                        if (row.target == 1 && !row.checkedToday) {
                                            view.hapticTick()
                                            scope.launch { HabitCenter.incrementHabit(row.habitId, today) }
                                        } else {
                                            pendingHabit = row.toPendingCheck()
                                        }
                                    },
                                    modifier = tileModifier.heightIn(min = RecordHabitTileMinHeight),
                                )
                            }
                        }
                    }
                }
                if (pendingTodos.isNotEmpty()) {
                    item(key = "record_todos_header") {
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, pendingTodos.size)
                        LunoSectionTitle(
                            title = stringResource(R.string.todo_list_title),
                            trailing = {
                                Box(
                                    modifier = Modifier.pressClickable(
                                        onClickLabel = viewAllLabel,
                                        onClick = onOpenTodosTab,
                                    ),
                                ) {
                                    SectionBadge(text = viewAllLabel)
                                }
                            },
                        )
                    }
                    item(key = "record_todos_grid") {
                        RecordTileGrid(
                            items = pendingTodos.take(CenterPreviewCount),
                            columns = gridColumns,
                        ) { todo, tileModifier ->
                            TodoCard(
                                todo = todo,
                                nowMillis = now,
                                onToggle = { complete(todo) },
                                onEdit = { editingTodoId = todo.id },
                                modifier = tileModifier.heightIn(min = RecordTileMinHeight),
                            )
                        }
                    }
                }
                if (trendConfig.metrics.isNotEmpty()) {
                    item(key = "record_trends_header") {
                        LunoSectionTitle(stringResource(R.string.trend_list_title))
                    }
                    val metrics = trendRows
                        .sortedBy { it.second }
                        .map { it.first }
                    // 趋势是主内容：每张卡独立成卡、sparkline 保持全宽，不并入两列网格。
                    items(metrics, key = { "record-metric-${it.id}" }) { metric ->
                        TrendMetricCard(
                            metric = metric,
                            entries = trendConfig.entriesOf(metric.id),
                            recordedToday = recordedTodayByMetric[metric.id] == true,
                            today = today,
                            zone = zone,
                            shape = LargeShape,
                            onOpen = { onOpenMetric(metric.id) },
                            onRecord = { recordingMetricId = metric.id },
                        )
                    }
                }
            }
        }

        LunoUndoHost(
            state = undo,
            actionLabel = stringResource(R.string.todo_undo_action),
            message = { action ->
                stringResource(
                    when (action.kind) {
                        CenterUndoKind.Complete -> R.string.todo_undo_complete
                    },
                    action.text,
                )
            },
            onUndo = { it.onUndo() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = PageGutter, end = PageGutter, bottom = undoBarBottomInset),
        )
    }

    pendingHabit?.let { action ->
        ConfirmDialog(
            title = stringResource(
                if (action.checked) R.string.habit_today_check_confirm_title else R.string.habit_today_uncheck_confirm_title,
            ),
            text = stringResource(
                if (action.checked) {
                    R.string.habit_today_check_confirm_text
                } else {
                    R.string.habit_today_uncheck_confirm_text
                },
                action.name,
                action.nextCount,
                action.target,
            ),
            confirmLabel = stringResource(
                if (action.checked) R.string.habit_today_check_confirm_action else R.string.habit_today_uncheck_confirm_action,
            ),
            destructive = !action.checked,
            onDismissRequest = { pendingHabit = null },
            onConfirm = {
                if (action.checked) {
                    scope.launch { HabitCenter.incrementHabit(action.habitId, today) }
                } else {
                    scope.launch { HabitCenter.setHabitCheck(action.habitId, today, false) }
                }
                pendingHabit = null
            },
        )
    }

    editingTodoId?.let { id ->
        TodoEditDialog(
            todoId = id,
            onDismiss = { editingTodoId = null },
        )
    }

    recordingMetric?.let { metric ->
        TrendRecordDialog(
            metric = metric,
            onDismiss = { recordingMetricId = null },
            onSave = { values, atMillis, note, recordedAt ->
                scope.launch {
                    val added = TrendCenter.addEntry(
                        metric.id,
                        trendEntry(atMillis, values, note = note, recordedAt = recordedAt),
                    )
                    if (!added) showToast(R.string.trend_record_full)
                    recordingMetricId = null
                }
            },
        )
    }
}
