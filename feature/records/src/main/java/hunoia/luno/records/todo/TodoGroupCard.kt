package hunoia.luno.records.todo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.records.R
import hunoia.luno.ui.component.LunoDivider
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoExpandChevron
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.trackSurfaceColor

/** 组卡标题兜底（模板名为空 / 旧数据）时显示的文案。 */
@Composable
internal fun todoGroupFallbackTitle(): String = stringResource(R.string.todo_group_default_title)

/**
 * 待办组卡：一张卡包一组子待办。
 *
 * - 卡头是紧凑的着色标题条（比子项行矮、标题更小、track 底），与子项列表明确区分：
 *   整组完成 / 恢复勾选（[TodoCheckToggle]）+ 组名快照 + 进度胶囊 + 「更多」菜单删除整组；
 *   已完成卡可点标题区展开 / 收起子项（与普通已完成行一致）。
 * - 子项：独立勾选完成；未完成子项点按可编辑；左滑删除（与普通待办卡同款手势），完成项留在卡内划线。
 * - 卡内全部完成后整张卡进「已完成」区（由列表页投影决定，不在卡内判断）。
 */
@Composable
internal fun TodoGroupCard(
    unit: TodoUnit,
    nowMillis: Long,
    today: Long,
    onToggleAll: () -> Unit,
    onDeleteGroup: () -> Unit,
    onToggleChild: (TodoItem) -> Unit,
    onEditChild: (TodoItem) -> Unit,
    onDeleteChild: (TodoItem) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    onToggleExpanded: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val title = unit.title?.takeIf { it.isNotBlank() } ?: todoGroupFallbackTitle()
    val total = unit.todos.size
    val done = unit.todos.count { it.done }
    val menuState = rememberLunoMenuState()
    val expandLabel = if (onToggleExpanded != null) {
        stringResource(if (expanded) R.string.todo_group_collapse else R.string.todo_group_expand)
    } else {
        null
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LargeShape,
        color = cardSurfaceColor(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = trackSurfaceColor(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = TileInnerPadding,
                            end = CardContentHorizontalPadding,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TodoCheckToggle(
                        done = unit.allDone,
                        text = title,
                        onToggle = onToggleAll,
                    )
                    Spacer(Modifier.width(CardInnerSpacing))
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = MinInteractiveSize)
                            .then(
                                if (onToggleExpanded != null) {
                                    Modifier.pressClickable(onClickLabel = expandLabel, onClick = onToggleExpanded)
                                } else {
                                    Modifier
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (unit.allDone) scheme.onSurfaceVariant else scheme.onSurface,
                            textDecoration = if (unit.allDone) TextDecoration.LineThrough else null,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(CardInnerSpacing))
                        TodoMetaChip(
                            text = stringResource(R.string.todo_group_progress_short, done, total),
                            container = cardSurfaceColor(),
                            content = scheme.onSurfaceVariant,
                        )
                        if (onToggleExpanded != null) {
                            Spacer(Modifier.width(SegmentedGap))
                            LunoExpandChevron(
                                expanded = expanded,
                                tint = scheme.onSurfaceVariant,
                                size = CompactControlIconSize,
                            )
                        }
                    }
                    LunoMenuIconButton(
                        state = menuState,
                        icon = LunoIcons.MoreVert,
                        contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                        tint = scheme.onSurfaceVariant,
                    )
                    LunoDropdownMenu(state = menuState) {
                        LunoDropdownMenuItem(
                            text = stringResource(R.string.todo_group_delete_title),
                            leadingIcon = { Icon(LunoIcons.Delete.vector, contentDescription = null) },
                            isError = true,
                            onClick = onDeleteGroup,
                        )
                    }
                }
            }
            if (!unit.allDone || expanded) {
                unit.todos.forEach { child ->
                    LunoDivider()
                    key(child.id) {
                        SwipeableGroupChildRow(
                            todo = child,
                            nowMillis = nowMillis,
                            today = today,
                            onToggle = { onToggleChild(child) },
                            onComplete = if (child.done) {
                                null
                            } else {
                                { onToggleChild(child) }
                            },
                            onEdit = { onEditChild(child) },
                            onDelete = { onDeleteChild(child) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeableGroupChildRow(
    todo: TodoItem,
    nowMillis: Long,
    today: Long,
    onToggle: () -> Unit,
    onComplete: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { total -> total * TodoSwipeThresholdFraction },
    )
    val initialSettled by remember(todo.id) { mutableStateOf(state.settledValue) }
    var dismissedCount by remember(todo.id) { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        if (state.settledValue != SwipeToDismissBoxValue.Settled) state.reset()
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = onComplete != null,
        enableDismissFromEndToStart = true,
        onDismiss = { direction ->
            val spurious = initialSettled != SwipeToDismissBoxValue.Settled && dismissedCount++ == 0
            if (!spurious) {
                when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> onComplete?.let {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        it()
                    }

                    SwipeToDismissBoxValue.EndToStart -> {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDelete()
                    }

                    SwipeToDismissBoxValue.Settled -> Unit
                }
            }
        },
        backgroundContent = { SwipeBackdrop(state) },
    ) {
        TodoGroupChildRowBody(
            todo = todo,
            nowMillis = nowMillis,
            today = today,
            onToggle = onToggle,
            onEdit = onEdit,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun TodoGroupChildRowBody(
    todo: TodoItem,
    nowMillis: Long,
    today: Long,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val editLabel = stringResource(R.string.todo_group_edit_item, todo.text)
    val completeLabel = stringResource(R.string.todo_action_complete)
    val uncompleteLabel = stringResource(R.string.todo_action_uncomplete)
    val deleteLabel = stringResource(R.string.todo_delete)
    val actions = buildList {
        if (todo.done) {
            add(
                CustomAccessibilityAction(uncompleteLabel) {
                    onToggle()
                    true
                },
            )
        } else {
            add(
                CustomAccessibilityAction(completeLabel) {
                    onToggle()
                    true
                },
            )
        }
        add(
            CustomAccessibilityAction(deleteLabel) {
                onDelete()
                true
            },
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinInteractiveSize)
            .padding(
                start = TileInnerPadding,
                end = CardContentHorizontalPadding,
                top = TileInnerPadding,
                bottom = TileInnerPadding,
            )
            .semantics { customActions = actions },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TodoCheckToggle(
            done = todo.done,
            text = todo.text,
            onToggle = onToggle,
        )
        Spacer(Modifier.width(CardInnerSpacing))
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (todo.done) {
                        Modifier
                    } else {
                        Modifier.pressClickable(onClickLabel = editLabel, onClick = onEdit)
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap),
        ) {
            Text(
                text = todo.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (todo.done) scheme.onSurfaceVariant else scheme.onSurface,
                textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!todo.done) {
                TodoMetaLine(
                    dueDay = todo.dueDay,
                    priority = todo.priority,
                    reminder = todo.reminder,
                    nowMillis = nowMillis,
                    today = today,
                )
            }
        }
    }
}
