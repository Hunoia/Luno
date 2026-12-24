package hunoia.luno.records.todo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.records.R
import hunoia.luno.ui.component.LunoDivider
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor

/** 组卡标题兜底（模板名为空 / 旧数据）时显示的文案。 */
@Composable
internal fun todoGroupFallbackTitle(): String = stringResource(R.string.todo_group_default_title)

/**
 * 待办组卡：一张卡包一组子待办。
 *
 * - 卡头：整组完成 / 恢复勾选（[TodoCheckToggle]）+ 组名快照 + 进度（已完成 / 总数）+ 删除整卡；
 * - 子项：独立勾选完成；未完成子项点按可编辑、右侧删除键可单删；完成项留在卡内划线；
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
) {
    val scheme = MaterialTheme.colorScheme
    val title = unit.title?.takeIf { it.isNotBlank() } ?: todoGroupFallbackTitle()
    val total = unit.todos.size
    val done = unit.todos.count { it.done }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LargeShape,
        color = cardSurfaceColor(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MinInteractiveSize)
                    .padding(
                        start = TileInnerPadding,
                        end = CardContentHorizontalPadding,
                        top = TileInnerPadding,
                        bottom = CardInnerSpacing,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TodoCheckToggle(
                    done = unit.allDone,
                    text = title,
                    onToggle = onToggleAll,
                )
                Spacer(Modifier.width(CardInnerSpacing))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SegmentedGap),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (unit.allDone) scheme.onSurfaceVariant else scheme.onSurface,
                        textDecoration = if (unit.allDone) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.todo_group_progress, done, total),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                PressIconButton(onClick = onDeleteGroup) {
                    Icon(
                        imageVector = LunoIcons.Delete.vector,
                        contentDescription = stringResource(R.string.todo_group_delete_card, title),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(RowIconSize),
                    )
                }
            }
            unit.todos.forEach { child ->
                LunoDivider()
                TodoGroupChildRow(
                    todo = child,
                    nowMillis = nowMillis,
                    today = today,
                    onToggle = { onToggleChild(child) },
                    onEdit = { onEditChild(child) },
                    onDelete = { onDeleteChild(child) },
                )
            }
        }
    }
}

@Composable
private fun TodoGroupChildRow(
    todo: TodoItem,
    nowMillis: Long,
    today: Long,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val editLabel = stringResource(R.string.todo_group_edit_item, todo.text)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinInteractiveSize)
            .padding(
                start = TileInnerPadding,
                end = CardContentHorizontalPadding,
                top = TileInnerPadding,
                bottom = TileInnerPadding,
            ),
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
        PressIconButton(
            onClick = onDelete,
            modifier = Modifier.padding(start = SegmentedGap),
        ) {
            Icon(
                imageVector = LunoIcons.Delete.vector,
                contentDescription = stringResource(R.string.todo_group_delete_item, todo.text),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(RowIconSize),
            )
        }
    }
}
