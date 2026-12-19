package hunoia.luno.records

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.hasCalendarSemantics
import hunoia.luno.notes.NotesSummaryTile
import hunoia.luno.records.R
import hunoia.luno.records.calendar.CalendarAgendaSection
import hunoia.luno.records.calendar.rememberCalendarAgendaState
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.ledger.LedgerSummaryTile
import hunoia.luno.records.record.EntryRecordDialog
import hunoia.luno.records.record.EntryTodayTile
import hunoia.luno.records.record.PendingEntryCheck
import hunoia.luno.records.record.groupEntriesToday
import hunoia.luno.records.record.toPendingCheck
import hunoia.luno.records.todo.TodoCard
import hunoia.luno.records.todo.TodoEditDialog
import hunoia.luno.records.todo.TodoUrgency
import hunoia.luno.records.todo.groupPending
import hunoia.luno.records.todo.rememberNow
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
 * 记录中心：跨域执行面（统一记录项 / 待办 / 记账 / 笔记）。
 *
 * 记录项（打卡 / 步进 / 记数 / 随记）只展示「今天」的摘要与轻操作：卡片组 + 「查看全部」进
 * 二级列表页；记数另列成卡片交给 [EntryNumberCard]。所有写入走 [EntryCenter]。
 */
@Composable
fun RecordCenterScreen(
    onOpenEntry: (String) -> Unit,
    onOpenEntryList: () -> Unit,
    onOpenTodosTab: () -> Unit,
    onNewEntry: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLedger: () -> Unit = {},
    onQuickAddLedger: () -> Unit = onOpenLedger,
    onOpenNotes: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = ListItemVerticalPadding,
) {
    val entryConfig by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val todoConfig by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val today = rememberTodayEpochDay()
    val now = rememberNow()
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    // 日程状态上提到页面层：列表项回收不重查，靠 ContentObserver / resume 刷新。
    val calendarAgendaState = rememberCalendarAgendaState()

    val entryGroups = remember(entryConfig, today) { groupEntriesToday(entryConfig, today) }
    val habitEntryIds = remember(entryConfig) {
        entryConfig.entries
            .filter { it.hasCalendarSemantics && it.form != EntryForm.NUMBER }
            .map { it.id }
            .toSet()
    }
    val numberEntries = remember(entryConfig) {
        entryConfig.entries.filter { it.form == EntryForm.NUMBER }
    }
    val dueTiles = remember(entryGroups, habitEntryIds) {
        entryGroups.due.filter { it.entryId in habitEntryIds }
    }
    val pendingGroups = remember(todoConfig.todos, now) {
        groupPending(todoConfig.todos.filterNot { it.done }, now)
    }
    val pendingTodos = remember(pendingGroups) {
        pendingGroups
            .filter { it.urgency == TodoUrgency.Overdue || it.urgency == TodoUrgency.Today }
            .flatMap { it.todos }
    }
    val overdueTodos = remember(pendingGroups) {
        pendingGroups.firstOrNull { it.urgency == TodoUrgency.Overdue }?.todos.orEmpty()
    }
    val recordedTodayByEntry = remember(entryConfig, today) {
        entryConfig.entries.associate { entry ->
            entry.id to entryConfig.hasEventOn(entry.id, today)
        }
    }
    val entryDone = entryGroups.done.count { it.entryId in habitEntryIds }
    val entryTotal = entryDone + dueTiles.size
    val entryCount = entryConfig.entries.size
    val todoDoneToday = remember(todoConfig.todos, today, zone) {
        todoConfig.todos.count { todo ->
            todo.done && todo.completedAt?.let { epochDayOf(it, zone) == today } == true
        }
    }
    val numberDone = numberEntries.count { recordedTodayByEntry[it.id] == true }

    var pendingEntry by remember { mutableStateOf<PendingEntryCheck?>(null) }
    var editingTodoId by remember { mutableStateOf<String?>(null) }
    var recordingEntryId by remember { mutableStateOf<String?>(null) }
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

    val recordingEntry = recordingEntryId?.let { entryConfig.entryById(it) }
    val hasSummary = entryTotal > 0 || pendingTodos.isNotEmpty() || todoDoneToday > 0 || numberEntries.isNotEmpty()
    val hasAny = hasSummary || entryCount > 0
    // 方形卡列数：常规两列，大字号单列（判据见 recordGridColumns）。
    val gridColumns = recordGridColumns(LocalDensity.current.fontScale)

    Box(modifier = modifier.fillMaxSize()) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
        ) {
            lazy {
                if (hasSummary) {
                    item(key = "record_summary") {
                        group {
                            item { shape ->
                                RecordSummaryGauges(
                                    shape = shape,
                                    habitDone = entryDone,
                                    habitTotal = entryTotal,
                                    todoDone = todoDoneToday,
                                    todoTotal = pendingTodos.size + todoDoneToday,
                                    todoOverdue = overdueTodos.size,
                                    metricDone = numberDone,
                                    metricTotal = numberEntries.size,
                                )
                            }
                        }
                    }
                } else if (!hasAny) {
                    item(key = "record_empty") {
                        EmptyState(
                            message = stringResource(R.string.record_center_empty),
                            action = {
                                PressTextButton(onClick = onNewEntry) {
                                    Text(stringResource(R.string.entry_add))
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
                if (entryCount > 0) {
                    item(key = "record_entries_header") {
                        // 统一记录项不再占一级 tab：整页入口恒在（回滑 / 全部完成时也能进完整列表）。
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, entryCount)
                        LunoSectionTitle(
                            title = stringResource(R.string.entry_list_title),
                            trailing = {
                                Box(
                                    modifier = Modifier.pressClickable(
                                        onClickLabel = viewAllLabel,
                                        onClick = onOpenEntryList,
                                    ),
                                ) {
                                    SectionBadge(text = viewAllLabel)
                                }
                            },
                        )
                    }
                    if (dueTiles.isNotEmpty()) {
                        item(key = "record_entries_grid") {
                            RecordTileGrid(
                                items = dueTiles.take(CenterPreviewCount),
                                columns = gridColumns,
                            ) { row, tileModifier ->
                                EntryTodayTile(
                                    row = row,
                                    onOpen = { onOpenEntry(row.entryId) },
                                    onCheck = {
                                        when {
                                            row.form == EntryForm.STEP || row.checkedToday -> pendingEntry = row.toPendingCheck()

                                            else -> {
                                                view.hapticTick()
                                                scope.launch {
                                                    val ok = EntryCenter.addEvent(
                                                        EntryEvent.of(row.entryId, System.currentTimeMillis(), value = 1.0, day = today),
                                                    )
                                                    if (!ok) showToast(R.string.trend_record_full)
                                                }
                                            }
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
                if (numberEntries.isNotEmpty()) {
                    item(key = "record_numbers_header") {
                        LunoSectionTitle(stringResource(R.string.entry_number_section))
                    }
                    val entries = numberEntries.sortedBy { recordedTodayByEntry[it.id] == true }
                    // 记数卡片独立成卡、sparkline 保持全宽，不并入两列网格。
                    items(entries, key = { "record-number-${it.id}" }) { entry ->
                        EntryNumberCard(
                            entry = entry,
                            events = entryConfig.eventsOf(entry.id),
                            recordedToday = recordedTodayByEntry[entry.id] == true,
                            today = today,
                            zone = zone,
                            shape = LargeShape,
                            onOpen = { onOpenEntry(entry.id) },
                            onRecord = { recordingEntryId = entry.id },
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

    pendingEntry?.let { action ->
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
            onDismissRequest = { pendingEntry = null },
            onConfirm = {
                if (action.checked) {
                    scope.launch {
                        val entry = EntryCenter.getConfig().entryById(action.entryId)
                        val step = if (entry?.form == EntryForm.STEP) {
                            entry.safeSteps.getOrNull(entry.safeStepIndex)?.step ?: entry.primaryStep
                        } else {
                            1.0
                        }
                        val ok = EntryCenter.addEvent(
                            EntryEvent.of(
                                action.entryId,
                                System.currentTimeMillis(),
                                value = step,
                                day = today,
                            ),
                        )
                        if (!ok) showToast(R.string.trend_record_full)
                    }
                } else {
                    scope.launch {
                        val live = EntryCenter.getConfig()
                        live.eventsOfDay(action.entryId, today).forEach { ev ->
                            if (ev.text == null) EntryCenter.removeEvent(ev.id)
                        }
                    }
                }
                pendingEntry = null
            },
        )
    }

    editingTodoId?.let { id ->
        TodoEditDialog(
            todoId = id,
            onDismiss = { editingTodoId = null },
        )
    }

    if (recordingEntry != null && recordingEntry.form == EntryForm.NUMBER) {
        EntryRecordDialog(
            entry = recordingEntry,
            onDismiss = { recordingEntryId = null },
            onSave = { event ->
                scope.launch {
                    val ok = EntryCenter.addEvent(event)
                    if (!ok) showToast(R.string.trend_record_full)
                }
                recordingEntryId = null
            },
        )
    }
}
