package hunoia.luno.records.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.records.R
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.toColor

/** 方形卡名称与打卡圆之间的呼吸位；比行内间距大一点。 */
private val EntryTileNameGap = 10.dp

/**
 * 记录中心的记录项方卡：打卡与随记各一张，不强求同构。
 *
 * - 打卡：名称 + 打卡圆——完成即从中心页收起（见 [EntryForm.centerVisible]）。
 * - 随记：名称 + 今日条数 + 「记一条」按钮。
 *
 * 计数项不在这里：两种录入方式都走整行曲线卡（`EntryNumberCard`，步进时带步进胶囊）。
 */
@Composable
internal fun EntryCenterTile(
    row: EntryToday,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    onNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (row.form) {
        EntryForm.NOTE -> EntryNoteTile(
            row = row,
            onOpen = onOpen,
            onNote = onNote,
            modifier = modifier,
        )

        else -> EntryCheckTile(
            row = row,
            onOpen = onOpen,
            onCheck = onCheck,
            modifier = modifier,
        )
    }
}

/** 打卡片（完成型）：色点 + 名称 + 打卡圆。 */
@Composable
internal fun EntryCheckTile(
    row: EntryToday,
    onOpen: () -> Unit,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val markColor = row.entry.colorSpec.toColor()
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MinInteractiveSize)
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EntryTileMark(row = row, markColor = markColor)
            Spacer(Modifier.width(EntryTileNameGap))
            Text(
                text = row.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (row.settledToday) scheme.onSurfaceVariant else scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // 跳过日不画按钮（与今日行同口径：避免一个无效的空圈）。
            if (row.isCalendar && row.state != hunoia.luno.config.model.records.HabitDayState.SKIPPED) {
                Spacer(Modifier.width(hunoia.luno.ui.theme.TileInnerPadding))
                EntryCheckButton(row = row, onClick = onCheck, accent = markColor)
            }
        }
    }
}

/** 随记卡（文本型）：色点 + 名称 + 今日条数 + 「记一条」。 */
@Composable
internal fun EntryNoteTile(
    row: EntryToday,
    onOpen: () -> Unit,
    onNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val markColor = row.entry.colorSpec.toColor()
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MinInteractiveSize)
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EntryTileMark(row = row, markColor = markColor)
            Spacer(Modifier.width(EntryTileNameGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entryStatusText(row),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(hunoia.luno.ui.theme.TileInnerPadding))
            Box(
                modifier = Modifier
                    .size(MinInteractiveSize)
                    .clip(CircleShape)
                    .pressClickable(onClick = onNote),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LunoIcons.Add.vector,
                    contentDescription = stringResource(R.string.entry_note_add),
                    tint = markColor,
                )
            }
        }
    }
}

/** 卡上的色点（与列表行同一视觉：浅底 + 实心点）。 */
@Composable
private fun EntryTileMark(row: EntryToday, markColor: androidx.compose.ui.graphics.Color) {
    Box(
        modifier =
        Modifier
            .size(MarkColorSize)
            .clip(SmallShape)
            .background(markColor.copy(alpha = if (row.settledToday) 0.10f else 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(MarkColorSize / 2)
                .clip(CircleShape)
                .background(markColor.copy(alpha = if (row.settledToday) 0.7f else 1f)),
        )
    }
}
