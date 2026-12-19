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
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryInputMode
import hunoia.luno.config.model.records.centerVisible
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.notes.NotesSummaryTile
import hunoia.luno.records.R
import hunoia.luno.records.calendar.CalendarAgendaSection
import hunoia.luno.records.calendar.rememberCalendarAgendaState
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.ledger.LedgerSummaryTile
import hunoia.luno.records.record.EntryCenterTile
import hunoia.luno.records.record.EntryRecordDialog
import hunoia.luno.records.record.EntryStepCapsule
import hunoia.luno.records.record.EntryToday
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
 * 记录项按**记录语义**给不同的卡（ui-guidelines §4.1.1）：
 * - 完成型（打卡）：方卡 + 打卡圆；**今天完成即从中心页收起**（完成即隐藏）。
 * - 数量型（步进计数）：方卡 + 今日进度 + 步进胶囊；恒显示，还能继续加。
 * - 数量型（记数）：整行卡 + sparkline 曲线；恒显示，趋势一眼可见。
 * - 文本型（随记）：方卡 + 今日条数 + 「记一条」；恒显示。
 *
 * 所有写入走 [EntryCenter]。
 */
@Composable
fun RecordCenterScreen(
    onOpenEntry: (String) -> Unit,
    onOpenEntryList: () -> Unit,
    onOpenReview: () -> Unit = {},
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
    // 中心页的记录项：完成型完成即隐藏，数量型 / 文本型恒显示。
    // 方卡网格只放打卡与随记；计数项一律走整行曲线卡（两种录入方式都在那一段）。
    val centerEntries = remember(entryGroups) {
        (entryGroups.due + entryGroups.done + entryGroups.logged)
            .filter { row -> row.entry.form != EntryForm.COUNT }
            .filter { row -> row.entry.form.centerVisible(row.settledToday) }
    }
    val countRows = remember(entryGroups) {
        (entryGroups.due + entryGroups.done + entryGroups.logged)
            .filter { row -> row.entry.form == EntryForm.COUNT }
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
    // 摘要三环按语义拆：打卡完成率 / 待办完成率 / 今日有记录的数量型 + 文本型。
    val checkEntries = remember(entryConfig) {
        entryConfig.entries.filter { it.form == EntryForm.CHECK }
    }
    val checkDone = remember(entryGroups, checkEntries) {
        val ids = checkEntries.map { it.id }.toSet()
        entryGroups.done.count { it.entryId in ids }
    }
    val checkTotal = checkEntries.size
    val valueEntries = remember(entryConfig) {
        entryConfig.entries.filter { it.form != EntryForm.CHECK }
    }
    val valueDone = remember(entryConfig, today, valueEntries) {
        valueEntries.count { entryConfig.hasEventOn(it.id, today) }
    }
    val todoDoneToday = remember(todoConfig.todos, today, zone) {
        todoConfig.todos.count { todo ->
            todo.done && todo.completedAt?.let { epochDayOf(it, zone) == today } == true
        }
    }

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
    val hasSummary = checkTotal > 0 || valueEntries.isNotEmpty() ||
        pendingTodos.isNotEmpty() || todoDoneToday > 0
    val hasAny = hasSummary || entryConfig.entries.isNotEmpty()
    // 方形卡列数：常规两列，大字号单列（判据见 recordGridColumns）。
    val gridColumns = recordGridColumns(LocalDensity.current.fontScale)

    fun onStepEntry(row: EntryToday) {
        view.hapticTick()
        scope.launch {
            val ok = EntryCenter.record(row.entryId)
            if (!ok) showToast(R.string.trend_record_full)
        }
    }

    // 卡上的写入：与二级列表同一口径（打卡直写 / 撤销走确认，步进直写一步）。
    fun onCheckEntry(row: EntryToday) {
        when {
            row.entry.inputMode == EntryInputMode.Step -> onStepEntry(row)

            row.checkedToday -> pendingEntry = row.toPendingCheck()

            else -> {
                view.hapticTick()
                scope.launch {
                    val ok = EntryCenter.record(row.entryId)
                    if (!ok) showToast(R.string.trend_record_full)
                }
            }
        }
    }

    fun onNegativeStep(row: EntryToday) {
        val entry = row.entry
        if (!entry.allowNegative) return
        scope.launch { EntryCenter.record(row.entryId, delta = -entry.primaryStep) }
    }

    fun onCycleStep(row: EntryToday) {
        scope.launch {
            val entry = EntryCenter.getConfig().entryById(row.entryId) ?: return@launch
            val next = (row.stepIndex + 1) % entry.safeSteps.size
            EntryCenter.upsertEntry(entry.copy(stepIndex = next))
        }
    }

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
                                    onClick = onOpenReview,
                                    habitDone = checkDone,
                                    habitTotal = checkTotal,
                                    todoDone = todoDoneToday,
                                    todoTotal = pendingTodos.size + todoDoneToday,
                                    todoOverdue = overdueTodos.size,
                                    metricDone = valueDone,
                                    metricTotal = valueEntries.size,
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
                if (centerEntries.isNotEmpty()) {
                    item(key = "record_entries_header") {
                        // 统一记录项不再占一级 tab：整页入口恒在（回滑 / 全部完成时也能进完整列表）。
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, entryConfig.entries.size)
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
                    item(key = "record_entries_grid") {
                        RecordTileGrid(
                            items = centerEntries.take(CenterPreviewCount),
                            columns = gridColumns,
                        ) { row, tileModifier ->
                            EntryCenterTile(
                                row = row,
                                onOpen = { onOpenEntry(row.entryId) },
                                onCheck = { onCheckEntry(row) },
                                onNote = { recordingEntryId = row.entryId },
                                modifier = tileModifier.heightIn(min = RecordHabitTileMinHeight),
                            )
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
                if (countRows.isNotEmpty()) {
                    item(key = "record_counts_header") {
                        LunoSectionTitle(stringResource(R.string.entry_count_section))
                    }
                    val rows = countRows.sortedBy { recordedTodayByEntry[it.entryId] == true }
                    // 计数卡片独立成卡、sparkline 保持全宽，不并入两列网格。
                    items(rows, key = { "record-count-${it.entryId}" }) { row ->
                        val entry = row.entry
                        EntryNumberCard(
                            entry = entry,
                            events = entryConfig.eventsOf(entry.id),
                            recordedToday = recordedTodayByEntry[entry.id] == true,
                            today = today,
                            zone = zone,
                            shape = LargeShape,
                            onOpen = { onOpenEntry(entry.id) },
                            onRecord = { recordingEntryId = entry.id },
                            trailing = if (entry.inputMode == EntryInputMode.Step) {
                                {
                                    EntryStepCapsule(
                                        row = row,
                                        onClick = { onStepEntry(row) },
                                        onNegative = { onNegativeStep(row) },
                                        onCycleStep = { onCycleStep(row) },
                                    )
                                }
                            } else {
                                null
                            },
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
                        val ok = EntryCenter.record(action.entryId)
                        if (!ok) showToast(R.string.trend_record_full)
                    }
                } else {
                    scope.launch { EntryCenter.clearDay(action.entryId, today) }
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

    if (recordingEntry != null && recordingEntry.form != EntryForm.CHECK) {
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
