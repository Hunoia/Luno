package hunoia.luno.records.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoQuadrant
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.HairlineBorderWidth
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.TileInnerPadding

/** 待办页的两种视图：列表（按紧迫度分区）/ 矩阵（四象限筛选）。 */
internal enum class TodoView { List, Matrix }

/** 矩阵摘要格的最小高度：两列并排时四格等高。 */
private val QuadrantTileMinHeight = 132.dp

/**
 * 视图切换：页头右端的一个图标按钮，点一下在列表 / 矩阵间切换。
 *
 * 图标显示「点一下会切到的形态」：列表时显示网格（切矩阵），矩阵时显示列表（切列表）。
 */
@Composable
internal fun TodoViewSwitch(
    view: TodoView,
    onSelect: (TodoView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val target = if (view == TodoView.List) TodoView.Matrix else TodoView.List
    val label = stringResource(
        if (target == TodoView.Matrix) R.string.todo_switch_to_matrix else R.string.todo_switch_to_list,
    )
    PressIconButton(onClick = { onSelect(target) }, modifier = modifier) {
        Icon(
            imageVector = if (target == TodoView.Matrix) LunoIcons.GridView.vector else LunoIcons.List.vector,
            contentDescription = label,
            modifier = Modifier.size(RowIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 2×2 象限摘要格：点格子只是切换筛选（[onOpen]），列表由页面统一渲染，不在这里分组 / 排序。
 *
 * [grouped] 是列表页用 `quadrantTodos`（`:core:config` 纯函数）算好的同一份投影；
 * 这里只按象限取用，保证列表 / 矩阵 / 部件三处口径一致，也不再重复计算。
 */
@Composable
internal fun QuadrantGrid(
    grouped: Map<TodoQuadrant, List<TodoItem>>,
    selected: TodoQuadrant?,
    onOpen: (TodoQuadrant) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
        TodoQuadrant.entries.chunked(2).forEach { rowQuadrants ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                verticalAlignment = Alignment.Top,
            ) {
                rowQuadrants.forEach { quadrant ->
                    QuadrantTile(
                        quadrant = quadrant,
                        todos = grouped[quadrant].orEmpty(),
                        selected = quadrant == selected,
                        onClick = { onOpen(quadrant) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuadrantTile(
    quadrant: TodoQuadrant,
    todos: List<TodoItem>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = quadrantAccent(quadrant)
    LunoGroupItem(
        shape = LargeShape,
        modifier = modifier
            .heightIn(min = QuadrantTileMinHeight)
            // 选中态给整格描边（不只靠标签变色）：明确表示「下方列表正按这一格筛选」。
            .then(if (selected) Modifier.border(HairlineBorderWidth, accent, LargeShape) else Modifier)
            .pressClickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(RowTrailingGap)
                        .height(RowTrailingGap)
                        .clip(CircleShape)
                        .background(accent),
                )
                Spacer(Modifier.width(RowTrailingGap))
                Text(
                    text = quadrantLabel(quadrant),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = todos.size.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
            )
            if (todos.isEmpty()) {
                Text(
                    text = stringResource(R.string.todo_quadrant_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                todos.take(2).forEach { todo ->
                    Text(
                        text = todo.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val remaining = todos.size - 2
                if (remaining > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.todo_quadrant_remaining, remaining, remaining),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * 选中象限后的筛选头：`× 马上做 · 3` + 排序提示，点一下清除筛选回到未筛选的矩阵。
 *
 * 列表按紧迫度排序（数据来自 `groupPending` 的扁平序），提示一句让用户知道「为什么这几条在前」。
 */
@Composable
internal fun QuadrantFilterHeader(
    quadrant: TodoQuadrant,
    count: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        PressFilterChip(
            selected = true,
            onClick = onClear,
            label = { Text(text = "${quadrantLabel(quadrant)} · $count") },
            trailingIcon = {
                Icon(
                    imageVector = LunoIcons.Close.vector,
                    contentDescription = stringResource(R.string.todo_quadrant_clear),
                    modifier = Modifier.size(CompactControlIconSize),
                )
            },
        )
        if (count > 0) {
            Text(
                text = stringResource(R.string.todo_quadrant_sorted_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 矩阵里的「已完成 N ›」：矩阵只放未完成，已完成回列表看。 */
@Composable
internal fun TodoDoneJump(
    doneCount: Int,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressClickable(onClick = onOpen)
            .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = pluralStringResource(R.plurals.todo_matrix_done_jump, doneCount, doneCount),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "›",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun quadrantLabel(quadrant: TodoQuadrant): String = stringResource(
    when (quadrant) {
        TodoQuadrant.Do -> R.string.todo_quadrant_do
        TodoQuadrant.Schedule -> R.string.todo_quadrant_schedule
        TodoQuadrant.Delegate -> R.string.todo_quadrant_delegate
        TodoQuadrant.Drop -> R.string.todo_quadrant_drop
    },
)

@Composable
private fun quadrantAccent(quadrant: TodoQuadrant): Color = when (quadrant) {
    TodoQuadrant.Do -> MaterialTheme.colorScheme.primary
    TodoQuadrant.Schedule -> MaterialTheme.colorScheme.secondary
    TodoQuadrant.Delegate -> MaterialTheme.colorScheme.tertiary
    TodoQuadrant.Drop -> MaterialTheme.colorScheme.onSurfaceVariant
}
