package hunoia.luno.records.trend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.EntrySample
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ShapeRole
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.UiAppearance
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlin.math.abs

/** 折线图自绘几何：集中声明，避免 Canvas 调用点散落裸 dp（ui-guidelines §1.2 自绘区）。 */
private val ChartAxisLabelGap = 4.dp
private val ChartGridStroke = 1.dp
private val ChartDashLong = 8.dp
private val ChartDashShort = 6.dp
private val ChartTargetDash = 5.dp
private val ChartTargetGap = 4.dp
private val ChartLineStroke = 2.dp
private val ChartPointRadius = 3.dp
private val ChartPointRingStroke = 1.5.dp
private val ChartPointCoreRadius = 1.1.dp
private val ChartLastGlowRadius = 6.dp
private val ChartLastDotRadius = 3.4.dp
private val ChartAxisTopGap = 2.dp
private val ChartLabelGap = 2.dp
private val ChartReadoutGap = 8.dp
private val ChartReadoutDotRadius = 5.dp
private val ChartSinglePointRadius = 2.dp
private val ChartTooltipGap = 10.dp

/** 一条折线：一个字段的样本 + 颜色 + 可选目标。 */
data class TrendSeries(
    val samples: List<EntrySample>,
    val color: Color,
    val label: String = "",
    val target: Double? = null,
)

/**
 * 多系列折线色：第 0 条用指标本色，后面的沿明度轴拉开。
 *
 * 亮色主题往黑压暗、暗色主题往白提亮，只动明度不动色相：同一指标的几个字段用同族颜色，
 * 读图时「谁是谁」靠图例 + 深浅，不靠红绿对照（红绿已经在涨跌语义里被占用）。
 */
fun trendSeriesColor(base: Color, index: Int, count: Int, dark: Boolean = false): Color {
    if (count <= 1 || index <= 0) return base
    val step = 0.6f / (count - 1)
    val amount = (step * index).coerceIn(0f, 0.6f) * 0.55f
    return lerp(base, if (dark) Color.White else Color.Black, amount)
}

/** 十字线命中的点：该点 + 所属系列下标。 */
private data class TrendNearestPoint(val seriesIndex: Int, val point: TrendPlotPoint)

/**
 * 趋势折线图（可多系列）。
 *
 * X 轴按真实时间线性映射（不是等距索引），所以记录稀疏的区间自然留白、密集区间自然变紧；
 * 视觉上的「短横轴」由 [range] 切换，长范围的性能由 [buildTrendChartLayout] 的像素桶降采样保证。
 * 所有点用一条折线连接：缺记录只代表没测量，不代表数值归零。
 *
 * 交互：按下 / 横向拖动出十字线读某条记录的值，松手消失；竖向拖动交给外层列表滚动。
 * 只有一条记录时画水平参考线 + 单点，不再是一张空白图。
 *
 * @param onShowAll 当前范围内没有记录但历史有数据时的「查看全部」去向。
 */
@Composable
fun EntrySeriesChart(
    series: List<TrendSeries>,
    decimals: Int,
    unit: String,
    range: TrendRange,
    modifier: Modifier = Modifier,
    onShowAll: (() -> Unit)? = null,
    /** 目标线文案（「目标」/「上限」：越低越好的指标写上限）。 */
    targetLabelRes: Int = R.string.trend_chart_target,
) {
    val now = remember(series, range) { System.currentTimeMillis() }
    val measurer = rememberTextMeasurer()
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = onSurfaceVariant)
    val chipColor = trackSurfaceColor()
    val emptyText = stringResource(R.string.trend_detail_no_entries)
    val emptyRangeText = stringResource(R.string.trend_chart_empty_range)
    val showAllLabel = stringResource(R.string.trend_range_all)
    // 文本样式在组合态解析；Canvas 的 DrawScope 里不能再调用 @Composable。
    val readoutBodyStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    val readoutSubStyle = MaterialTheme.typography.labelSmall.copy(color = onSurfaceVariant)

    BoxWithConstraints(modifier) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val layout = remember(series, range, widthPx, now) {
            buildTrendChartLayout(
                seriesSamples = series.map { it.samples },
                range = range,
                now = now,
                targets = series.map { it.target },
                widthPx = widthPx,
            )
        }
        if (!layout.hasData) {
            val hasHistory = series.any { it.samples.isNotEmpty() }
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (hasHistory) emptyRangeText else emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = onSurfaceVariant,
                )
                if (hasHistory && onShowAll != null) {
                    PressTextButton(onClick = onShowAll) {
                        Text(showAllLabel)
                    }
                }
            }
            return@BoxWithConstraints
        }

        // Y 轴 3 个刻度（上 / 中 / 下）；左留白按实测标签宽度算，fontScale 变大时不压进绘图区。
        val yTickValues = remember(layout.valueMin, layout.valueMax) {
            listOf(layout.valueMax, (layout.valueMax + layout.valueMin) / 2.0, layout.valueMin)
        }
        val yTickLayouts = remember(yTickValues, decimals, unit, axisStyle) {
            yTickValues.map { value -> measurer.measure(formatTrendValue(value, decimals) + unit, axisStyle) }
        }
        val yLabelWidth = yTickLayouts.maxOf { it.size.width }.toFloat()
        val labelGap = with(LocalDensity.current) { TileInnerPadding.toPx() }
        val leftInset = yLabelWidth + labelGap
        val xTickLayouts = remember(layout.axisTicks, axisStyle) {
            layout.axisTicks.map { tick -> measurer.measure(tick.label, axisStyle) }
        }
        val xLabelHeight = xTickLayouts.maxOfOrNull { it.size.height }?.toFloat() ?: 0f
        val bottomInset = xLabelHeight + with(LocalDensity.current) { ChartAxisLabelGap.toPx() }
        val colors = series.map { it.color }
        val lineColor = colors.firstOrNull() ?: onSurfaceVariant
        val drawFill = series.size == 1
        val targetLabels = series.map { item ->
            item.target?.let { target ->
                stringResource(targetLabelRes, formatTrendValue(target, decimals) + unit)
            }
        }

        val visibleWindow = remember(series, range, now) {
            trendWindow(series.flatMap { it.samples }, range, now)
        }
        val visibleSamples = remember(series, visibleWindow) {
            series.flatMap { it.samples }.filter { it.atMillis in visibleWindow.first..visibleWindow.last }
        }
        val visibleCount = remember(visibleSamples) {
            visibleSamples.map { it.atMillis }.distinct().size
        }
        val latestValue = visibleSamples.maxByOrNull { it.atMillis }?.value
        val description = pluralStringResource(
            R.plurals.trend_chart_description,
            visibleCount,
            latestValue?.let { formatTrendValue(it, decimals) + unit } ?: emptyText,
            visibleCount,
        )

        var scrubFraction by remember(series, range) { mutableStateOf<Float?>(null) }

        val chartModifier = Modifier
            .fillMaxSize()
            .pointerInput(layout, leftInset, bottomInset) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun fractionOf(x: Float): Float {
                        val plotWidth = (size.width - leftInset).coerceAtLeast(1f)
                        return ((x - leftInset) / plotWidth).coerceIn(0f, 1f)
                    }
                    scrubFraction = fractionOf(down.position.x)
                    var totalDx = 0f
                    var totalDy = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        totalDx += abs(delta.x)
                        totalDy += abs(delta.y)
                        // 竖向为主 → 让外层列表滚动，不抢手势。
                        if (totalDy > totalDx && totalDy > viewConfiguration.touchSlop) break
                        scrubFraction = fractionOf(change.position.x)
                    }
                    scrubFraction = null
                }
            }
            .semantics { contentDescription = description }

        Canvas(chartModifier) {
            val plotWidth = (size.width - leftInset).coerceAtLeast(1f)
            val plotHeight = (size.height - bottomInset).coerceAtLeast(1f)
            val plotLeft = leftInset
            val plotRight = plotLeft + plotWidth
            val plotBottom = plotHeight

            // 网格 + Y 轴标签（三档，与网格线同高）。
            yTickLayouts.forEachIndexed { index, textLayout ->
                val fraction = index / (yTickLayouts.size - 1).toFloat()
                val y = fraction * plotHeight
                drawLine(
                    color = onSurfaceVariant.copy(alpha = 0.10f),
                    start = Offset(plotLeft, y),
                    end = Offset(plotRight, y),
                    strokeWidth = ChartGridStroke.toPx(),
                )
                val labelX = (plotLeft - labelGap - textLayout.size.width).coerceAtLeast(0f)
                val labelY = (y - textLayout.size.height / 2f)
                    .coerceIn(0f, (plotHeight - textLayout.size.height).coerceAtLeast(0f))
                drawText(textLayoutResult = textLayout, topLeft = Offset(labelX, labelY))
            }

            // 0 线：归一化对比、差值字段都靠它判断「在基准之上还是之下」。
            // 只有 0 落在当前 Y 范围内才画，普通体重曲线不会被多画一条线。
            if (layout.valueMin < 0.0 && layout.valueMax > 0.0) {
                val zeroY = layout.targetFractionY(0.0) * plotHeight
                drawLine(
                    color = onSurfaceVariant.copy(alpha = 0.28f),
                    start = Offset(plotLeft, zeroY),
                    end = Offset(plotRight, zeroY),
                    strokeWidth = ChartGridStroke.toPx(),
                )
            }

            // 目标线：<=2 个字段全画，多于 2 个只画主字段，避免横线糊成一片。
            val targetSeries = series.mapIndexedNotNull { index, item -> item.target?.let { index to it } }
            targetSeries.take(if (targetSeries.size <= 2) targetSeries.size else 1).forEach { (index, target) ->
                val color = colors.getOrElse(index) { lineColor }
                val targetY = layout.targetFractionY(target) * plotHeight
                drawLine(
                    color = color.copy(alpha = 0.55f),
                    start = Offset(plotLeft, targetY),
                    end = Offset(plotRight, targetY),
                    strokeWidth = ChartGridStroke.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(ChartDashLong.toPx(), ChartDashShort.toPx())),
                )
                drawTargetLabel(
                    label = targetLabels.getOrNull(index).orEmpty(),
                    targetY = targetY,
                    plotLeft = plotLeft,
                    plotRight = plotRight,
                    barTop = 0f,
                    measurer = measurer,
                    style = axisStyle.copy(color = color.copy(alpha = 0.9f)),
                )
            }

            layout.series.forEachIndexed { index, seriesData ->
                val color = colors.getOrElse(index) { lineColor }
                if (seriesData.points.isEmpty()) return@forEachIndexed
                val offsets = seriesData.points.map {
                    Offset(plotLeft + it.fractionX * plotWidth, it.fractionY * plotHeight)
                }
                if (offsets.size == 1) {
                    // 单点：先画一条水平参考线，再画点；否则一条记录的用户只看到空白。
                    val only = offsets.first()
                    drawLine(
                        color = color.copy(alpha = 0.35f),
                        start = Offset(plotLeft, only.y),
                        end = Offset(plotRight, only.y),
                        strokeWidth = ChartGridStroke.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(ChartTargetDash.toPx(), ChartTargetGap.toPx())),
                    )
                } else {
                    val linePath = Path().apply {
                        moveTo(offsets.first().x, offsets.first().y)
                        offsets.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    if (drawFill) {
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(offsets.last().x, plotHeight)
                            lineTo(offsets.first().x, plotHeight)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(color.copy(alpha = 0.22f), color.copy(alpha = 0f)),
                                startY = 0f,
                                endY = plotHeight,
                            ),
                        )
                    }
                    drawPath(
                        path = linePath,
                        color = color,
                        style = Stroke(
                            width = ChartLineStroke.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
                // 点太多时只留首尾，避免变成一条毛边；短范围保留每个真实记录点。
                val dots = if (offsets.size <= 80) {
                    seriesData.points.zip(offsets)
                } else {
                    listOf(seriesData.points.first() to offsets.first(), seriesData.points.last() to offsets.last())
                }
                dots.forEach { (point, center) ->
                    if (point.backfilled) {
                        // 补录：空心点，和当场记录区分。
                        drawCircle(
                            color = color,
                            radius = ChartPointRadius.toPx(),
                            center = center,
                            style = Stroke(width = ChartPointRingStroke.toPx()),
                        )
                    } else {
                        drawCircle(color = color, radius = ChartPointRadius.toPx(), center = center)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = ChartPointCoreRadius.toPx(),
                            center = center,
                        )
                    }
                }
                // 末点额外强调：外圈用系列色，内圈用画布底色。
                val last = offsets.last()
                drawCircle(color = color.copy(alpha = 0.25f), radius = ChartLastGlowRadius.toPx(), center = last)
                drawCircle(color = color, radius = ChartLastDotRadius.toPx(), center = last)
            }

            // X 轴标签：按实测高度贴底，居中夹在绘图区内。
            layout.axisTicks.forEachIndexed { index, tick ->
                val textLayout = xTickLayouts[index]
                val x = (plotLeft + tick.fraction * plotWidth - textLayout.size.width / 2f)
                    .coerceIn(plotLeft, (plotRight - textLayout.size.width).coerceAtLeast(plotLeft))
                drawText(
                    textLayoutResult = textLayout,
                    topLeft = Offset(x, plotBottom + ChartAxisTopGap.toPx()),
                )
            }

            // 单系列时给末点补一个数值标签；多系列各标各的会叠在一起，读数交给十字线。
            if (series.size == 1) {
                val lastPoint = layout.series.firstOrNull()?.points?.lastOrNull()
                if (lastPoint != null) {
                    val textLayout = measurer.measure(
                        formatTrendValue(lastPoint.value, decimals) + unit,
                        axisStyle.copy(color = lineColor),
                    )
                    val anchorX = plotLeft + lastPoint.fractionX * plotWidth
                    val anchorY = lastPoint.fractionY * plotHeight
                    val x = (anchorX - textLayout.size.width)
                        .coerceIn(plotLeft, (plotRight - textLayout.size.width).coerceAtLeast(plotLeft))
                    val y = (anchorY - textLayout.size.height - ChartReadoutGap.toPx())
                        .coerceIn(0f, (plotHeight - textLayout.size.height).coerceAtLeast(0f))
                    drawText(textLayoutResult = textLayout, topLeft = Offset(x, y))
                }
            }

            val fraction = scrubFraction
            if (fraction != null) {
                val nearest = nearestTrendPoint(layout, fraction)
                if (nearest != null) {
                    val anchor = nearest.point
                    val x = plotLeft + anchor.fractionX * plotWidth
                    val y = anchor.fractionY * plotHeight
                    drawLine(
                        color = onSurfaceVariant.copy(alpha = 0.55f),
                        start = Offset(x, 0f),
                        end = Offset(x, plotBottom),
                        strokeWidth = ChartGridStroke.toPx(),
                    )
                    // 同一时刻的其他系列也一起标出来（多字段记录共用同一个时间戳）。
                    layout.series.forEachIndexed { index, seriesData ->
                        val point = seriesData.points.firstOrNull { it.atMillis == anchor.atMillis }
                            ?: seriesData.points.minByOrNull { abs(it.fractionX - anchor.fractionX) }
                            ?: return@forEachIndexed
                        val color = colors.getOrElse(index) { lineColor }
                        drawCircle(
                            color = chipColor,
                            radius = ChartReadoutDotRadius.toPx(),
                            center = Offset(plotLeft + point.fractionX * plotWidth, point.fractionY * plotHeight),
                        )
                        drawCircle(
                            color = color,
                            radius = ChartPointRadius.toPx(),
                            center = Offset(plotLeft + point.fractionX * plotWidth, point.fractionY * plotHeight),
                        )
                    }
                    val timeText = trendPointTimeLabel(anchor.atMillis, layout.spanMillis)
                    val valueText = layout.series.mapIndexedNotNull { index, seriesData ->
                        val point = seriesData.points.firstOrNull { it.atMillis == anchor.atMillis }
                            ?: return@mapIndexedNotNull null
                        val name = series.getOrNull(index)?.label?.takeIf { it.isNotBlank() } ?: "#${index + 1}"
                        "$name ${formatTrendValue(point.value, decimals)}$unit"
                    }.joinToString(" · ")
                    drawScrubReadout(
                        timeText = timeText,
                        valueText = valueText,
                        anchorX = x,
                        anchorY = y,
                        plotLeft = plotLeft,
                        plotRight = plotRight,
                        plotHeight = plotBottom,
                        measurer = measurer,
                        bodyStyle = readoutBodyStyle,
                        subStyle = readoutSubStyle,
                        background = chipColor,
                    )
                }
            }
        }
    }
}

/** 列表 / 面板部件用的小曲线：不画坐标轴、目标和网格，只保留走势。 */
@Composable
fun TrendMiniChart(
    samples: List<EntrySample>,
    color: Color,
    modifier: Modifier = Modifier,
    range: TrendRange = TrendRange.ALL,
) {
    val now = remember(samples, range) { System.currentTimeMillis() }
    BoxWithConstraints(modifier) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val layout = remember(samples, range, widthPx, now) {
            buildTrendChartLayout(
                seriesSamples = listOf(samples),
                range = range,
                now = now,
                widthPx = widthPx,
            )
        }
        if (!layout.hasData) return@BoxWithConstraints
        val data = layout.series.first()
        Canvas(Modifier.fillMaxSize()) {
            val offsets = data.points.map {
                Offset(it.fractionX * size.width, it.fractionY * size.height)
            }
            if (offsets.size >= 2) {
                val path = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    offsets.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(
                        width = ChartPointRingStroke.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
            drawCircle(color = color, radius = ChartSinglePointRadius.toPx(), center = offsets.last())
        }
    }
}

/**
 * 卡片用的 sparkline：面积渐变 + 目标虚线 + 末点；不画坐标轴、网格与十字线。
 *
 * 单点时画水平参考线 + 点（不伪造趋势）；目标值参与 Y 轴范围，避免虚线画到画布外。
 * 图表本身是装饰性图形，读数由调用方的 [contentDescription] 与独立文字承担。
 */
@Composable
fun EntrySparkline(
    samples: List<EntrySample>,
    color: Color,
    modifier: Modifier = Modifier,
    target: Double? = null,
    range: TrendRange = TrendRange.ALL,
    contentDescription: String? = null,
    decimals: Int = 0,
    unit: String = "",
) {
    val now = remember(samples, range) { System.currentTimeMillis() }
    val measurer = rememberTextMeasurer()
    val targetStyle = MaterialTheme.typography.labelSmall.copy(color = color.copy(alpha = 0.9f))
    val targetLabel = target?.let {
        stringResource(R.string.trend_chart_target, formatTrendValue(it, decimals) + unit)
    }
    val targetTextLayout = remember(targetLabel, targetStyle, measurer) {
        targetLabel?.let { measurer.measure(it, targetStyle) }
    }
    BoxWithConstraints(modifier) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val layout = remember(samples, range, widthPx, now, target) {
            buildTrendChartLayout(
                seriesSamples = listOf(samples),
                range = range,
                now = now,
                targets = listOf(target),
                widthPx = widthPx,
            )
        }
        if (!layout.hasData) return@BoxWithConstraints
        val data = layout.series.first()
        val semanticsModifier = if (contentDescription != null) {
            Modifier.semantics { this.contentDescription = contentDescription }
        } else {
            Modifier
        }
        Canvas(Modifier.fillMaxSize().then(semanticsModifier)) {
            val offsets = data.points.map {
                Offset(it.fractionX * size.width, it.fractionY * size.height)
            }
            if (offsets.size >= 2) {
                val line = Path().apply {
                    moveTo(offsets.first().x, offsets.first().y)
                    offsets.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(offsets.last().x, size.height)
                    lineTo(offsets.first().x, size.height)
                    close()
                }
                drawPath(
                    path = fill,
                    brush = Brush.verticalGradient(
                        listOf(color.copy(alpha = 0.26f), color.copy(alpha = 0f)),
                        startY = 0f,
                        endY = size.height,
                    ),
                )
                drawPath(
                    path = line,
                    color = color,
                    style = Stroke(
                        width = ChartLineStroke.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            } else {
                // 单点：先画水平参考线，再画点；不连出一条假趋势。
                val only = offsets.first()
                drawLine(
                    color = color.copy(alpha = 0.35f),
                    start = Offset(0f, only.y),
                    end = Offset(size.width, only.y),
                    strokeWidth = ChartGridStroke.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(ChartTargetDash.toPx(), ChartTargetGap.toPx())),
                )
            }
            if (target != null) {
                val y = layout.targetFractionY(target) * size.height
                drawLine(
                    color = color.copy(alpha = 0.5f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = ChartGridStroke.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(ChartDashLong.toPx(), ChartDashShort.toPx())),
                )
                targetTextLayout?.let { textLayout ->
                    val x = (size.width - textLayout.size.width).coerceAtLeast(0f)
                    val labelY = (y - textLayout.size.height - ChartLabelGap.toPx()).coerceAtLeast(0f)
                    drawText(textLayoutResult = textLayout, topLeft = Offset(x, labelY))
                }
            }
            val last = offsets.last()
            drawCircle(color = color.copy(alpha = 0.22f), radius = ChartLastGlowRadius.toPx(), center = last)
            drawCircle(color = color, radius = ChartLastDotRadius.toPx(), center = last)
        }
    }
}

/** 最近点：跨所有系列按 X 比例找；同一时刻多系列由调用方再对齐。 */
private fun nearestTrendPoint(layout: TrendChartLayout, fraction: Float): TrendNearestPoint? {
    var best: TrendNearestPoint? = null
    var bestDistance = Float.MAX_VALUE
    layout.series.forEachIndexed { index, seriesData ->
        seriesData.points.forEach { point ->
            val distance = abs(point.fractionX - fraction)
            if (distance < bestDistance) {
                bestDistance = distance
                best = TrendNearestPoint(index, point)
            }
        }
    }
    return best
}

private fun DrawScope.drawTargetLabel(
    label: String,
    targetY: Float,
    plotLeft: Float,
    plotRight: Float,
    barTop: Float,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val layout = measurer.measure(label, style)
    val x = (plotRight - layout.size.width).coerceAtLeast(plotLeft)
    val y = (targetY - layout.size.height - ChartLabelGap.toPx()).coerceIn(barTop, targetY)
    drawText(textLayoutResult = layout, topLeft = Offset(x, y))
}

/** 十字线读数卡：两行文字 + 圆角底，位置夹在绘图区内，不越界。 */
private fun DrawScope.drawScrubReadout(
    timeText: String,
    valueText: String,
    anchorX: Float,
    anchorY: Float,
    plotLeft: Float,
    plotRight: Float,
    plotHeight: Float,
    measurer: TextMeasurer,
    bodyStyle: TextStyle,
    subStyle: TextStyle,
    background: Color,
) {
    if (valueText.isBlank()) return
    val subLayout = measurer.measure(timeText, subStyle)
    val bodyLayout = measurer.measure(valueText, bodyStyle)
    val padding = CardInnerSpacing.toPx()
    val gap = TileInnerPadding.toPx()
    val width = maxOf(subLayout.size.width, bodyLayout.size.width).toFloat() + padding * 2
    val height = subLayout.size.height + bodyLayout.size.height + gap + padding * 2
    val x = (anchorX - width / 2f).coerceIn(plotLeft, (plotRight - width).coerceAtLeast(plotLeft))
    val above = anchorY - height - ChartTooltipGap.toPx()
    val y = if (above >= 0f) above else (anchorY + ChartTooltipGap.toPx()).coerceAtMost(plotHeight - height)
    drawRoundRect(
        color = background,
        topLeft = Offset(x, y),
        size = Size(width, height),
        cornerRadius = CornerRadius(UiAppearance.resolvedRadius(ShapeRole.Compact).dp.toPx()),
    )
    drawText(subLayout, topLeft = Offset(x + padding, y + padding))
    drawText(bodyLayout, topLeft = Offset(x + padding, y + padding + subLayout.size.height + gap))
}
