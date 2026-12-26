package hunoia.luno.records.todo

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoQuadrant
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.records.R
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.rememberLunoUndoState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.segmentedShape
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 代办执行面：主页「代办」tab 嵌入用。
 *
 * 共享主页外壳的顶栏（右上齿轮 = 待办设置页），没有自己的顶栏 / 返回键 / FAB；
 * 新建入口是底栏的功能球，空态里的按钮走 [onNewTodo]。
 * 数据源 [TodoCenter.todoConfig]；切换 / 增删改走 domain 门面（配置写入，不走 Action）。
 *
 * 版式（页面自有，见 ui-guidelines §4.1 例外记录）：
 * - 顶部一行进度摘要 + 进度线（无卡片），视图切换与「添加待办组」是页头右端的图标按钮；
 * - 列表：未完成按紧迫度分区（已过期 → 今天 → 即将 → 其他），只有一个分区时不画分区头；
 *   待办组实例聚成一张组卡（按卡内最紧迫未完成子项参与分区 / 矩阵），其余仍是普通单卡；
 * - 矩阵：2×2 象限摘要格，点象限 = 给同一份列表按象限筛选（不是另起一页）；
 * - 每行一张独立卡，第二行合并显示截止日 / 优先级 / 提醒；
 * - 已完成组默认收起，点标题区展开 / 收起子项；已完成单条点行可原地展开全文（不改文案）；
 *   矩阵下用「已完成 N ›」回列表看。
 *
 * 完成 / 撤销完成即时生效（不再弹确认层）——这是待办页与桌面部件 / 面板内置待办
 * 「先确认」口径的**有意分叉**，记录见 ui-guidelines §4.1 例外条目。
 *
 * [bottomContentPadding] / [undoBarBottomInset] 由宿主按停靠栏几何传入：
 * 页面内容画在 Scaffold body 里，底栏是叠在上面的兄弟节点，不抬高就会压住撤销条。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodoListContent(
    addRequest: Int,
    onAddRequestHandled: () -> Unit,
    modifier: Modifier = Modifier,
    onNewTodo: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = ListItemVerticalPadding,
) {
    val config by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val scope = rememberCoroutineScope()
    // 分钟级时钟：跨天 / 提醒到点后紧迫度与提醒文案要自己刷新，不能等下一次无关重组。
    val now = rememberNow()
    val today = remember(now) { epochDayOf(now) }
    val groups = remember(config.todos, now) {
        groupPendingUnits(config.todos, now)
    }
    val pendingUnits = remember(groups) { groups.flatMap { it.units } }
    val pendingTodos = remember(pendingUnits) { pendingUnits.flatMap { it.pendingTodos } }
    val pendingCount = pendingTodos.size
    val overdueCount = remember(pendingTodos, now) {
        pendingTodos.count { it.urgency(now) == TodoUrgency.Overdue }
    }
    val sectionHeadersVisible = showUnitSectionHeaders(groups)
    // 象限投影只算一次（纯函数在 TodoGrouping），列表与矩阵读同一份卡投影。
    val quadrantGroups = remember(pendingUnits, today) { quadrantTodoUnits(pendingUnits, today) }
    // 完成区：整卡完成的组卡 + 已完成单条，按完成时刻倒序。
    val doneUnits = remember(config.todos) { doneTodoUnits(config.todos) }
    val doneCount = remember(config.todos) { config.todos.count { it.done } }

    var creating by remember { mutableStateOf(false) }
    var addingGroup by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    // 已完成区一次只展开一条（单条展开全文 / 组卡展开子项），点行或组标题切换。
    var expandedDoneKey by rememberSaveable { mutableStateOf<String?>(null) }
    // 列表 / 矩阵：页头切换，属于页面 UI 偏好，随页面 saveable 保存。
    var view by rememberSaveable { mutableStateOf(TodoView.List) }
    // 矩阵里选中的象限；null = 只看摘要格。切换回列表时清空。
    var selectedQuadrant by rememberSaveable { mutableStateOf<TodoQuadrant?>(null) }
    // 待撤销的动作：完成 / 删除即时生效后弹出撤销条，4s 自动消失；同一时刻一条。
    val undo = rememberLunoUndoState<TodoUndo>()

    // 顶层读一次：让 view / 象限变化触发整页重组（重建 LazyColumn 的 item provider）。
    val currentView = view
    val currentQuadrant = selectedQuadrant

    fun complete(todo: TodoItem) {
        scope.launch {
            TodoCenter.toggleTodo(todo.id, true)
            undo.offer(
                TodoUndo(text = todo.text, kind = TodoUndoKind.Complete) {
                    scope.launch { TodoCenter.toggleTodo(todo.id, false) }
                },
            )
        }
    }

    fun delete(todo: TodoItem) {
        scope.launch {
            // 记下删除时的下标，撤销时按原位插回（而不是追加到列表末尾）。
            val index = TodoCenter.deleteTodo(todo.id)
            undo.offer(
                TodoUndo(text = todo.text, kind = TodoUndoKind.Delete) {
                    scope.launch { TodoCenter.insertTodo(todo, index.coerceAtLeast(0)) }
                },
            )
        }
    }

    fun completeGroup(unit: TodoUnit) {
        val runId = unit.runId ?: return
        val title = unit.title?.takeIf { it.isNotBlank() } ?: ""
        scope.launch {
            val completedIds = TodoCenter.completeGroupRun(runId)
            if (completedIds.isNotEmpty()) {
                undo.offer(
                    TodoUndo(text = title, kind = TodoUndoKind.GroupComplete) {
                        scope.launch { TodoCenter.setTodosDone(completedIds.toSet(), false) }
                    },
                )
            }
        }
    }

    fun deleteGroup(unit: TodoUnit) {
        val runId = unit.runId ?: return
        scope.launch {
            val removal = TodoCenter.deleteGroupRun(runId)
            if (removal.items.isNotEmpty()) {
                undo.offer(
                    TodoUndo(
                        text = unit.title?.takeIf { it.isNotBlank() } ?: "",
                        kind = TodoUndoKind.GroupDelete,
                    ) {
                        scope.launch { TodoCenter.insertTodos(removal.items, removal.index.coerceAtLeast(0)) }
                    },
                )
            }
        }
    }

    fun toggleGroupAll(unit: TodoUnit) {
        if (unit.allDone) {
            scope.launch { TodoCenter.setTodosDone(unit.todos.map { it.id }.toSet(), false) }
        } else {
            completeGroup(unit)
        }
    }

    // 点勾：完成（即时 + 撤销条）；撤销完成也即时（再点一次即可重做，无需撤销条）。
    fun onToggle(todo: TodoItem) {
        if (todo.done) {
            scope.launch { TodoCenter.toggleTodo(todo.id, false) }
        } else {
            complete(todo)
        }
    }

    // 功能球的「添加」：调用方把请求数 +1，这里消费一次后归零，避免重进 tab 又弹窗。
    LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            creating = true
            onAddRequestHandled()
        }
    }

    // 待办部件的「标题 → 列表页」或「某条 → 编辑」请求：进入列表页后消费一次。
    // todoId 为空 = 只进列表页（不自动开弹窗）；非空 = 再打开该条编辑。
    val pendingOpen by TodoListRequests.open.collectAsStateWithLifecycle()
    LaunchedEffect(pendingOpen) {
        val open = pendingOpen ?: return@LaunchedEffect
        TodoListRequests.consume()
        val todoId = open.todoId ?: return@LaunchedEffect
        // 从持久层读最新配置（collectAsState 初始为空，find 会落空 → 误判新建）。
        val target = TodoCenter.getTodoConfig().todoById(todoId)
        if (target != null) editingId = target.id
    }

    Box(modifier = modifier.fillMaxSize()) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentSpacing = CardInnerSpacing,
            bottomContentPadding = bottomContentPadding,
        ) {
            lazy {
                if (config.todos.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            message = stringResource(R.string.todo_empty),
                            action = {
                                Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                                    PressTextButton(onClick = onNewTodo) {
                                        Text(stringResource(R.string.todo_add))
                                    }
                                    if (config.groupTemplates.isNotEmpty()) {
                                        PressTextButton(onClick = { addingGroup = true }) {
                                            Text(stringResource(R.string.todo_group_add))
                                        }
                                    }
                                }
                            },
                        )
                    }
                } else {
                    item(key = "header") {
                        TodoProgressHeader(
                            pending = pendingCount,
                            done = doneCount,
                            overdue = overdueCount,
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (config.groupTemplates.isNotEmpty()) {
                                        PressIconButton(onClick = { addingGroup = true }) {
                                            Icon(
                                                imageVector = LunoIcons.PlaylistAdd.vector,
                                                contentDescription = stringResource(R.string.todo_group_add),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(RowIconSize),
                                            )
                                        }
                                    }
                                    TodoViewSwitch(
                                        view = currentView,
                                        onSelect = {
                                            view = it
                                            if (it == TodoView.List) selectedQuadrant = null
                                        },
                                    )
                                }
                            },
                        )
                    }
                    when (currentView) {
                        TodoView.List -> {
                            groups.forEach { group ->
                                if (sectionHeadersVisible) {
                                    stickyHeader(key = "section_${group.urgency}") {
                                        TodoSectionHeader(
                                            title = urgencyTitle(group.urgency),
                                            count = group.units.size,
                                            error = group.urgency == TodoUrgency.Overdue,
                                        )
                                    }
                                }
                                items(group.units, key = { "pending_${it.key}" }) { unit ->
                                    if (unit.isGroup) {
                                        TodoGroupCard(
                                            unit = unit,
                                            nowMillis = now,
                                            today = today,
                                            onToggleAll = { toggleGroupAll(unit) },
                                            onDeleteGroup = { deleteGroup(unit) },
                                            onToggleChild = { onToggle(it) },
                                            onEditChild = { editingId = it.id },
                                            onDeleteChild = { delete(it) },
                                            modifier = Modifier.animateItem(),
                                        )
                                    } else {
                                        val todo = unit.todos.first()
                                        TodoCard(
                                            todo = todo,
                                            nowMillis = now,
                                            today = today,
                                            onToggle = { onToggle(todo) },
                                            onEdit = { editingId = todo.id },
                                            onComplete = { complete(todo) },
                                            onDelete = { delete(todo) },
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                            }
                            if (doneUnits.isNotEmpty()) {
                                item(key = "done_header") {
                                    TodoSectionHeader(
                                        title = stringResource(R.string.todo_group_done_plain),
                                        count = doneCount,
                                    )
                                }
                                items(doneUnits, key = { "done_${it.key}" }) { unit ->
                                    if (unit.isGroup) {
                                        TodoGroupCard(
                                            unit = unit,
                                            nowMillis = now,
                                            today = today,
                                            onToggleAll = { toggleGroupAll(unit) },
                                            onDeleteGroup = { deleteGroup(unit) },
                                            onToggleChild = { onToggle(it) },
                                            onEditChild = { editingId = it.id },
                                            onDeleteChild = { delete(it) },
                                            expanded = expandedDoneKey == unit.key,
                                            onToggleExpanded = {
                                                expandedDoneKey = if (expandedDoneKey == unit.key) null else unit.key
                                            },
                                            modifier = Modifier.animateItem(),
                                        )
                                    } else {
                                        val todo = unit.todos.first()
                                        TodoCard(
                                            todo = todo,
                                            nowMillis = now,
                                            today = today,
                                            onToggle = { onToggle(todo) },
                                            onDelete = { delete(todo) },
                                            expanded = expandedDoneKey == todo.id,
                                            onToggleExpanded = {
                                                expandedDoneKey = if (expandedDoneKey == todo.id) null else todo.id
                                            },
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                            }
                        }

                        TodoView.Matrix -> {
                            item(key = "quadrant_grid") {
                                QuadrantGrid(
                                    grouped = quadrantGroups,
                                    selected = currentQuadrant,
                                    onOpen = { quadrant ->
                                        selectedQuadrant = if (selectedQuadrant == quadrant) null else quadrant
                                    },
                                )
                            }
                            if (currentQuadrant != null) {
                                val shown = quadrantGroups[currentQuadrant].orEmpty()
                                item(key = "quadrant_filter") {
                                    QuadrantFilterHeader(
                                        quadrant = currentQuadrant,
                                        count = shown.size,
                                        onClear = { selectedQuadrant = null },
                                    )
                                }
                                if (shown.isEmpty()) {
                                    item(key = "quadrant_empty") {
                                        EmptyState(message = stringResource(R.string.todo_quadrant_empty))
                                    }
                                } else {
                                    items(shown, key = { "quadrant_${it.key}" }) { unit ->
                                        if (unit.isGroup) {
                                            TodoGroupCard(
                                                unit = unit,
                                                nowMillis = now,
                                                today = today,
                                                onToggleAll = { toggleGroupAll(unit) },
                                                onDeleteGroup = { deleteGroup(unit) },
                                                onToggleChild = { onToggle(it) },
                                                onEditChild = { editingId = it.id },
                                                onDeleteChild = { delete(it) },
                                                modifier = Modifier.animateItem(),
                                            )
                                        } else {
                                            val todo = unit.todos.first()
                                            TodoCard(
                                                todo = todo,
                                                nowMillis = now,
                                                today = today,
                                                onToggle = { onToggle(todo) },
                                                onEdit = { editingId = todo.id },
                                                onComplete = { complete(todo) },
                                                onDelete = { delete(todo) },
                                                modifier = Modifier.animateItem(),
                                            )
                                        }
                                    }
                                }
                            }
                            if (doneUnits.isNotEmpty()) {
                                item(key = "done_jump") {
                                    TodoDoneJump(
                                        doneCount = doneCount,
                                        onOpen = {
                                            selectedQuadrant = null
                                            view = TodoView.List
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 撤销条浮在停靠栏上方（底部 inset 由宿主给），不占列表布局。
        LunoUndoHost(
            state = undo,
            actionLabel = stringResource(R.string.todo_undo_action),
            message = { action ->
                stringResource(
                    when (action.kind) {
                        TodoUndoKind.Complete -> R.string.todo_undo_complete
                        TodoUndoKind.Delete -> R.string.todo_undo_delete
                        TodoUndoKind.GroupComplete -> R.string.todo_undo_group_complete
                        TodoUndoKind.GroupDelete -> R.string.todo_undo_group_delete
                        TodoUndoKind.GroupAdd -> R.string.todo_undo_group_add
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

    if (creating) {
        TodoEditDialog(
            todoId = null,
            onDismiss = { creating = false },
        )
    }
    editingId?.let { id ->
        TodoEditDialog(
            todoId = id,
            onDismiss = { editingId = null },
        )
    }
    if (addingGroup) {
        LunoSheet(
            onDismissRequest = { addingGroup = false },
            title = stringResource(R.string.todo_group_add_title),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = SheetContentTopPadding, bottom = PageGutter),
            ) {
                val templates = config.groupTemplates
                templates.forEachIndexed { index, template ->
                    LunoSettingsRow(
                        title = template.name,
                        subtitle = todoGroupTemplateSubtitle(template),
                        icon = LunoIcons.Checklist,
                        shape = segmentedShape(index, templates.size),
                        onClick = {
                            addingGroup = false
                            scope.launch {
                                val runId = TodoCenter.addTodoGroup(template.id)
                                if (runId != null) {
                                    undo.offer(
                                        TodoUndo(text = template.name, kind = TodoUndoKind.GroupAdd) {
                                            scope.launch { TodoCenter.deleteGroupRun(runId) }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 待撤销动作的文案类型：完成 / 删除。文案在渲染时用 `stringResource` 取，避免持有 context。 */
private enum class TodoUndoKind { Complete, Delete, GroupComplete, GroupDelete, GroupAdd }

/** 待撤销的动作：待办文案 + 动作类型 + 恢复回调（完成 → 恢复未完成；删除 → 重新加入）。 */
private class TodoUndo(
    val text: String,
    val kind: TodoUndoKind,
    val onUndo: () -> Unit,
)

/** 分区头文案（按紧迫度）；无提醒归到「其他」，不叫「未完成」（整页都是未完成）。 */
@Composable
private fun urgencyTitle(urgency: TodoUrgency): String = when (urgency) {
    TodoUrgency.Overdue -> stringResource(R.string.todo_group_overdue)
    TodoUrgency.Today -> stringResource(R.string.todo_group_today)
    TodoUrgency.Upcoming -> stringResource(R.string.todo_group_upcoming)
    TodoUrgency.NoReminder -> stringResource(R.string.todo_group_other)
}

/**
 * 当前时刻（分钟对齐）：`System.currentTimeMillis()` 不是 State，直接读会让
 * 跨天 / 提醒到点后的分组与文案停在上一次重组。
 */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val toNextMinute = MinuteMillis - (System.currentTimeMillis() % MinuteMillis)
            delay(toNextMinute.coerceAtLeast(1_000L))
            now = System.currentTimeMillis()
        }
    }
    return now
}

private const val MinuteMillis = 60_000L
