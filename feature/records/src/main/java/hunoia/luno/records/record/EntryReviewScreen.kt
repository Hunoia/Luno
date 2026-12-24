package hunoia.luno.records.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryReviewPeriod
import hunoia.luno.config.model.records.EntryReviewRow
import hunoia.luno.config.model.records.formatValue
import hunoia.luno.config.model.records.reviewDays
import hunoia.luno.config.model.records.reviewEvents
import hunoia.luno.config.model.records.reviewRows
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.trend.trendTimeText
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.HabitTodayDotGap
import hunoia.luno.ui.theme.HabitTodayDotSize
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.toColor
import java.time.ZoneId

/** 回顾点阵的单格尺寸（比列表行的近 7 天点阵略小，周期更长）。 */
private val ReviewDotSize = HabitTodayDotSize
private val ReviewDotGap = HabitTodayDotGap

/**
 * 回顾页：一页两段 —— 上半「概览」（周期内每个记录项的每日点阵），下半「流水」
 * （跨记录项、按天分组的事件明细）。
 *
 * 周期：本周 / 本月。流水可按记录项筛。
 */
@Composable
fun EntryReviewScreen(
    onBack: () -> Unit,
    onOpenEntry: (String) -> Unit,
) {
    val config by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val today = rememberTodayEpochDay()
    val zone = remember { ZoneId.systemDefault() }
    var period by remember { mutableStateOf(EntryReviewPeriod.Week) }
    var filterEntryId by remember { mutableStateOf<String?>(null) }

    val days = remember(today, period) { reviewDays(today, period) }
    val rows = remember(config, today, period) { config.reviewRows(today, period) }
    val events = remember(config, today, period) { config.reviewEvents(today, period) }
    val filtered = remember(events, filterEntryId) {
        if (filterEntryId == null) events else events.filter { it.entry.id == filterEntryId }
    }
    val dayGroups = remember(filtered) { filtered.groupBy { it.day }.toList().sortedByDescending { it.first } }

    LunoPage(
        title = stringResource(R.string.entry_review_title),
        onBack = onBack,
    ) {
        column(bottomContentPadding = ContentBottom) {
            block {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = RowTrailingGap),
                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    EntryReviewPeriod.entries.forEach { item ->
                        PressFilterChip(
                            selected = item == period,
                            onClick = { period = item },
                            label = { Text(stringResource(reviewPeriodLabelRes(item))) },
                        )
                    }
                }
            }
            if (rows.isEmpty()) {
                block {
                    Text(
                        text = stringResource(R.string.entry_review_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = PageGutter),
                    )
                }
            } else {
                block { LunoSectionTitle(stringResource(R.string.entry_review_overview)) }
                group {
                    rows.forEach { row ->
                        item(key = "review-row-${row.entry.id}") { shape ->
                            LunoGroupItem(shape = shape) {
                                ReviewOverviewRow(
                                    row = row,
                                    dayCount = days.size,
                                    onClick = { onOpenEntry(row.entry.id) },
                                )
                            }
                        }
                    }
                }
            }
            if (events.isNotEmpty()) {
                block { LunoSectionTitle(stringResource(R.string.entry_review_timeline)) }
                block {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PageGutter, vertical = RowTrailingGap),
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PressFilterChip(
                            selected = filterEntryId == null,
                            onClick = { filterEntryId = null },
                            label = { Text(stringResource(R.string.entry_review_all)) },
                        )
                        rows.forEach { row ->
                            PressFilterChip(
                                selected = filterEntryId == row.entry.id,
                                onClick = {
                                    filterEntryId = if (filterEntryId == row.entry.id) null else row.entry.id
                                },
                                label = { Text(row.entry.name) },
                            )
                        }
                    }
                }
                dayGroups.forEach { (day, dayEvents) ->
                    block {
                        group(title = reviewDayTitle(day, today)) {
                            dayEvents.forEach { item ->
                                item(key = "review-event-${item.event.id}") { shape ->
                                    LunoGroupItem(shape = shape) {
                                        ReviewEventRow(
                                            entry = item.entry,
                                            text = reviewEventText(item.entry, item.event),
                                            time = trendTimeText(item.event.ts, zone),
                                            onClick = { onOpenEntry(item.entry.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 概览行：名称 + 周期内每日点阵（有点 = 那天有记录）。 */
@Composable
private fun ReviewOverviewRow(
    row: EntryReviewRow,
    dayCount: Int,
    onClick: () -> Unit,
) {
    val color = row.entry.colorSpec.toColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(MarkColorSize)
                .clip(SmallShape)
                .background(color.copy(alpha = 0.16f)),
        )
        Spacer(Modifier.width(RowLeadingGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.entry.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.entry_review_recorded_days, row.recordedDays, dayCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(CardInnerSpacing))
        Row(horizontalArrangement = Arrangement.spacedBy(ReviewDotGap)) {
            row.days.forEach { recorded ->
                Box(
                    modifier = Modifier
                        .size(ReviewDotSize)
                        .clip(CircleShape)
                        .background(
                            if (recorded) color else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                        ),
                )
            }
        }
    }
}

/** 流水行：记录项名 + 事件内容 + 时刻。 */
@Composable
private fun ReviewEventRow(
    entry: Entry,
    text: String,
    time: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.labelMedium,
                color = entry.colorSpec.toColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(CardInnerSpacing))
        Text(
            text = time,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 事件内容：随记取正文，其余取数值；有备注（打卡附言 / 数值备注）时追加展示。 */
private fun reviewEventText(entry: Entry, event: hunoia.luno.config.model.records.EntryEvent): String {
    val base = event.text?.takeIf { it.isNotBlank() } ?: run {
        val value = event.value ?: event.values["f1"]
        if (value == null) "—" else entry.formatValue(value)
    }
    val note = event.note?.trim().orEmpty()
    return if (note.isEmpty()) base else "$base · $note"
}

private fun reviewPeriodLabelRes(period: EntryReviewPeriod): Int = when (period) {
    EntryReviewPeriod.Week -> R.string.entry_review_week
    EntryReviewPeriod.Month -> R.string.entry_review_month
}

@Composable
private fun reviewDayTitle(day: Long, today: Long): String = when (day) {
    today -> stringResource(R.string.entry_day_today)

    today - 1 -> stringResource(R.string.entry_day_yesterday)

    else -> {
        val date = java.time.LocalDate.ofEpochDay(day)
        stringResource(R.string.entry_day_label, date.monthValue, date.dayOfMonth)
    }
}
