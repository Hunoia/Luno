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
import hunoia.luno.config.model.records.TrendEntry
import hunoia.luno.config.model.records.TrendGoalDirection
import hunoia.luno.config.model.records.TrendMetric
import hunoia.luno.config.model.records.samplesFor
import hunoia.luno.config.model.records.trendFieldStats
import hunoia.luno.records.R
import hunoia.luno.records.trend.TrendSparkline
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.records.trend.trendDeltaArrow
import hunoia.luno.records.trend.trendDeltaColor
import hunoia.luno.records.trend.trendFieldLabel
import hunoia.luno.records.trend.trendSeriesColor
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import java.time.ZoneId

/** 趋势卡自绘元素：主色点、今日记录状态点与全宽 sparkline。 */
private val TrendCardVerticalPadding = 10.dp
private val TrendCardSpacing = 4.dp
private val TrendCardDotSize = 9.dp
private val TrendCardSmallDotSize = 6.dp
private val TrendCardStatusDotSize = 10.dp
private val TrendCardDotGap = 6.dp
private val TrendCardInlineGap = 4.dp
private val TrendCardStatusStroke = 1.dp
private val TrendCardStatusRingStroke = 1.5.dp
private val TrendSparklineHeight = 84.dp
private val TrendLegendGap = 10.dp
private val TrendLegendDotGap = 3.dp

/**
 * 趋势卡片：名称 + 主值 + 涨跌箭头 + 全宽 sparkline；派生字段只留图例点。
 * 今天未记录用空心点表示，不再写「今天未记录」。
 */
@Composable
internal fun TrendMetricCard(
    metric: hunoia.luno.config.model.records.TrendMetric,
    entries: List<hunoia.luno.config.model.records.TrendEntry>,
    recordedToday: Boolean,
    today: Long,
    zone: ZoneId,
    shape: Shape,
    onOpen: () -> Unit,
    onRecord: () -> Unit,
) {
    val primary = metric.primaryField
    val samples = primary?.let { metric.samplesFor(entries, it) }.orEmpty()
    val stats = remember(metric, samples, today, zone) {
        primary?.let {
            trendFieldStats(
                samples = samples,
                target = it.target,
                direction = it.goalDirection,
                todayEpochDay = today,
                zone = zone,
            )
        }
    }
    val color = metric.colorSpec.toColor()
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val latest = stats?.latest
    val delta = stats?.deltaFromPrevious
    val direction = primary?.goalDirection ?: TrendGoalDirection.NEUTRAL
    val latestText = when {
        latest != null -> formatTrendValue(latest, metric.safeDecimals) + metric.unit
        entries.isEmpty() -> stringResource(R.string.trend_detail_no_entries)
        else -> "—"
    }
    val recordedLabel = stringResource(R.string.trend_today_recorded)
    val unrecordedLabel = stringResource(R.string.trend_not_recorded_today)
    val tertiary = MaterialTheme.colorScheme.tertiary
    val targetA11y = primary?.target?.let {
        stringResource(R.string.trend_card_target_a11y, formatTrendValue(it, metric.safeDecimals) + metric.unit)
    }.orEmpty()
    val sparklineDescription = stringResource(
        R.string.trend_card_chart_a11y,
        metric.name,
        latestText,
        targetA11y,
    )

    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClick = onOpen)
                .padding(horizontal = PageGutter, vertical = TrendCardVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(TrendCardSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(TrendCardDotSize)
                        .clip(CircleShape)
                        .background(color),
                )
                Spacer(Modifier.width(TrendCardDotGap))
                Text(
                    text = metric.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!recordedToday) {
                    Canvas(
                        modifier = Modifier
                            .size(TrendCardStatusDotSize)
                            .semantics { contentDescription = unrecordedLabel },
                    ) {
                        drawCircle(
                            color = tertiary,
                            radius = size.minDimension / 2f - TrendCardStatusStroke.toPx(),
                            style = Stroke(width = TrendCardStatusRingStroke.toPx()),
                        )
                    }
                    Spacer(Modifier.width(TrendCardInlineGap))
                } else {
                    Spacer(Modifier.width(TrendCardInlineGap))
                    Canvas(
                        modifier = Modifier
                            .size(TrendCardSmallDotSize)
                            .semantics { contentDescription = recordedLabel },
                    ) {
                        drawCircle(color = color, radius = size.minDimension / 2f)
                    }
                    Spacer(Modifier.width(TrendCardInlineGap))
                }
                PressIconButton(onClick = onRecord) {
                    Icon(
                        imageVector = LunoIcons.Add.vector,
                        contentDescription = stringResource(R.string.trend_record_add),
                        tint = color,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(TrendCardDotGap),
            ) {
                Text(
                    text = latestText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (delta != null) {
                    Text(
                        text = trendDeltaArrow(delta, metric.safeDecimals) + metric.unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = trendDeltaColor(delta, direction),
                    )
                }
            }
            if (samples.isNotEmpty()) {
                TrendSparkline(
                    samples = samples,
                    color = color,
                    target = primary?.target,
                    decimals = metric.safeDecimals,
                    unit = metric.unit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TrendSparklineHeight),
                    contentDescription = sparklineDescription,
                )
            }
            if (metric.fields.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TrendLegendGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    metric.fields.filter { it.id != primary?.id }.take(4).forEach { field ->
                        val index = metric.fields.indexOf(field)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TrendLegendDotGap),
                        ) {
                            Box(
                                Modifier
                                    .size(TrendCardSmallDotSize)
                                    .clip(CircleShape)
                                    .background(trendSeriesColor(color, index, metric.fields.size, dark)),
                            )
                            Text(
                                text = trendFieldLabel(metric, field, index),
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
