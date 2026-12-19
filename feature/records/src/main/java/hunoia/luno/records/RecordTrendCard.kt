package hunoia.luno.records

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.EntryInputMode
import hunoia.luno.config.model.records.EntrySample
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.dailyTotalsOf
import hunoia.luno.config.model.records.entryFieldStats
import hunoia.luno.config.model.records.formatValue
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.records.trend.EntrySparkline
import hunoia.luno.records.trend.entryFieldLabel
import hunoia.luno.records.trend.trendDeltaArrow
import hunoia.luno.records.trend.trendDeltaColor
import hunoia.luno.records.trend.trendSeriesColor
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import java.time.LocalDate
import java.time.ZoneId

/** 数值卡自绘元素：主色点、今日记录状态点与全宽 sparkline。 */
private val EntryCardVerticalPadding = 10.dp
private val EntryCardSpacing = 4.dp
private val EntryCardDotSize = 9.dp
private val EntryCardSmallDotSize = 6.dp
private val EntryCardStatusDotSize = 10.dp
private val EntryCardDotGap = 6.dp
private val EntryCardInlineGap = 4.dp
private val EntryCardStatusStroke = 1.dp
private val EntryCardStatusRingStroke = 1.5.dp
private val EntrySparklineHeight = 84.dp
private val EntryLegendGap = 10.dp
private val EntryLegendDotGap = 3.dp

/**
 * 计数卡片：名称 + 主值 + 涨跌箭头 + 全宽 sparkline；派生字段只留图例点。
 * 今天未记录用空心点表示。
 *
 * 两种录入方式共用这张卡：
 * - 直接录入：主值 = 最近一次测量，曲线按逐次测量取点。
 * - 步进：主值 = 今日合计，曲线按当天增量求和取点（录入动作由调用方给 `trailing`）。
 */
@Composable
internal fun EntryNumberCard(
    entry: Entry,
    events: List<EntryEvent>,
    recordedToday: Boolean,
    today: Long,
    zone: ZoneId,
    shape: Shape,
    onOpen: () -> Unit,
    onRecord: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val fields = entry.effectiveFields
    val primary: EntryField? = fields.firstOrNull { it.isMeasured }
    val isStep = entry.inputMode == EntryInputMode.Step
    // 曲线按「一天一个点」：步进 = 当天增量求和，直接录入 = 按日聚合口径取值。
    val samples = entry.dailyTotalsOf(events).map { (day, value) ->
        EntrySample(
            atMillis = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli(),
            value = value,
        )
    }
    // 目标线：计数项取「每日目标」（与达标判定同源）。
    val target = entry.safeDailyTarget.takeIf { entry.target == EntryTarget.TARGET } ?: primary?.target
    val stats = remember(entry, samples, today, zone) {
        entryFieldStats(
            samples = samples,
            target = target,
            direction = if (isStep) entry.goalDirection else (primary?.goalDirection ?: EntryGoalDirection.NEUTRAL),
            todayEpochDay = today,
            zone = zone,
        )
    }
    val color = entry.colorSpec.toColor()
    val dark = isSystemInDarkTheme()
    val latest = stats?.latest
    val delta = stats?.deltaFromPrevious
    val direction = if (isStep) entry.goalDirection else (primary?.goalDirection ?: EntryGoalDirection.NEUTRAL)
    // 步进的主值是「今日合计」；直接录入是「最近一次测量」。
    val todayTotal = remember(events, today) {
        events.filter { it.day == today && it.text == null && it.value != null }.sumOf { it.value ?: 0.0 }
    }
    val todayRecorded = remember(events, today) {
        events.any { it.day == today && it.text == null && it.value != null }
    }
    val latestText = when {
        isStep && todayRecorded -> entry.formatValue(todayTotal)
        isStep && events.isNotEmpty() -> "—"
        latest != null -> entry.formatValue(latest)
        events.isEmpty() -> stringResource(R.string.trend_detail_no_entries)
        else -> "—"
    }
    val recordedLabel = stringResource(R.string.trend_today_recorded)
    val unrecordedLabel = stringResource(R.string.trend_not_recorded_today)
    val tertiary = MaterialTheme.colorScheme.tertiary
    val targetA11y = target?.let {
        stringResource(R.string.trend_card_target_a11y, entry.formatValue(it))
    }.orEmpty()
    val sparklineDescription = stringResource(
        R.string.trend_card_chart_a11y,
        entry.name,
        latestText,
        targetA11y,
    )

    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClick = onOpen)
                .padding(horizontal = PageGutter, vertical = EntryCardVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(EntryCardSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(EntryCardDotSize)
                        .clip(CircleShape)
                        .background(color),
                )
                Spacer(Modifier.width(EntryCardDotGap))
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!recordedToday) {
                    Canvas(
                        modifier = Modifier
                            .size(EntryCardStatusDotSize)
                            .semantics { contentDescription = unrecordedLabel },
                    ) {
                        drawCircle(
                            color = tertiary,
                            radius = size.minDimension / 2f - EntryCardStatusStroke.toPx(),
                            style = Stroke(width = EntryCardStatusRingStroke.toPx()),
                        )
                    }
                    Spacer(Modifier.width(EntryCardInlineGap))
                } else {
                    Spacer(Modifier.width(EntryCardInlineGap))
                    Canvas(
                        modifier = Modifier
                            .size(EntryCardSmallDotSize)
                            .semantics { contentDescription = recordedLabel },
                    ) {
                        drawCircle(color = color, radius = size.minDimension / 2f)
                    }
                    Spacer(Modifier.width(EntryCardInlineGap))
                }
                if (!isStep) {
                    PressIconButton(onClick = onRecord) {
                        Icon(
                            imageVector = LunoIcons.Add.vector,
                            contentDescription = stringResource(R.string.trend_record_add),
                            tint = color,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(EntryCardDotGap),
            ) {
                Text(
                    text = latestText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (delta != null) {
                    Text(
                        text = trendDeltaArrow(delta, entry.decimals) + entry.unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = trendDeltaColor(delta, direction),
                    )
                }
                Spacer(Modifier.weight(1f))
                trailing?.invoke()
            }
            if (samples.isNotEmpty()) {
                EntrySparkline(
                    samples = samples,
                    color = color,
                    target = target,
                    decimals = entry.decimals,
                    unit = entry.unit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(EntrySparklineHeight),
                    contentDescription = sparklineDescription,
                )
            }
            if (fields.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(EntryLegendGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    fields.filter { it.id != primary?.id }.take(4).forEach { field ->
                        val index = fields.indexOf(field)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(EntryLegendDotGap),
                        ) {
                            Box(
                                Modifier
                                    .size(EntryCardSmallDotSize)
                                    .clip(CircleShape)
                                    .background(trendSeriesColor(color, index, fields.size, dark)),
                            )
                            Text(
                                text = entryFieldLabel(entry, field, index),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
