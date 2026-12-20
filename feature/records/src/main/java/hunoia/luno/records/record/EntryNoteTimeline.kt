package hunoia.luno.records.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.timelineOf
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.toColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// 左侧时间轴几何：自绘区，按 ui-guidelines §1 第 2 条集中在文件顶部（具名常量，调用点不再写裸 dp）。
private val TimelineRailWidth = 40.dp
private val TimelineRailStroke = 2.dp
private val TimelineNodeRadius = 4.dp
private val TimelineNodeLead = 10.dp
private val TimelineGapMin = 10.dp
private val TimelineGapMax = 26.dp
private val TimelineRowBottomGap = 4.dp

/** 列表项间距固定为 0：条目之间的真实时间间距由每条的 [TimelineEntry.topGap] 表达，竖线才连续。 */
internal val TimelineItemSpacing = 0.dp

private val TimelineTimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 时间轴上的一条随记：事件 + 是否开启新的一天 + 与上一条之间的非均匀竖直间距。 */
internal data class TimelineEntry(
    val event: EntryEvent,
    val startsDay: Boolean,
    val topGap: Dp,
    val isFirst: Boolean,
    val isLast: Boolean,
)

/**
 * 构造按时间**升序**（最旧在上）的时间轴条目。
 *
 * 竖直间距按与上一条的时间差非均匀缩放：`≤1h` 用最小间距、`1h–8h` 线性放大到上限、
 * `≥8h`（含跨天）一律压成同一个固定短间距——即「无记录的空时间压短」，跨度再大也不再拉长。
 */
internal fun buildTimelineEntries(
    config: EntryConfig,
    entryId: String,
    tag: String?,
): List<TimelineEntry> {
    val flat = mutableListOf<Pair<EntryEvent, Boolean>>()
    var previousDay: Long? = null
    config.timelineOf(entryId, tag)
        .sortedBy { it.day }
        .forEach { group ->
            group.events.sortedBy { it.ts }.forEach { event ->
                flat += event to (previousDay != event.day)
                previousDay = event.day
            }
        }
    var previousTs: Long? = null
    return flat.mapIndexed { index, (event, startsDay) ->
        val previous = previousTs
        val gap = if (previous == null) TimelineGapMin else gapFor(event.ts - previous)
        previousTs = event.ts
        TimelineEntry(
            event = event,
            startsDay = startsDay,
            topGap = gap,
            isFirst = index == 0,
            isLast = index == flat.lastIndex,
        )
    }
}

private fun gapFor(deltaMillis: Long): Dp {
    val hours = deltaMillis / 3_600_000f
    return when {
        hours <= 1f -> TimelineGapMin
        hours >= 8f -> TimelineGapMax
        else -> TimelineGapMin + (TimelineGapMax - TimelineGapMin) * ((hours - 1f) / 7f)
    }
}

/**
 * 一条随记行：左侧自绘竖线 + 节点圆点，右侧去卡片的纯文字。
 *
 * 竖线绘满整条行高（含 [TimelineEntry.topGap]），相邻行在 0 间距下接成一条连续线；
 * 首条从节点向下画、末条画到节点为止，不在两端留出悬空线段。
 */
@Composable
internal fun TimelineEntryRow(
    entry: Entry,
    item: TimelineEntry,
    zone: ZoneId,
    today: Long,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val nodeColor = entry.colorSpec.toColor()
    val lineColor = scheme.onSurfaceVariant.copy(alpha = 0.28f)
    val instant = Instant.ofEpochMilli(item.event.ts).atZone(zone)
    val deleteLabel = stringResource(R.string.trend_entry_delete)
    val event = item.event

    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val centerX = TimelineRailWidth.toPx() / 2f
                val nodeY = item.topGap.toPx() + TimelineNodeLead.toPx()
                val lineTop = if (item.isFirst) nodeY else 0f
                val lineBottom = if (item.isLast) nodeY else size.height
                if (lineBottom > lineTop) {
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX, lineTop),
                        end = Offset(centerX, lineBottom),
                        strokeWidth = TimelineRailStroke.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = nodeColor,
                    radius = TimelineNodeRadius.toPx(),
                    center = Offset(centerX, nodeY),
                )
            },
    ) {
        Spacer(Modifier.width(TimelineRailWidth))
        Column(
            modifier = Modifier
                .weight(1f)
                .pressCombinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = deleteLabel,
                )
                .padding(end = RowTrailingGap, top = item.topGap, bottom = TimelineRowBottomGap),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            if (item.startsDay) {
                Text(
                    text = timelineDayLabel(event.day, today),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    textAlign = TextAlign.Start,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = TimelineTimeFormat.format(instant),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
                if (event.isBackfill) {
                    Spacer(Modifier.size(CardInnerSpacing))
                    Text(
                        text = stringResource(R.string.entry_backfill),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                PressTextButton(
                    onClick = onExpand,
                    modifier = Modifier.heightIn(min = SubMinInteractiveSize),
                ) {
                    Text(
                        text = stringResource(R.string.entry_expand_to_note),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Text(
                text = event.text.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
            )
            if (event.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                    event.tags.forEach { tag ->
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun timelineDayLabel(day: Long, today: Long): String = when (day) {
    today -> stringResource(R.string.entry_day_today)

    today - 1 -> stringResource(R.string.entry_day_yesterday)

    else -> {
        val date = LocalDate.ofEpochDay(day)
        stringResource(R.string.entry_day_label, date.monthValue, date.dayOfMonth)
    }
}
