package hunoia.luno.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import hunoia.luno.records.record.EntryCheckTile
import hunoia.luno.records.record.EntryNoteCard
import hunoia.luno.records.record.EntryRecordDialog
import hunoia.luno.records.record.EntryStepCapsule
import hunoia.luno.records.record.EntryToday
import hunoia.luno.records.record.PendingEntryCheck
import hunoia.luno.records.record.groupEntriesToday
import hunoia.luno.records.record.toPendingCheck
import hunoia.luno.records.todo.TodoCard
import hunoia.luno.records.todo.TodoEditDialog
import hunoia.luno.records.todo.TodoGroupCard
import hunoia.luno.records.todo.TodoUnit
import hunoia.luno.records.todo.TodoUrgency
import hunoia.luno.records.todo.groupPendingUnits
import hunoia.luno.records.todo.rememberNow
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.rememberLunoUndoState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.SectionBadge
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.theme.CompletionBurstMillis
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

private const val CenterPreviewCount = 5

/** 记录页随记卡平铺的最近条目数（跨天，最新在上）。 */
private const val NoteRecentCount = 3

/** 完成动效兜底清理的余量：比动画多等一点，正常路径由 `onCelebrated` 先摘掉。 */
private const val CelebrateCleanupGraceMillis = 120L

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
    // 中心页的记录项：完成型完成后先播完成动效再收起（`celebratingEntryIds`），数量型 / 文本型恒显示。
    // 方卡网格只放打卡；随记走整行卡显示最近几条正文；计数项一律走整行曲线卡。
    // 打卡动效播放期间要把卡片保留在页面上，否则圆一消失粒子就看不到了。
    var celebratingEntryIds by remember { mutableStateOf(emptySet<String>()) }
    // 已发起写入的 entryId（写入在途期间拒绝重复点击；`record` 返回后移除）。
    val checkingEntryIds = remember { mutableStateOf(emptySet<String>()) }
    // 动效兜底清理：`EntryCheckDial` 播完会回调 onCelebrated，但卡片若在动画期间离开组合
    // （滚出视口 / 被 `take(CenterPreviewCount)` 挤出前 N）或 `done` 没翻转，回调不会来。
    // 宿主按完成时长自动摘掉这些 id，不让卡片永久留在 `checkRows` 里。
    LaunchedEffect(celebratingEntryIds) {
        celebratingEntryIds.forEach { id ->
            launch {
                delay(CompletionBurstMillis + CelebrateCleanupGraceMillis)
                celebratingEntryIds = celebratingEntryIds - id
            }
        }
    }
    val baseRows = remember(entryGroups) {
        (entryGroups.due + entryGroups.done + entryGroups.logged)
            .filter { row -> row.entry.form != EntryForm.COUNT }
    }
    val checkRows = remember(baseRows, celebratingEntryIds) {
        baseRows.filter { row ->
            row.form == EntryForm.CHECK &&
                (row.entry.form.centerVisible(row.settledToday) || row.entryId in celebratingEntryIds)
        }
    }
    val noteRows = remember(baseRows) {
        baseRows.filter { row -> row.form == EntryForm.NOTE && row.entry.form.centerVisible(row.settledToday) }
    }
    val countRows = remember(entryGroups) {
        (entryGroups.due + entryGroups.done + entryGroups.logged)
            .filter { row -> row.entry.form == EntryForm.COUNT }
    }
    val pendingGroups = remember(todoConfig.todos, now) {
        groupPendingUnits(todoConfig.todos, now)
    }
    val pendingUnits = remember(pendingGroups) {
        pendingGroups
            .filter { it.urgency == TodoUrgency.Overdue || it.urgency == TodoUrgency.Today }
            .flatMap { it.units }
    }
    val pendingTodos = remember(pendingUnits) { pendingUnits.flatMap { it.pendingTodos } }
    val overdueTodos = remember(pendingGroups) {
        pendingGroups.firstOrNull { it.urgency == TodoUrgency.Overdue }
            ?.units?.flatMap { it.pendingTodos }.orEmpty()
    }
    val previewTodoUnits = remember(pendingUnits) { pendingUnits.take(CenterPreviewCount) }
    val previewTodoGroups = remember(previewTodoUnits) { previewTodoUnits.filter { it.isGroup } }
    val previewSoloUnits = remember(previewTodoUnits) { previewTodoUnits.filterNot { it.isGroup } }
    val recordedTodayByEntry = remember(entryConfig, today) {
        entryConfig.entries.associate { entry ->
            entry.id to entryConfig.hasEventOn(entry.id, today)
        }
    }
    val activeEntries = remember(entryConfig) { entryConfig.entries.filterNot { it.archived } }
    // 摘要三环按语义拆：打卡完成率 / 待办完成率 / 今日有记录的数量型 + 文本型。
    val checkEntries = remember(activeEntries) {
        activeEntries.filter { it.form == EntryForm.CHECK }
    }
    val checkDone = remember(entryGroups, checkEntries) {
        val ids = checkEntries.map { it.id }.toSet()
        entryGroups.done.count { it.entryId in ids }
    }
    val checkTotal = checkEntries.size
    val valueEntries = remember(activeEntries) {
        activeEntries.filter { it.form != EntryForm.CHECK }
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

    fun toggleChild(todo: hunoia.luno.config.model.records.TodoItem) {
        if (todo.done) {
            scope.launch { TodoCenter.toggleTodo(todo.id, false) }
        } else {
            complete(todo)
        }
    }

    fun toggleGroup(unit: TodoUnit) {
        if (unit.allDone) {
            scope.launch { TodoCenter.setTodosDone(unit.todos.map { it.id }.toSet(), false) }
        } else {
            val runId = unit.runId ?: return
            scope.launch { TodoCenter.completeGroupRun(runId) }
        }
    }

    fun deleteChild(todo: hunoia.luno.config.model.records.TodoItem) {
        scope.launch { TodoCenter.deleteTodo(todo.id) }
    }

    fun deleteGroup(unit: TodoUnit) {
        val runId = unit.runId ?: return
        scope.launch { TodoCenter.deleteGroupRun(runId) }
    }

    val recordingEntry = recordingEntryId?.let { entryConfig.entryById(it) }
    val hasSummary = checkTotal > 0 || valueEntries.isNotEmpty() ||
        pendingTodos.isNotEmpty() || todoDoneToday > 0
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
                // 同一条记录项已有写入在途：忽略本次点击（连点第二次会因已达上限让 `record`
                // 返回 false，误弹满额提示并打断第一次点击的完成动效）。
                if (row.entryId in checkingEntryIds.value) return
                view.hapticTick()
                checkingEntryIds.value = checkingEntryIds.value + row.entryId
                // 这次点击会达标 → 保留卡片到完成动效播完再收起（不达标的部分进度不需要保留）。
                val willComplete = row.nextCount >= row.target
                if (willComplete) celebratingEntryIds = celebratingEntryIds + row.entryId
                scope.launch {
                    try {
                        val ok = EntryCenter.record(row.entryId)
                        if (!ok) {
                            celebratingEntryIds = celebratingEntryIds - row.entryId
                            showToast(R.string.trend_record_full)
                        }
                    } finally {
                        checkingEntryIds.value = checkingEntryIds.value - row.entryId
                    }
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
            val entry = EntryCenter.entryById(row.entryId) ?: return@launch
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
                if (checkRows.isNotEmpty() || noteRows.isNotEmpty()) {
                    item(key = "record_entries_header") {
                        // 统一记录项不再占一级 tab：整页入口恒在（回滑 / 全部完成时也能进完整列表）。
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, activeEntries.size)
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
                    // 随记常显：每条随记项一张整行卡，平铺最近 3 条正文（跨天，最新在上）。
                    if (noteRows.isNotEmpty()) {
                        item(key = "record_notes") {
                            Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
                                noteRows.forEach { row ->
                                    val recentEvents = remember(entryConfig, row.entryId) {
                                        entryConfig.eventsOf(row.entryId)
                                            .sortedByDescending { it.ts }
                                            .take(NoteRecentCount)
                                    }
                                    EntryNoteCard(
                                        row = row,
                                        recentEvents = recentEvents,
                                        onOpen = { onOpenEntry(row.entryId) },
                                        onNote = { recordingEntryId = row.entryId },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                    // 打卡仍走两列方卡网格（随记不再占方卡）。
                    if (checkRows.isNotEmpty()) {
                        item(key = "record_entries_grid") {
                            RecordTileGrid(
                                items = checkRows.take(CenterPreviewCount),
                                columns = gridColumns,
                                itemKey = { it.entryId },
                            ) { row, tileModifier ->
                                EntryCheckTile(
                                    row = row,
                                    onOpen = { onOpenEntry(row.entryId) },
                                    onCheck = { onCheckEntry(row) },
                                    celebrate = row.entryId in celebratingEntryIds,
                                    onCelebrated = { celebratingEntryIds = celebratingEntryIds - row.entryId },
                                    modifier = tileModifier.heightIn(min = RecordHabitTileMinHeight),
                                )
                            }
                        }
                    }
                }
                if (pendingUnits.isNotEmpty()) {
                    item(key = "record_todos_header") {
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, pendingUnits.size)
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
                    if (previewTodoGroups.isNotEmpty()) {
                        item(key = "record_todos_groups") {
                            Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
                                previewTodoGroups.forEach { unit ->
                                    TodoGroupCard(
                                        unit = unit,
                                        nowMillis = now,
                                        today = today,
                                        onToggleAll = { toggleGroup(unit) },
                                        onDeleteGroup = { deleteGroup(unit) },
                                        onToggleChild = { toggleChild(it) },
                                        onEditChild = { editingTodoId = it.id },
                                        onDeleteChild = { deleteChild(it) },
                                    )
                                }
                            }
                        }
                    }
                    if (previewSoloUnits.isNotEmpty()) {
                        item(key = "record_todos_grid") {
                            RecordTileGrid(
                                items = previewSoloUnits,
                                columns = gridColumns,
                                itemKey = { it.key },
                            ) { unit, tileModifier ->
                                val todo = unit.todos.first()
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

/** 记录中心撤销：完成 / 归档动作后的条内撤销状态（原先内联在 `RecordCenterScreen`）。 */

internal enum class CenterUndoKind { Complete, }

internal class CenterUndo(
    val text: String,
    val kind: CenterUndoKind,
    val onUndo: () -> Unit,
)
