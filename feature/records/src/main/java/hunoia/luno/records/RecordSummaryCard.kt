package hunoia.luno.records

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.records.R
import hunoia.luno.records.trend.trendGaugeProgress
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListRowMinHeight
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.trackSurfaceColor
import java.time.LocalDate
import java.time.format.TextStyle

/** 今日摘要卡的固定几何：卡内上下留白、分隔线、环。 */
private val RecordSummaryVerticalPadding = 14.dp
private val SummaryDividerWidth = 1.dp
private val SummaryDividerHeight = 40.dp
private val SummaryRingStroke = 5.dp
private val SummaryRingDotRadius = 2.5.dp
private val SummaryRingDotOffset = 2.dp

/**
 * 今日摘要：三个环替代「X 个习惯待打卡 · Y 项待办 · Z/W 个指标未记录」。
 *
 * 三环按**记录语义**拆：打卡完成率 / 待办完成率 / 今日有记录的数量型 + 文本型。
 * 步进 / 记数 / 随记不是「打卡」，不进第一环。
 */
@Composable
internal fun RecordSummaryGauges(
    shape: Shape,
    onClick: () -> Unit = {},
    habitDone: Int,
    habitTotal: Int,
    todoDone: Int,
    todoTotal: Int,
    todoOverdue: Int,
    metricDone: Int,
    metricTotal: Int,
) {
    val totalDone = habitDone + todoDone + metricDone
    val totalAll = habitTotal + todoTotal + metricTotal
    val percent = if (totalAll > 0) totalDone * 100 / totalAll else 0
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClick = onClick)
                .padding(vertical = RecordSummaryVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(ListItemVerticalPadding),
        ) {
            SummaryHeader(percent = percent)
            SummaryRings(
                habitDone = habitDone,
                habitTotal = habitTotal,
                todoDone = todoDone,
                todoTotal = todoTotal,
                todoOverdue = todoOverdue,
                metricDone = metricDone,
                metricTotal = metricTotal,
            )
        }
    }
}

/** 统计卡头部：「今天 · 12月3日 周四」+ 总体完成度。 */
@Composable
private fun SummaryHeader(percent: Int) {
    val locale = LocalLocale.current.platformLocale
    val date = remember { LocalDate.now() }
    val weekday = remember(date, locale) { date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.record_summary_date, date.monthValue, date.dayOfMonth, weekday),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A：三个环。 */
@Composable
private fun SummaryRings(
    habitDone: Int,
    habitTotal: Int,
    todoDone: Int,
    todoTotal: Int,
    todoOverdue: Int,
    metricDone: Int,
    metricTotal: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var shown = 0
        if (habitTotal > 0) {
            GaugeTile(
                modifier = Modifier.weight(1f),
                progress = trendGaugeProgress(habitDone, habitTotal),
                label = stringResource(R.string.record_gauge_checks),
                value = "$habitDone/$habitTotal",
                color = MaterialTheme.colorScheme.primary,
            )
            shown++
        }
        if (todoTotal > 0) {
            if (shown > 0) SummaryDivider()
            GaugeTile(
                modifier = Modifier.weight(1f),
                progress = trendGaugeProgress(todoDone, todoTotal),
                label = stringResource(R.string.record_gauge_todos),
                value = "$todoDone/$todoTotal",
                color = MaterialTheme.colorScheme.tertiary,
                overdue = todoOverdue,
            )
            shown++
        }
        if (metricTotal > 0) {
            if (shown > 0) SummaryDivider()
            GaugeTile(
                modifier = Modifier.weight(1f),
                progress = trendGaugeProgress(metricDone, metricTotal),
                label = stringResource(R.string.record_gauge_metrics),
                value = "$metricDone/$metricTotal",
                color = MaterialTheme.colorScheme.secondary,
                doneLabelRes = R.string.record_gauge_recorded_a11y,
            )
            shown++
        }
    }
}

@Composable
private fun SummaryDivider() {
    Box(
        modifier =
        Modifier
            .padding(horizontal = TileInnerPadding)
            .width(SummaryDividerWidth)
            .height(SummaryDividerHeight)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

@Composable
private fun GaugeTile(
    progress: Float,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    overdue: Int = 0,
    doneLabelRes: Int = R.string.record_gauge_a11y,
) {
    val error = MaterialTheme.colorScheme.error
    val overdueText = if (overdue > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.record_gauge_overdue_a11y, overdue, overdue) else null
    val description = stringResource(doneLabelRes, label, value) +
        (overdueText?.let { " · $it" } ?: "")
    val done = progress >= 1f
    val track = trackSurfaceColor()
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(RowTrailingGap),
    ) {
        Box(
            modifier = Modifier.size(ListRowMinHeight),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = SummaryRingStroke.toPx()
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    color = if (done) color else track,
                    radius = radius,
                    style = Stroke(width = stroke),
                )
                if (!done && progress > 0f) {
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
                if (overdue > 0) {
                    drawCircle(
                        color = error,
                        radius = SummaryRingDotRadius.toPx(),
                        center = Offset(size.width - SummaryRingDotOffset.toPx(), SummaryRingDotOffset.toPx()),
                    )
                }
            }
            Text(
                text = if (done) "✓" else value,
                style = MaterialTheme.typography.labelMedium,
                color = if (done) color else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
