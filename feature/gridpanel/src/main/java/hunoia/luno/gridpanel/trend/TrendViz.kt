package hunoia.luno.gridpanel.trend

/**
 * 范围条的横向几何：0f = 最小值端，1f = 最大值端。
 *
 * 统计数字本身仍由 `TrendFieldStats` 提供，这里只负责「画在哪」，
 * 因此可以脱离 Compose 在纯 JVM 单测里验证。
 */
data class TrendBandGeometry(
    val average: Float,
    val latest: Float,
    val target: Float?,
)

/**
 * 把 min..max 映射到 0f..1f。
 *
 * min == max（全平序列）时所有点落在中间：没有可比的范围，不假装它们分布在一侧。
 * target 超出 min..max 时夹到端点，保证刻度不画到轨道外。
 */
fun trendBandGeometry(
    min: Double,
    max: Double,
    average: Double,
    latest: Double,
    target: Double?,
): TrendBandGeometry {
    val span = max - min
    fun fraction(value: Double): Float = if (span <= 1e-9) 0.5f else ((value - min) / span).toFloat().coerceIn(0f, 1f)
    return TrendBandGeometry(
        average = fraction(average),
        latest = fraction(latest),
        target = target?.let(::fraction),
    )
}

/** Pearson r ∈ [-1, 1] → 0..1（中间 = 0）；NaN / 无穷返回 null。 */
fun trendCorrelationFraction(r: Double?): Float? {
    if (r == null || !r.isFinite()) return null
    return ((r.coerceIn(-1.0, 1.0) + 1.0) / 2.0).toFloat()
}

/** 环进度 0..1；总量 <= 0 时没有可画的比例。 */
fun trendGaugeProgress(
    done: Int,
    total: Int,
): Float = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
