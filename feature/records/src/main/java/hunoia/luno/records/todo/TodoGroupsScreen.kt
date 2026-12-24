package hunoia.luno.records.todo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.TodoDefaultReminderMinuteOfDay
import hunoia.luno.config.model.records.TodoGroupMaxItems
import hunoia.luno.config.model.records.TodoGroupMaxOffsetDays
import hunoia.luno.config.model.records.TodoGroupMaxTemplates
import hunoia.luno.config.model.records.TodoGroupTemplate
import hunoia.luno.config.model.records.TodoGroupTemplateItem
import hunoia.luno.config.model.records.TodoPriority
import hunoia.luno.config.model.records.TodoRelativeReminder
import hunoia.luno.records.R
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.input.FocusWhenWindowReady
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditPageGuard
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

@Stable
private class TodoGroupsUiState {
    var draft by mutableStateOf<TodoGroupTemplate?>(null)
    var original by mutableStateOf<TodoGroupTemplate?>(null)
    var editingItemId by mutableStateOf<String?>(null)
    var editingItemDraft by mutableStateOf<TodoGroupTemplateItem?>(null)
    var confirmDeleteId by mutableStateOf<String?>(null)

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

private val GroupItemDialogMinHeight = 240.dp

/**
 * 待办组管理页（待办设置 → 待办组）：列表 + 就地编辑。
 *
 * - 列表：组名 / 条目数 / 周期摘要；上移 / 下移排序；点行进入编辑；新建按钮。
 * - 编辑：名称输入（LunoInputRow）、周期规则（复用 TodoRepeatEditor）、组内条目增删改 / 排序 / 上移下移；
 *   保存走 [TodoCenter.upsertGroupTemplate]，删除走 [TodoCenter.deleteGroupTemplate]（已生成的卡不受影响）。
 * - 新建 / 改周期后不在当下立即生成，等下一个周期日 00:00（模型层 decided）。
 */
@Composable
fun TodoGroupsScreen(onBack: () -> Unit) {
    val config by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val scope = rememberCoroutineScope()
    val ui = remember { TodoGroupsUiState() }
    val draft = ui.draft

    if (draft == null) {
        GroupsListPage(
            templates = config.groupTemplates,
            onBack = onBack,
            onNew = {
                val created = TodoGroupTemplate(createdAt = System.currentTimeMillis())
                ui.original = created
                ui.draft = created
            },
            onEdit = {
                ui.original = it
                ui.draft = it
            },
            onMove = { id, delta -> scope.launch { TodoCenter.moveGroupTemplate(id, delta) } },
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
            onBack = { ui.draft = null },
            onDraftChange = { ui.draft = it },
            onEditItem = { ui.editItem(it) },
            onSave = {
                scope.launch {
                    TodoCenter.upsertGroupTemplate(draft)
                    ui.draft = null
                }
            },
            onRequestDelete = { ui.confirmDeleteId = draft.id },
            dialogs = {
                ui.confirmDeleteId?.let { deleteId ->
                    ConfirmDialog(
                        title = stringResource(R.string.todo_group_delete_title),
                        text = stringResource(R.string.todo_group_delete_confirm, draft.name),
                        confirmLabel = stringResource(R.string.todo_delete),
                        destructive = true,
                        onDismissRequest = { ui.confirmDeleteId = null },
                        onConfirm = {
                            ui.confirmDeleteId = null
                            ui.draft = null
                            scope.launch { TodoCenter.deleteGroupTemplate(deleteId) }
                        },
                    )
                }
            },
        )
        ui.editingItemId?.let { itemId ->
            val editing = ui.editingItemDraft
            if (editing != null) {
                TodoGroupItemDialog(
                    item = editing,
                    isNew = itemId == NEW_ITEM_ID,
                    isFirst = draft.items.firstOrNull()?.id == itemId,
                    isLast = draft.items.lastOrNull()?.id == itemId,
                    onDismiss = { ui.closeItem() },
                    onSave = { saved ->
                        val items = if (itemId == NEW_ITEM_ID) {
                            (draft.items + saved).take(TodoGroupMaxItems)
                        } else {
                            draft.items.map { if (it.id == itemId) saved else it }
                        }
                        ui.draft = draft.copy(items = items)
                        ui.closeItem()
                    },
                    onMove = { delta ->
                        val index = draft.items.indexOfFirst { it.id == itemId }
                        val target = index + delta
                        if (index >= 0 && target in draft.items.indices) {
                            val next = draft.items.toMutableList()
                            val moving = next.removeAt(index)
                            next.add(target, moving)
                            ui.draft = draft.copy(items = next)
                        }
                    },
                    onDelete = {
                        ui.draft = draft.copy(items = draft.items.filterNot { it.id == itemId })
                        ui.closeItem()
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
) {
    LunoPage(
        title = stringResource(R.string.todo_groups_title),
        onBack = onBack,
        actions = {
            PressTextButton(onClick = onNew, enabled = templates.size < TodoGroupMaxTemplates) {
                Text(stringResource(R.string.todo_group_new))
            }
        },
    ) {
        list {
            if (templates.isEmpty()) {
                block(key = "groups-empty") {
                    EmptyState(
                        message = stringResource(R.string.todo_group_template_empty),
                        action = {
                            PressTextButton(onClick = onNew) {
                                Text(stringResource(R.string.todo_group_new))
                            }
                        },
                    )
                }
            } else {
                section(key = "group-templates") {
                    templates.forEachIndexed { index, template ->
                        row(
                            title = template.name,
                            subtitle = templateSubtitle(template),
                            onClick = { onEdit(template) },
                            key = "template-${template.id}",
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PressIconButton(
                                        onClick = { onMove(template.id, -1) },
                                        enabled = index > 0,
                                    ) {
                                        Icon(
                                            imageVector = LunoIcons.ArrowUpward.vector,
                                            contentDescription = stringResource(R.string.todo_group_move_up, template.name),
                                            modifier = Modifier.size(RowIconSize),
                                        )
                                    }
                                    PressIconButton(
                                        onClick = { onMove(template.id, 1) },
                                        enabled = index < templates.lastIndex,
                                    ) {
                                        Icon(
                                            imageVector = LunoIcons.ArrowDownward.vector,
                                            contentDescription = stringResource(R.string.todo_group_move_down, template.name),
                                            modifier = Modifier.size(RowIconSize),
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
}

@Composable
private fun GroupEditorPage(
    draft: TodoGroupTemplate,
    existing: Boolean,
    canSave: Boolean,
    dirty: Boolean,
    onBack: () -> Unit,
    onDraftChange: (TodoGroupTemplate) -> Unit,
    onEditItem: (TodoGroupTemplateItem?) -> Unit,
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
            PressTextButton(onClick = onSave, enabled = canSave) {
                Text(stringResource(R.string.todo_save))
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
            block(key = "group-repeat") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    Text(
                        text = stringResource(R.string.todo_group_repeat_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TodoRepeatEditor(
                        repeat = draft.repeat,
                        defaultDayOfMonth = todayDayOfMonth,
                        onSelect = { onDraftChange(draft.copy(repeat = it)) },
                    )
                }
            }
            section(
                title = stringResource(R.string.todo_group_items_title),
                subtitle = stringResource(R.string.todo_group_template_subtitle, draft.items.size),
                key = "group-items",
            ) {
                draft.items.forEachIndexed { index, item ->
                    row(
                        title = item.text.ifBlank { stringResource(R.string.todo_group_item_untitled) },
                        subtitle = itemSummary(item),
                        onClick = { onEditItem(item) },
                        key = "group-item-${item.id}",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PressIconButton(
                                    onClick = { moveDraftItem(draft, item.id, -1, onDraftChange) },
                                    enabled = index > 0,
                                ) {
                                    Icon(
                                        imageVector = LunoIcons.ArrowUpward.vector,
                                        contentDescription = stringResource(R.string.todo_group_move_up, item.text),
                                        modifier = Modifier.size(RowIconSize),
                                    )
                                }
                                PressIconButton(
                                    onClick = { moveDraftItem(draft, item.id, 1, onDraftChange) },
                                    enabled = index < draft.items.lastIndex,
                                ) {
                                    Icon(
                                        imageVector = LunoIcons.ArrowDownward.vector,
                                        contentDescription = stringResource(R.string.todo_group_move_down, item.text),
                                        modifier = Modifier.size(RowIconSize),
                                    )
                                }
                            }
                        },
                    )
                }
                actionRow(
                    title = stringResource(R.string.todo_group_item_add),
                    onClick = { if (draft.items.size < TodoGroupMaxItems) onEditItem(null) },
                    enabled = draft.items.size < TodoGroupMaxItems,
                    key = "group-item-add",
                )
            }
            if (existing) {
                block(key = "group-delete") {
                    PressTextButton(
                        onClick = onRequestDelete,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.todo_group_delete_title),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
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
private fun templateSubtitle(template: TodoGroupTemplate): String {
    val count = stringResource(R.string.todo_group_item_count, template.itemCount)
    val repeat = template.repeat?.let { todoRepeatLabel(it) }
    return if (repeat == null) count else "$count · $repeat"
}

@Composable
private fun itemSummary(item: TodoGroupTemplateItem): String {
    val parts = buildList {
        if (item.priority == TodoPriority.High) add(stringResource(R.string.todo_priority_high))
        item.dueOffsetDays?.let { add(stringResource(R.string.todo_group_due_offset_summary, it)) }
        item.reminder?.let { reminder ->
            add(
                stringResource(
                    R.string.todo_group_reminder_summary,
                    reminder.offsetDays,
                    reminder.hour(),
                    reminder.minute(),
                ),
            )
        }
    }
    return parts.joinToString(" · ").ifBlank { stringResource(R.string.todo_group_no_meta) }
}

private fun TodoRelativeReminder.hour(): Int = normalized().minuteOfDay / 60

private fun TodoRelativeReminder.minute(): Int = normalized().minuteOfDay % 60

/**
 * 单条子项编辑弹窗：文字、优先级、相对截止（第 N 天）、相对提醒（第 N 天 HH:mm）。
 * 不嵌套二级弹层（只有这一个）；上移 / 下移 / 删除入口也在这里，保存后才写回草稿。
 */
private data class GroupItemDraft(
    val text: String = "",
    val priority: TodoPriority = TodoPriority.Low,
    val dueOffsetText: String = "",
    val reminderDayText: String = "",
    val reminderTimeText: String = defaultReminderTimeText(),
) {
    companion object {
        fun from(item: TodoGroupTemplateItem): GroupItemDraft = GroupItemDraft(
            text = item.text,
            priority = item.priority,
            dueOffsetText = item.dueOffsetDays?.toString().orEmpty(),
            reminderDayText = item.reminder?.offsetDays?.toString().orEmpty(),
            reminderTimeText = item.reminder?.let {
                val safe = it.normalized()
                String.format(Locale.ROOT, "%02d:%02d", safe.hour(), safe.minute())
            } ?: defaultReminderTimeText(),
        )
    }
}

private fun defaultReminderTimeText(): String = String.format(
    Locale.ROOT,
    "%02d:%02d",
    TodoDefaultReminderMinuteOfDay / 60,
    TodoDefaultReminderMinuteOfDay % 60,
)

@Composable
private fun TodoGroupItemDialog(
    item: TodoGroupTemplateItem,
    isNew: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onDismiss: () -> Unit,
    onSave: (TodoGroupTemplateItem) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    var draft by remember(item.id) { mutableStateOf(GroupItemDraft.from(item)) }
    val trimmed = draft.text.trim()
    val validDue = draft.dueOffsetText.isBlank() ||
        draft.dueOffsetText.trim().toIntOrNull()?.let { it in 0..TodoGroupMaxOffsetDays } == true
    val validReminder = draft.reminderDayText.isBlank() ||
        draft.reminderDayText.trim().toIntOrNull()?.let { it in 0..TodoGroupMaxOffsetDays } == true
    val parsedMinute = parseReminderMinuteOrNull(draft.reminderTimeText)
    val validTime = draft.reminderDayText.isBlank() || parsedMinute != null
    val focusRequester = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val maxCardHeight =
        (LocalConfiguration.current.screenHeightDp.dp - PageGutter * 2)
            .coerceAtLeast(GroupItemDialogMinHeight)
    AnchoredDialog(
        onDismiss = onDismiss,
        imeAutoShow = true,
        cardModifier = Modifier
            .heightIn(max = maxCardHeight)
            .verticalScroll(scroll),
    ) { dismiss ->
        Text(
            text = stringResource(if (isNew) R.string.todo_group_item_add else R.string.todo_group_item_edit),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FocusWhenWindowReady(focusRequester)
        LunoDialogField(
            value = draft.text,
            onValueChange = { draft = draft.copy(text = it) },
            label = stringResource(R.string.todo_group_item_text_label),
            placeholder = stringResource(R.string.todo_text_hint),
            focusRequester = focusRequester,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
            PressFilterChip(
                selected = draft.priority == TodoPriority.Low,
                onClick = { draft = draft.copy(priority = TodoPriority.Low) },
                label = { Text(stringResource(R.string.todo_priority_low)) },
            )
            PressFilterChip(
                selected = draft.priority == TodoPriority.High,
                onClick = { draft = draft.copy(priority = TodoPriority.High) },
                label = { Text(stringResource(R.string.todo_priority_high)) },
            )
        }
        LunoDialogField(
            value = draft.dueOffsetText,
            onValueChange = { draft = draft.copy(dueOffsetText = it.filter(Char::isDigit).take(3)) },
            label = stringResource(R.string.todo_group_item_due_label),
            placeholder = stringResource(R.string.todo_group_offset_hint),
            isError = !validDue,
            focusRequester = focusRequester,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        LunoDialogField(
            value = draft.reminderDayText,
            onValueChange = { draft = draft.copy(reminderDayText = it.filter(Char::isDigit).take(3)) },
            label = stringResource(R.string.todo_group_item_reminder_day_label),
            placeholder = stringResource(R.string.todo_group_offset_hint),
            isError = !validReminder,
            focusRequester = focusRequester,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (draft.reminderDayText.isNotBlank()) {
            LunoDialogField(
                value = draft.reminderTimeText,
                onValueChange = { draft = draft.copy(reminderTimeText = it.take(5)) },
                label = stringResource(R.string.todo_group_item_reminder_time_label),
                placeholder = defaultReminderTimeText(),
                isError = !validTime,
                focusRequester = focusRequester,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            )
        }
        if (!isNew) {
            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                PressTextButton(onClick = { onMove(-1) }, enabled = !isFirst) {
                    Text(stringResource(R.string.todo_group_move_up_short))
                }
                PressTextButton(onClick = { onMove(1) }, enabled = !isLast) {
                    Text(stringResource(R.string.todo_group_move_down_short))
                }
                PressTextButton(
                    onClick = {
                        onDelete()
                        dismiss()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.todo_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                val reminder = draft.reminderDayText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.let { day ->
                    TodoRelativeReminder(
                        offsetDays = day.coerceIn(0, TodoGroupMaxOffsetDays),
                        minuteOfDay = parseReminderMinuteOrNull(draft.reminderTimeText) ?: TodoDefaultReminderMinuteOfDay,
                    )
                }
                onSave(
                    item.copy(
                        text = trimmed,
                        priority = draft.priority,
                        dueOffsetDays = draft.dueOffsetText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull(),
                        reminder = reminder,
                    ),
                )
                dismiss()
            },
            confirmLabel = stringResource(R.string.todo_save),
            confirmEnabled = trimmed.isNotEmpty() && validDue && validReminder && validTime,
        )
    }
}

private fun parseReminderMinuteOrNull(raw: String): Int? {
    val parts = raw.trim().split(":")
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}
