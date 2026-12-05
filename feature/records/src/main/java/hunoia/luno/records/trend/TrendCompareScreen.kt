package hunoia.luno.records.trend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.records.dailyLastValues
import hunoia.luno.config.model.records.normalizeSamples
import hunoia.luno.config.model.records.pearsonCorrelation
import hunoia.luno.config.model.records.samplesFor
import hunoia.luno.records.R
import hunoia.luno.records.domain.TrendCenter
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import hunoia.luno.ui.theme.trackSurfaceColor
import java.time.ZoneId

private data class CompareKey(val metricId: String, val fieldId: String)

private data class CompareItem(
    val key: CompareKey,
    val label: String,
    val samples: List<hunoia.luno.config.model.records.TrendSample>,
    val colorSpec: ColorSpec,
)

/**
 * 跨指标/字段对比：归一化叠加 + Pearson r。
 *
 * 取每个指标字段的样本，按本地日期对齐（每日最后一条），z-score 后叠图；
 * 以第一个选中项为基准逐个给 r 与成对样本数。
 *
 * 相关性用 -1..1 分歧条表达：点的位置就是 r，n 留在条尾，避免「3 个点的 0.9」被当成结论。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrendCompareScreen(
    onBack: () -> Unit,
) {
    val config by TrendCenter.trendConfig.collectAsStateWithLifecycle(initialValue = TrendCenter.latestTrendConfig())
    val zone = remember { ZoneId.systemDefault() }
    var range by remember { mutableStateOf(TrendRange.DAYS_30) }
    var selected by remember { mutableStateOf<List<CompareKey>>(emptyList()) }
    val now = remember(config, selected, range) { System.currentTimeMillis() }

    val items = remember(config, selected) {
        selected.mapNotNull { key ->
            val metric = config.metricById(key.metricId) ?: return@mapNotNull null
            val field = metric.fieldById(key.fieldId) ?: return@mapNotNull null
            val samples = metric.samplesFor(config.entriesOf(metric.id), field)
            CompareItem(
                key = key,
                label = listOf(metric.name, field.name.trim()).filter { it.isNotBlank() }.joinToString(" · "),
                samples = samples,
                colorSpec = metric.colorSpec,
            )
        }
    }
    val allSamples = remember(items) { items.flatMap { it.samples } }
    val window = remember(allSamples, range, now) { trendWindow(allSamples, range, now) }
    val windowed = remember(items, window) {
        items.map { item -> item to item.samples.filter { it.atMillis in window.first..window.last } }
    }
    val colors = items.map { it.colorSpec.toColor() }
    val series = windowed.mapIndexed { index, (item, samples) ->
        TrendSeries(
            samples = normalizeSamples(samples),
            color = trendSeriesColor(colors.getOrElse(index) { colors.firstOrNull() ?: MaterialTheme.colorScheme.primary }, index, windowed.size, false),
            label = item.label,
        )
    }
    val correlations = remember(windowed) {
        val first = windowed.firstOrNull() ?: return@remember emptyList()
        val firstDaily = dailyLastValues(first.second, zone)
        windowed.drop(1).map { (item, samples) ->
            val r = pearsonCorrelation(firstDaily, dailyLastValues(samples, zone))
            item.label to r
        }
    }
    val baselineLabel = windowed.firstOrNull()?.first?.label.orEmpty()

    fun toggle(key: CompareKey) {
        selected = when {
            key in selected -> selected - key
            selected.size >= 4 -> selected
            else -> selected + key
        }
        if (selected.size >= 4 && key !in selected) showToast(R.string.trend_compare_max)
    }

    LunoPage(title = stringResource(R.string.trend_compare_title), onBack = onBack) {
        column(bottomContentPadding = ContentBottom) {
            section(title = stringResource(R.string.trend_compare_pick)) {
                item { shape ->
                    LunoGroupItem(shape = shape) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PageGutter, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                            verticalArrangement = Arrangement.spacedBy(ListSpacing),
                        ) {
                            config.metrics.forEach { metric ->
                                metric.fields.forEachIndexed { index, field ->
                                    val key = CompareKey(metric.id, field.id)
                                    PressFilterChip(
                                        selected = key in selected,
                                        onClick = { toggle(key) },
                                        label = {
                                            Text(
                                                compareFieldLabel(
                                                    metric = metric,
                                                    field = field,
                                                    index = index,
                                                    includeMetric = config.metrics.size > 1,
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            section(title = stringResource(R.string.trend_compare_range)) {
                item { shape ->
                    LunoGroupItem(shape = shape) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PageGutter, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                        ) {
                            TrendRange.entries.forEach { item ->
                                PressFilterChip(
                                    selected = item == range,
                                    onClick = { range = item },
                                    label = { Text(trendRangeLabel(item)) },
                                )
                            }
                        }
                    }
                }
            }
            if (selected.size < 2) {
                block {
                    EmptyState(message = stringResource(R.string.trend_compare_need_two))
                }
            } else {
                section(title = stringResource(R.string.trend_compare_chart)) {
                    item { shape ->
                        LunoGroupItem(shape = shape) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageGutter, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(ListSpacing),
                            ) {
                                TrendSeriesChart(
                                    series = series,
                                    decimals = 2,
                                    unit = "",
                                    range = range,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp),
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                                    verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                                ) {
                                    series.forEach { item ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(item.color),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = item.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (correlations.isNotEmpty()) {
                    section(
                        title = stringResource(R.string.trend_compare_correlation),
                        subtitle = stringResource(R.string.trend_compare_baseline, baselineLabel),
                    ) {
                        item { shape ->
                            LunoGroupItem(shape = shape) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = PageGutter, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    CorrelationAxis()
                                    correlations.forEach { (label, result) ->
                                        CorrelationBar(
                                            label = label,
                                            r = result.first,
                                            n = result.second,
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

@Composable
private fun CorrelationAxis() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("-1", style = MaterialTheme.typography.labelSmall, color = muted)
        Text(
            text = "0",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            textAlign = TextAlign.Center,
        )
        Text("+1", style = MaterialTheme.typography.labelSmall, color = muted)
    }
}

/** 一条相关性：标签 + -1..1 分歧条 + r/n。 */
@Composable
private fun CorrelationBar(
    label: String,
    r: Double?,
    n: Int,
) {
    val fraction = trendCorrelationFraction(r)
    val color = MaterialTheme.colorScheme.primary
    val track = trackSurfaceColor()
    val marker = MaterialTheme.colorScheme.onSurfaceVariant
    val suffix = if (r != null) {
        stringResource(R.string.trend_compare_r_compact, r, n)
    } else {
        stringResource(R.string.trend_compare_insufficient, n)
    }
    val description = if (r != null) {
        pluralStringResource(R.plurals.trend_correlation_a11y, n, label, r, n)
    } else {
        pluralStringResource(R.plurals.trend_correlation_insufficient_a11y, n, label, n)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = suffix,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .semantics { contentDescription = description },
        ) {
            val y = size.height / 2f
            drawLine(
                color = track,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            val center = size.width / 2f
            drawLine(
                color = marker.copy(alpha = 0.5f),
                start = Offset(center, y - 4.dp.toPx()),
                end = Offset(center, y + 4.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
            if (fraction != null) {
                val x = fraction * size.width
                drawLine(
                    color = color,
                    start = Offset(center, y),
                    end = Offset(x, y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = color,
                    radius = 4.dp.toPx(),
                    center = Offset(x, y),
                )
            }
        }
    }
}

@Composable
private fun compareFieldLabel(
    metric: hunoia.luno.config.model.records.TrendMetric,
    field: hunoia.luno.config.model.records.TrendField,
    index: Int,
    includeMetric: Boolean,
): String {
    val label = trendFieldLabel(metric, field, index)
    return if (includeMetric && label != metric.name) "${metric.name} · $label" else label
}
