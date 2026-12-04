package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 一个字段的派生统计。纯函数，供列表 / 详情 / 部件共用。
 *
 * 「较 7 天前」相对**今天**：取 `day <= today − 7` 的最后一条；若最新一条本身已经
 * 是 7 天前的数据，则没有「最近值 vs 7 天前」的意义，返回 null。不再拿最后一条
 * 记录的前 7 天冒充。
 */
@Keep
data class TrendFieldStats(
    val latest: Double?,
    val latestAtMillis: Long?,
    val previous: Double?,
    val deltaFromPrevious: Double?,
    val sevenDayBaseline: Double?,
    val deltaFromSevenDays: Double?,
    val thirtyDayBaseline: Double?,
    val deltaFromThirtyDays: Double?,
    val average: Double?,
    val median: Double?,
    val min: Double?,
    val max: Double?,
    val stdDev: Double?,
    /** 线性回归斜率：值 / 天；样本不足或 x 无变化时为 null。 */
    val slopePerDay: Double?,
    /** `最新值 − 目标值`；没有目标时为 null。 */
    val distanceToTarget: Double?,
    /** 按目标方向是否已达标；没有目标 / 中立方向时为 null。 */
    val goalReached: Boolean?,
    /** 达标样本数 / 全部样本数；没有目标 / 中立方向时为 null。 */
    val goalHitRate: Double?,
    val sampleCount: Int,
) {
    val hasData: Boolean get() = sampleCount > 0
}

/**
 * 计算一个字段的统计。
 *
 * [todayEpochDay] 是本地日期的 epochDay，用于 7/30 天基线；统计范围由调用方先过滤
 * （详情页跟随范围 chip，中心卡片传全部）。
 */
fun trendFieldStats(
    samples: List<TrendSample>,
    target: Double?,
    direction: TrendGoalDirection,
    todayEpochDay: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): TrendFieldStats {
    if (samples.isEmpty()) {
        return TrendFieldStats(
            latest = null,
            latestAtMillis = null,
            previous = null,
            deltaFromPrevious = null,
            sevenDayBaseline = null,
            deltaFromSevenDays = null,
            thirtyDayBaseline = null,
            deltaFromThirtyDays = null,
            average = null,
            median = null,
            min = null,
            max = null,
            stdDev = null,
            slopePerDay = null,
            distanceToTarget = null,
            goalReached = null,
            goalHitRate = null,
            sampleCount = 0,
        )
    }
    val ordered = samples.sortedBy { it.atMillis }
    val latest = ordered.last()
    val previous = ordered.getOrNull(ordered.lastIndex - 1)
    val latestDay = epochDayOf(latest.atMillis, zone)
    val baseline7 = baselineFor(ordered, todayEpochDay - 7, latestDay, zone)
    val baseline30 = baselineFor(ordered, todayEpochDay - 30, latestDay, zone)
    val values = ordered.map { it.value }
    val average = values.average()
    val median = medianOf(values)
    val min = values.minOrNull()
    val max = values.maxOrNull()
    val stdDev = stdDevOf(values, average)
    val slope = slopePerDay(ordered, zone)
    val distance = target?.let { latest.value - it }
    val reached = reached(latest.value, target, direction)
    val hitRate = if (target == null || direction == TrendGoalDirection.NEUTRAL) {
        null
    } else {
        values.count { reached(it, target, direction) == true }.toDouble() / values.size
    }
    return TrendFieldStats(
        latest = latest.value,
        latestAtMillis = latest.atMillis,
        previous = previous?.value,
        deltaFromPrevious = previous?.let { latest.value - it.value },
        sevenDayBaseline = baseline7?.value,
        deltaFromSevenDays = baseline7?.let { latest.value - it.value },
        thirtyDayBaseline = baseline30?.value,
        deltaFromThirtyDays = baseline30?.let { latest.value - it.value },
        average = average,
        median = median,
        min = min,
        max = max,
        stdDev = stdDev,
        slopePerDay = slope,
        distanceToTarget = distance,
        goalReached = reached,
        goalHitRate = hitRate,
        sampleCount = ordered.size,
    )
}

/** 便捷入口：一个指标的所有字段统计。 */
fun trendMetricStats(
    metric: TrendMetric,
    entries: List<TrendEntry>,
    todayEpochDay: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Map<String, TrendFieldStats> = metric.fields.associate { field ->
    field.id to trendFieldStats(
        samples = metric.samplesFor(entries, field),
        target = field.target,
        direction = field.goalDirection,
        todayEpochDay = todayEpochDay,
        zone = zone,
    )
}

/** 本地日期（epochDay）；趋势图与「当天是否已记录」判断共用。 */
fun epochDayOf(
    atMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long = Instant
    .ofEpochMilli(atMillis)
    .atZone(zone)
    .toLocalDate()
    .toEpochDay()

/** 指定本地日期是否已有记录。 */
fun hasEntryOn(
    entries: List<TrendEntry>,
    day: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean = entries.any { epochDayOf(it.atMillis, zone) == day }

/** 最新一条记录是否落在 [day]。 */
fun hasEntryOn(metric: TrendMetric, entries: List<TrendEntry>, day: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean = hasEntryOn(entries, day, zone)

/** 序列在 [day] 及之前最后一条的基准；最新一条已经早于 cutoff 时不拿它自己当基线。 */
private fun baselineFor(
    samples: List<TrendSample>,
    cutoffDay: Long,
    latestDay: Long,
    zone: ZoneId,
): TrendSample? {
    if (latestDay <= cutoffDay) return null
    return samples.lastOrNull { epochDayOf(it.atMillis, zone) <= cutoffDay }
}

private fun reached(
    value: Double,
    target: Double?,
    direction: TrendGoalDirection,
): Boolean? {
    if (target == null || direction == TrendGoalDirection.NEUTRAL) return null
    return when (direction) {
        TrendGoalDirection.LOWER_IS_BETTER -> value <= target
        TrendGoalDirection.HIGHER_IS_BETTER -> value >= target
        TrendGoalDirection.NEUTRAL -> null
    }
}

private fun medianOf(values: List<Double>): Double {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 0) {
        (sorted[mid - 1] + sorted[mid]) / 2.0
    } else {
        sorted[mid]
    }
}

private fun stdDevOf(values: List<Double>, average: Double): Double {
    if (values.size <= 1) return 0.0
    val variance = values.sumOf { (it - average) * (it - average) } / values.size
    return sqrt(variance)
}

private fun slopePerDay(
    samples: List<TrendSample>,
    zone: ZoneId,
): Double? {
    if (samples.size < 2) return null
    val firstDay = epochDayOf(samples.first().atMillis, zone)
    val points = samples.map { sample ->
        (epochDayOf(sample.atMillis, zone) - firstDay).toDouble() to sample.value
    }
    val meanX = points.map { it.first }.average()
    val meanY = points.map { it.second }.average()
    var numerator = 0.0
    var denominator = 0.0
    points.forEach { (x, y) ->
        numerator += (x - meanX) * (y - meanY)
        denominator += (x - meanX) * (x - meanX)
    }
    if (denominator == 0.0 || abs(numerator) < 1e-12) return if (denominator == 0.0) null else 0.0
    return numerator / denominator
}
