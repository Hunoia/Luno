package hunoia.luno.records.trend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.TrendFieldStats
import hunoia.luno.config.model.records.TrendGoalDirection
import hunoia.luno.records.R
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlin.math.roundToInt

/** 分布条自绘几何：只在本文件使用，集中声明避免调用点散落裸 dp（ui-guidelines §1.2 自绘区）。 */
private val BandVerticalPadding = 8.dp
private val BandRowGap = 4.dp
private val BandHeaderGap = 8.dp
private val BandTrackHeight = 22.dp
private val BandTrackHorizontalPadding = 8.dp
private val BandTrackStroke = 3.dp
private val BandAverageTickHalf = 4.dp
private val BandAverageTickStroke = 1.5.dp
private val BandTargetTickHalf = 7.dp
private val BandTargetTickStroke = 2.dp
private val BandTargetDash = 3.dp
private val BandLatestGlowRadius = 6.dp
private val BandLatestDotRadius = 3.dp
private val BandGoalRingSize = 20.dp
private val BandGoalRingStroke = 2.5.dp

/**
 * 一个字段的分布条：`最小值端 ── 均值刻度 ── 最大值端`，最新值用点标出，目标用短刻线。
 *
 * 这是统计区的唯一视觉载体：不再一排「均值 / 中位数 / 最小 / 最大 / 标准差」胶囊。
 * 上下两行：上行是字段名 + 最新值 + 斜率 + 达标环，下行是范围本身。
 */
@Composable
fun TrendFieldBandRow(
    name: String,
    stats: TrendFieldStats,
    target: Double?,
    direction: TrendGoalDirection,
    decimals: Int,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val min = stats.min ?: return
    val max = stats.max ?: return
    val average = stats.average ?: return
    val latest = stats.latest ?: return
    val geometry = remember(min, max, average, latest, target) {
        trendBandGeometry(min, max, average, latest, target)
    }
    val track = trackSurfaceColor()
    val marker = MaterialTheme.colorScheme.onSurfaceVariant
    val minText = formatTrendValue(min, decimals) + unit
    val maxText = formatTrendValue(max, decimals) + unit
    val latestText = formatTrendValue(latest, decimals) + unit
    val description = stringResource(
        R.string.trend_band_a11y,
        name,
        minText,
        formatTrendValue(average, decimals) + unit,
        maxText,
        latestText,
    ) + (
        target?.let {
            " · " + stringResource(R.string.trend_band_target_a11y, formatTrendValue(it, decimals) + unit)
        } ?: ""
        )
    val slope = stats.slopePerDay?.takeIf { it.isFinite() }
    val slopeShown = slope?.takeIf { roundTrendValue(it, decimals) != 0.0 }
    val slopeText = slopeShown?.let {
        trendDeltaArrow(it, decimals) + unit + "/" + stringResource(R.string.trend_stats_day)
    }
    val goalRate = stats.goalHitRate?.takeIf { target != null }
    val goalText = goalRate?.let {
        stringResource(R.string.trend_goal_rate_a11y, (it * 100).roundToInt())
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = BandVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(BandRowGap),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BandHeaderGap),
        ) {
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = latestText,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (slopeText != null && slope != null) {
                Text(
                    text = slopeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = trendDeltaColor(slope, direction),
                    maxLines = 1,
                )
            }
            if (goalRate != null && goalText != null) {
                GoalRing(progress = goalRate.toFloat(), color = color, description = goalText)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = minText,
                style = MaterialTheme.typography.labelSmall,
                color = marker,
            )
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(BandTrackHeight)
                    .padding(horizontal = BandTrackHorizontalPadding)
                    .semantics { contentDescription = description },
            ) {
                val y = size.height / 2f
                drawLine(
                    color = track,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = BandTrackStroke.toPx(),
                    cap = StrokeCap.Round,
                )
                val averageX = geometry.average * size.width
                drawLine(
                    color = marker.copy(alpha = 0.45f),
                    start = Offset(averageX, y - BandAverageTickHalf.toPx()),
                    end = Offset(averageX, y + BandAverageTickHalf.toPx()),
                    strokeWidth = BandAverageTickStroke.toPx(),
                )
                geometry.target?.let { fraction ->
                    val targetX = fraction * size.width
                    drawLine(
                        color = color.copy(alpha = 0.8f),
                        start = Offset(targetX, y - BandTargetTickHalf.toPx()),
                        end = Offset(targetX, y + BandTargetTickHalf.toPx()),
                        strokeWidth = BandTargetTickStroke.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(BandTargetDash.toPx(), BandTargetDash.toPx())),
                    )
                }
                val latestX = geometry.latest * size.width
                drawCircle(
                    color = color.copy(alpha = 0.22f),
                    radius = BandLatestGlowRadius.toPx(),
                    center = Offset(latestX, y),
                )
                drawCircle(
                    color = color,
                    radius = BandLatestDotRadius.toPx(),
                    center = Offset(latestX, y),
                )
            }
            Text(
                text = maxText,
                style = MaterialTheme.typography.labelSmall,
                color = marker,
            )
        }
    }
}

/** 达标率小环：只表达比例，数值由 [description] 播报。 */
@Composable
private fun GoalRing(
    progress: Float,
    color: Color,
    description: String,
) {
    val track = trackSurfaceColor()
    Canvas(
        modifier = Modifier
            .size(BandGoalRingSize)
            .semantics { contentDescription = description },
    ) {
        val stroke = BandGoalRingStroke.toPx()
        val radius = (size.minDimension - stroke) / 2f
        drawCircle(
            color = track,
            radius = radius,
            style = Stroke(width = stroke),
        )
        if (progress > 0f) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(stroke / 2f, stroke / 2f),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}
