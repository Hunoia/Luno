package hunoia.luno.records.todo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.TodoGroupMaxItems
import hunoia.luno.config.model.records.TodoGroupMaxOffsetDays
import hunoia.luno.config.model.records.TodoGroupMaxTemplates
import hunoia.luno.config.model.records.TodoGroupTemplate
import hunoia.luno.config.model.records.TodoGroupTemplateItem
import hunoia.luno.config.model.records.TodoPriority
import hunoia.luno.records.R
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.LunoDivider
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditPageGuard
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoExpandChevron
import hunoia.luno.ui.component.row.LunoExpandableContent
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.SegmentedGap
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Stable
private class TodoGroupsUiState {
    var draft by mutableStateOf<TodoGroupTemplate?>(null)
    var original by mutableStateOf<TodoGroupTemplate?>(null)
    var repeatExpanded by mutableStateOf(false)
    var editingItemId by mutableStateOf<String?>(null)
    var editingItemDraft by mutableStateOf<TodoGroupTemplateItem?>(null)
    var pendingDelete by mutableStateOf<TodoGroupTemplate?>(null)

    fun editItem(item: TodoGroupTemplateItem?) {
        editingItemId = item?.id ?: NEW_ITEM_ID
        editingItemDraft = item ?: TodoGroupTemplateItem(id = UUID.randomUUID().toString())
    }

    fun closeItem() {
        editingItemId = null
        editingItemDraft = null
    }
}

private const val NEW_ITEM_ID = "__new__"

/**
 * 待办组管理页（待办设置 → 待办组）：列表 + 就地编辑。
 *
 * - 列表：组名 / 条目数 / 周期摘要；尾部「更多」菜单提供上移 / 下移 / 删除；点行进入编辑。
 * - 编辑：名称输入（LunoInputRow）、可展开收起的周期设置行、
 *   组内条目增删改 / 排序（同样走「更多」菜单），条目编辑弹窗复用待办编辑弹窗骨架（相对日期）。
 * - 新建 / 改周期后不在当下立即生成，等下一个周期日 00:00（模型层 decided）。
 */
@Composable
fun TodoGroupsScreen(onBack: () -> Unit) {
    val config by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val scope = rememberCoroutineScope()
    val ui = remember { TodoGroupsUiState() }
    val draft = ui.draft
    val deleteDialog: @Composable () -> Unit = {
        ui.pendingDelete?.let { target ->
            ConfirmDialog(
                title = stringResource(R.string.todo_group_delete_title),
                text = stringResource(R.string.todo_group_delete_confirm, target.name),
                confirmLabel = stringResource(R.string.todo_delete),
                destructive = true,
                onDismissRequest = { ui.pendingDelete = null },
                onConfirm = {
                    ui.pendingDelete = null
                    if (ui.draft?.id == target.id) {
                        ui.draft = null
                        ui.repeatExpanded = false
                        ui.closeItem()
                    }
                    scope.launch { TodoCenter.deleteGroupTemplate(target.id) }
                },
            )
        }
    }

    if (draft == null) {
        GroupsListPage(
            templates = config.groupTemplates,
            onBack = onBack,
            onNew = {
                val created = TodoGroupTemplate(createdAt = System.currentTimeMillis())
                ui.original = created
                ui.draft = created
                ui.repeatExpanded = false
            },
            onEdit = {
                ui.original = it
                ui.draft = it
                ui.repeatExpanded = false
            },
            onMove = { id, delta -> scope.launch { TodoCenter.moveGroupTemplate(id, delta) } },
            onRequestDelete = { ui.pendingDelete = it },
            dialogs = deleteDialog,
        )
    } else {
        val existing = config.groupTemplates.any { it.id == draft.id }
        val canSave = draft.name.isNotBlank() &&
            draft.items.any { it.text.isNotBlank() } &&
            (existing || config.groupTemplates.size < TodoGroupMaxTemplates)
        GroupEditorPage(
            draft = draft,
            existing = existing,
            canSave = canSave,
            dirty = draft != ui.original,
            repeatExpanded = ui.repeatExpanded,
            onBack = {
                ui.draft = null
                ui.repeatExpanded = false
                ui.closeItem()
            },
            onToggleRepeat = { ui.repeatExpanded = !ui.repeatExpanded },
            onDraftChange = { ui.draft = it },
            onEditItem = { ui.editItem(it) },
            onMoveItem = { itemId, delta -> moveDraftItem(draft, itemId, delta) { ui.draft = it } },
            onDeleteItem = { itemId ->
                ui.draft = draft.copy(items = draft.items.filterNot { it.id == itemId })
            },
            onSave = {
                scope.launch {
                    TodoCenter.upsertGroupTemplate(draft)
                    ui.draft = null
                    ui.repeatExpanded = false
                    ui.closeItem()
                }
            },
            onRequestDelete = { ui.pendingDelete = draft },
            dialogs = deleteDialog,
        )
        ui.editingItemId?.let { itemId ->
            val editing = ui.editingItemDraft
            if (editing != null) {
                TodoGroupItemDialog(
                    item = editing,
                    onDismiss = { ui.closeItem() },
                    onSave = { saved ->
                        val current = ui.draft
                        if (current != null) {
                            val items = if (itemId == NEW_ITEM_ID) {
                                if (current.items.size >= TodoGroupMaxItems) {
                                    current.items
                                } else {
                                    current.items + saved
                                }
                            } else {
                                current.items.map { if (it.id == itemId) saved else it }
                            }
                            ui.draft = current.copy(items = items)
                            ui.closeItem()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun GroupsListPage(
    templates: List<TodoGroupTemplate>,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onEdit: (TodoGroupTemplate) -> Unit,
    onMove: (String, Int) -> Unit,
    onRequestDelete: (TodoGroupTemplate) -> Unit,
    dialogs: @Composable () -> Unit,
) {
    LunoPage(
        title = stringResource(R.string.todo_groups_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = onNew,
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(R.string.todo_group_new),
                    enabled = templates.size < TodoGroupMaxTemplates,
                )
            }
        },
        dialogs = dialogs,
    ) {
        list {
            if (templates.isEmpty()) {
                block(key = "groups-empty") {
                    EmptyState(message = stringResource(R.string.todo_group_template_empty))
                }
            } else {
                section(key = "group-templates") {
                    templates.forEachIndexed { index, template ->
                        val menuState = rememberLunoMenuState()
                        row(
                            title = template.name,
                            subtitle = todoGroupTemplateSubtitle(template),
                            onClick = { onEdit(template) },
                            key = "template-${template.id}",
                            trailing = {
                                LunoMenuIconButton(
                                    state = menuState,
                                    icon = LunoIcons.MoreVert,
                                    contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LunoDropdownMenu(state = menuState) {
                                    LunoDropdownMenuItem(
                                        text = stringResource(R.string.todo_group_move_up_short),
                                        leadingIcon = { Icon(LunoIcons.ArrowUpward.vector, contentDescription = null) },
                                        enabled = index > 0,
                                        onClick = { onMove(template.id, -1) },
                                    )
                                    LunoDropdownMenuItem(
                                        text = stringResource(R.string.todo_group_move_down_short),
                                        leadingIcon = { Icon(LunoIcons.ArrowDownward.vector, contentDescription = null) },
                                        enabled = index < templates.lastIndex,
                                        onClick = { onMove(template.id, 1) },
                                    )
                                    LunoDropdownMenuItem(
                                        text = stringResource(R.string.todo_delete),
                                        leadingIcon = { Icon(LunoIcons.Delete.vector, contentDescription = null) },
                                        isError = true,
                                        onClick = { onRequestDelete(template) },
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupEditorPage(
    draft: TodoGroupTemplate,
    existing: Boolean,
    canSave: Boolean,
    dirty: Boolean,
    repeatExpanded: Boolean,
    onBack: () -> Unit,
    onToggleRepeat: () -> Unit,
    onDraftChange: (TodoGroupTemplate) -> Unit,
    onEditItem: (TodoGroupTemplateItem?) -> Unit,
    onMoveItem: (String, Int) -> Unit,
    onDeleteItem: (String) -> Unit,
    onSave: () -> Unit,
    onRequestDelete: () -> Unit,
    dialogs: @Composable () -> Unit,
) {
    val todayDayOfMonth = remember { LocalDate.now(ZoneId.systemDefault()).dayOfMonth }
    val editGuard = rememberEditPageGuard(dirty = dirty, onBack = onBack)
    LunoPage(
        title = stringResource(if (existing) R.string.todo_group_editor_title else R.string.todo_group_new),
        onBack = editGuard.guardedBack,
        actions = {
            if (existing) {
                PressIconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = LunoIcons.Delete.vector,
                        contentDescription = stringResource(R.string.todo_group_delete_title),
                    )
                }
            }
        },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = onSave,
                    icon = LunoIcons.Save,
                    contentDescription = stringResource(R.string.todo_save),
                    enabled = canSave,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
        dialogs = {
            dialogs()
            EditDiscardDialog(editGuard)
        },
    ) {
        list {
            block(key = "group-name") {
                LunoInputRow(
                    label = stringResource(R.string.todo_group_name_label),
                    value = draft.name,
                    onValueChange = { onDraftChange(draft.copy(name = it)) },
                    placeholder = stringResource(R.string.todo_group_name_placeholder),
                )
            }
            section(key = "group-repeat") {
                item(key = "repeat-row") { shape ->
                    LunoGroupItem(shape = shape) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressClickable(onClick = onToggleRepeat)
                                    .padding(
                                        horizontal = CardContentHorizontalPadding,
                                        vertical = ListItemVerticalPadding,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(SegmentedGap),
                                ) {
                                    Text(
                                        text = stringResource(R.string.todo_group_repeat_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = draft.repeat?.let { todoRepeatLabel(it) }
                                            ?: stringResource(R.string.todo_repeat_none),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(CardInnerSpacing))
                                LunoExpandChevron(
                                    expanded = repeatExpanded,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    size = CompactControlIconSize,
                                )
                            }
                            LunoExpandableContent(expanded = repeatExpanded) {
                                LunoDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = CardContentHorizontalPadding,
                                            vertical = ListItemVerticalPadding,
                                        ),
                                ) {
                                    TodoRepeatEditor(
                                        repeat = draft.repeat,
                                        defaultDayOfMonth = todayDayOfMonth,
                                        onSelect = { onDraftChange(draft.copy(repeat = it)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            section(
                title = stringResource(R.string.todo_group_items_title),
                subtitle = stringResource(R.string.todo_group_item_count, draft.items.size),
                key = "group-items",
            ) {
                draft.items.forEachIndexed { index, item ->
                    val menuState = rememberLunoMenuState()
                    row(
                        title = item.text.ifBlank { stringResource(R.string.todo_group_item_untitled) },
                        subtitle = itemSummary(item),
                        onClick = { onEditItem(item) },
                        key = "group-item-${item.id}",
                        trailing = {
                            LunoMenuIconButton(
                                state = menuState,
                                icon = LunoIcons.MoreVert,
                                contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LunoDropdownMenu(state = menuState) {
                                LunoDropdownMenuItem(
                                    text = stringResource(R.string.todo_group_move_up_short),
                                    leadingIcon = { Icon(LunoIcons.ArrowUpward.vector, contentDescription = null) },
                                    enabled = index > 0,
                                    onClick = { onMoveItem(item.id, -1) },
                                )
                                LunoDropdownMenuItem(
                                    text = stringResource(R.string.todo_group_move_down_short),
                                    leadingIcon = { Icon(LunoIcons.ArrowDownward.vector, contentDescription = null) },
                                    enabled = index < draft.items.lastIndex,
                                    onClick = { onMoveItem(item.id, 1) },
                                )
                                LunoDropdownMenuItem(
                                    text = stringResource(R.string.todo_delete),
                                    leadingIcon = { Icon(LunoIcons.Delete.vector, contentDescription = null) },
                                    isError = true,
                                    onClick = { onDeleteItem(item.id) },
                                )
                            }
                        },
                    )
                }
                actionRow(
                    title = stringResource(R.string.todo_group_item_add),
                    onClick = { onEditItem(null) },
                    subtitle = if (draft.items.size >= TodoGroupMaxItems) {
                        stringResource(R.string.todo_group_item_limit)
                    } else {
                        ""
                    },
                    icon = LunoIcons.Add,
                    enabled = draft.items.size < TodoGroupMaxItems,
                    key = "group-item-add",
                )
            }
        }
    }
}

private fun moveDraftItem(
    draft: TodoGroupTemplate,
    itemId: String,
    delta: Int,
    onDraftChange: (TodoGroupTemplate) -> Unit,
) {
    val index = draft.items.indexOfFirst { it.id == itemId }
    val target = index + delta
    if (index < 0 || target !in draft.items.indices) return
    val next = draft.items.toMutableList()
    val moving = next.removeAt(index)
    next.add(target, moving)
    onDraftChange(draft.copy(items = next))
}

@Composable
internal fun todoGroupTemplateSubtitle(template: TodoGroupTemplate): String {
    val count = stringResource(R.string.todo_group_item_count, template.itemCount)
    val repeat = template.repeat?.let { todoRepeatLabel(it) }
    return if (repeat == null) count else "$count · $repeat"
}

@Composable
private fun itemSummary(item: TodoGroupTemplateItem): String {
    val parts = buildList {
        if (item.priority == TodoPriority.High) add(stringResource(R.string.todo_priority_high))
        item.dueOffsetDays?.let {
            add(stringResource(R.string.todo_group_day_offset, it.coerceIn(0, TodoGroupMaxOffsetDays)))
        }
        item.reminder?.let { reminder ->
            val safe = reminder.normalized()
            add(
                stringResource(
                    R.string.todo_group_reminder_summary,
                    safe.offsetDays,
                    safe.minuteOfDay / 60,
                    safe.minuteOfDay % 60,
                ),
            )
        }
    }
    return parts.joinToString(" · ")
}
