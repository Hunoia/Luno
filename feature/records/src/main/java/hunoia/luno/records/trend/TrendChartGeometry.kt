package hunoia.luno.records.trend

import hunoia.luno.config.model.records.TrendSample
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt

/** 详情页可选的时间范围；`null` = 全部。 */
enum class TrendRange(val days: Int?) {
    DAYS_7(7),
    DAYS_30(30),
    DAYS_90(90),
    YEAR(365),
    ALL(null),
    ;

    companion object {
        val DEFAULT = DAYS_30
    }
}

private const val DayMillis = 24L * 60L * 60L * 1000L

/**
 * 视窗 `[startMillis, endMillis]`。
 *
 * - 固定范围以「现在」为右端，避免最近一次记录很旧时右侧留白一大截；
 *   用户手动把系统时间调早导致记录「在未来」时，右端跟着记录走。
 * - 「全部」以第一条 / 最后一条记录为边界，不把空白历史算进来。
 * - 单点（首尾相同）向两侧各扩半天，保证 x 归一化不除零、点落在中间。
 */
fun trendWindow(
    samples: List<TrendSample>,
    range: TrendRange,
    now: Long,
): LongRange {
    val first = samples.minOfOrNull { it.atMillis }
    val last = samples.maxOfOrNull { it.atMillis }
    val end = if (range.days == null) {
        last ?: now
    } else {
        max(now, last ?: now)
    }
    val start = when {
        range.days != null -> end - range.days * DayMillis
        first != null -> first
        else -> end - TrendRange.DEFAULT.days!! * DayMillis
    }
    return if (end > start) {
        start..end
    } else {
        (start - DayMillis / 2)..(end + DayMillis / 2)
    }
}

/** 图表上的一个点：坐标是 0..1 的比例，渲染端再乘画布尺寸。 */
data class TrendPlotPoint(
    val fractionX: Float,
    val fractionY: Float,
    val value: Double,
    val atMillis: Long,
    val backfilled: Boolean = false,
)

/** X 轴刻度：`fraction` 是 0..1 的位置。 */
data class TrendAxisTick(val fraction: Float, val label: String)

/** 只截取视窗内的样本（输入按时间升序）。 */
fun samplesInWindow(samples: List<TrendSample>, window: LongRange): List<TrendSample> = samples.filter { it.atMillis in window.first..window.last }

/**
 * 按像素桶做 min/max 降采样：每个桶保留最早的最小值点与最大值点（按时间排序）。
 *
 * 为什么是 min/max 而不是等距抽样：等距抽样会漏掉尖峰（例如一天内体重先掉后弹），
 * min/max 能把每个像素列的真实上下边界都保住。首尾点始终保留，保证线不断在视窗外。
 */
fun downsampleForWidth(
    samples: List<TrendSample>,
    window: LongRange,
    widthPx: Float,
    maxPoints: Int = 600,
): List<TrendSample> {
    if (samples.size <= maxPoints) return samples
    val span = (window.last - window.first).coerceAtLeast(1L)
    val buckets = widthPx.roundToInt().coerceIn(1, maxPoints / 2)
    val grouped = LinkedHashMap<Int, MutableList<TrendSample>>()
    samples.forEach { sample ->
        val index = (((sample.atMillis - window.first).toDouble() / span) * buckets)
            .toInt()
            .coerceIn(0, buckets - 1)
        grouped.getOrPut(index) { mutableListOf() } += sample
    }
    val result = ArrayList<TrendSample>(grouped.size * 2)
    grouped.values.forEach { bucket ->
        var minSample = bucket.first()
        var maxSample = bucket.first()
        bucket.forEach { sample ->
            if (sample.value < minSample.value) minSample = sample
            if (sample.value > maxSample.value) maxSample = sample
        }
        val picked = when {
            minSample === maxSample -> listOf(minSample)
            minSample.atMillis <= maxSample.atMillis -> listOf(minSample, maxSample)
            else -> listOf(maxSample, minSample)
        }
        picked.forEach { sample ->
            if (result.lastOrNull()?.atMillis != sample.atMillis || result.lastOrNull()?.value != sample.value) {
                result += sample
            }
        }
    }
    val first = samples.first()
    val last = samples.last()
    if (result.firstOrNull()?.atMillis != first.atMillis) result.add(0, first)
    if (result.lastOrNull()?.atMillis != last.atMillis) result += last
    return result
}

/** 一条线的绘制数据（多系列时每条线一份）。 */
data class TrendSeriesData(
    val points: List<TrendPlotPoint>,
    val visibleCount: Int,
    val targetValue: Double? = null,
)

/**
 * 一张图的绘制数据（可多系列）。
 *
 * 所有系列共享同一套 X 视窗（[spanMillis]）与 Y 边界（[valueMin] / [valueMax]）：
 * 一个指标里的几个字段同量纲，必须同轴同界，否则各条线各自拉伸到满幅就看不出差别。
 * 目标值也参与 Y 边界，避免目标线画到画布外。
 */
data class TrendChartLayout(
    val series: List<TrendSeriesData>,
    val valueMin: Double,
    val valueMax: Double,
    val axisTicks: List<TrendAxisTick>,
    val spanMillis: Long,
) {
    val hasData: Boolean get() = series.any { it.points.isNotEmpty() }

    fun targetFractionY(value: Double): Float {
        val span = (valueMax - valueMin).coerceAtLeast(1e-9)
        return ((valueMax - value) / span).toFloat().coerceIn(0f, 1f)
    }
}

/**
 * 构建多系列图表数据。
 *
 * @param widthPx 画布宽度，用于决定降采样桶数；传 0 时按 [defaultWidthPx] 处理。
 */
fun buildTrendChartLayout(
    seriesSamples: List<List<TrendSample>>,
    range: TrendRange,
    now: Long,
    targets: List<Double?> = emptyList(),
    widthPx: Float,
    zone: ZoneId = ZoneId.systemDefault(),
    defaultWidthPx: Float = 360f,
): TrendChartLayout {
    val ordered = seriesSamples.map { list -> list.sortedBy { it.atMillis } }
    val window = trendWindow(ordered.flatten(), range, now)
    val span = (window.last - window.first).coerceAtLeast(1L)
    val ticks = trendAxisTicks(window, zone)
    val visiblePerSeries = ordered.map { samplesInWindow(it, window) }
    if (visiblePerSeries.all { it.isEmpty() }) {
        return TrendChartLayout(
            series = ordered.mapIndexed { index, _ ->
                TrendSeriesData(points = emptyList(), visibleCount = 0, targetValue = targets.getOrNull(index))
            },
            valueMin = 0.0,
            valueMax = 1.0,
            axisTicks = ticks,
            spanMillis = span,
        )
    }
    var minValue = Double.POSITIVE_INFINITY
    var maxValue = Double.NEGATIVE_INFINITY
    visiblePerSeries.flatten().forEach { sample ->
        minValue = min(minValue, sample.value)
        maxValue = max(maxValue, sample.value)
    }
    targets.filterNotNull().forEach { target ->
        minValue = min(minValue, target)
        maxValue = max(maxValue, target)
    }
    if (!minValue.isFinite()) minValue = 0.0
    if (!maxValue.isFinite()) maxValue = 1.0
    if (minValue == maxValue) {
        // 全平的一组值 / 只有一个点：给一个对称的展示区间，避免除零。
        val margin = max(abs(minValue) * 0.05, 1.0)
        minValue -= margin
        maxValue += margin
    } else {
        val margin = (maxValue - minValue) * 0.08
        minValue -= margin
        maxValue += margin
    }
    val valueSpan = (maxValue - minValue).coerceAtLeast(1e-9)
    val effectiveWidth = if (widthPx > 0f) widthPx else defaultWidthPx
    val series = visiblePerSeries.mapIndexed { index, visible ->
        val sampled = downsampleForWidth(
            samples = visible,
            window = window,
            widthPx = effectiveWidth,
        )
        TrendSeriesData(
            points = sampled.map { sample ->
                TrendPlotPoint(
                    fractionX = ((sample.atMillis - window.first).toDouble() / span).toFloat().coerceIn(0f, 1f),
                    fractionY = ((maxValue - sample.value) / valueSpan).toFloat().coerceIn(0f, 1f),
                    value = sample.value,
                    atMillis = sample.atMillis,
                    backfilled = sample.backfilled,
                )
            },
            visibleCount = visible.size,
            targetValue = targets.getOrNull(index),
        )
    }
    return TrendChartLayout(
        series = series,
        valueMin = minValue,
        valueMax = maxValue,
        axisTicks = ticks,
        spanMillis = span,
    )
}

/** X 轴 4 个刻度（含两端）。跨度短到同一天时显示时刻，跨年时显示年月。 */
fun trendAxisTicks(
    window: LongRange,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TrendAxisTick> {
    val span = window.last - window.first
    val formatter = when {
        span <= 36L * 60 * 60 * 1000 -> DateTimeFormatter.ofPattern("HH:mm")
        span <= 120 * DayMillis -> DateTimeFormatter.ofPattern("MM-dd")
        else -> DateTimeFormatter.ofPattern("yyyy-MM")
    }
    val fractions = listOf(0f, 1f / 3f, 2f / 3f, 1f)
    return fractions.map { fraction ->
        val millis = window.first + (span * fraction).toLong()
        val label = Instant.ofEpochMilli(millis).atZone(zone).format(formatter)
        TrendAxisTick(fraction, label)
    }
}

/**
 * 十字线读数的时刻标签：跨度短到同一天显示时刻，跨天补月-日，跨年补年份。
 *
 * 与 [trendAxisTicks] 同一套分档，保证 X 轴刻度和读数标签不会一个显示「1/2」另一个显示「01-02」。
 */
fun trendPointTimeLabel(
    atMillis: Long,
    spanMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val formatter = when {
        spanMillis <= 36L * 60 * 60 * 1000 -> DateTimeFormatter.ofPattern("HH:mm")
        spanMillis <= 120 * DayMillis -> DateTimeFormatter.ofPattern("MM-dd HH:mm")
        else -> DateTimeFormatter.ofPattern("yyyy-MM-dd")
    }
    return Instant.ofEpochMilli(atMillis).atZone(zone).format(formatter)
}

// ---------- 展示格式 ----------

/** 按小数位格式化数值；四舍五入用于展示，不改写已存记录。 */
fun formatTrendValue(value: Double, decimals: Int, locale: java.util.Locale = java.util.Locale.getDefault()): String {
    val digits = decimals.coerceIn(0, 4)
    return String.format(locale, "%.${digits}f", value)
}

/**
 * 变化值：正数带 `+`，四舍五入后为 0 时统一显示 `0`（避免 `-0.0`）。
 */
fun formatTrendDelta(delta: Double, decimals: Int, locale: java.util.Locale = java.util.Locale.getDefault()): String {
    val digits = decimals.coerceIn(0, 4)
    val factor = Math.pow(10.0, digits.toDouble())
    val rounded = round(delta * factor) / factor
    val text = formatTrendValue(abs(rounded), digits, locale)
    val sign = when {
        rounded > 0 -> "+"
        rounded < 0 -> "-"
        else -> ""
    }
    return sign + text
}

/**
 * 保存时按指标小数位四舍五入。之后再展示 / 统计都用这个值，
 * 避免「输入 70.04、界面显示 70.0、目标判断却按 70.04」的口径分裂。
 */
fun roundTrendValue(value: Double, decimals: Int): Double {
    val digits = decimals.coerceIn(0, 4)
    val factor = Math.pow(10.0, digits.toDouble())
    return round(value * factor) / factor
}
