package hunoia.luno.config.model.records

import java.time.ZoneId
import kotlin.math.sqrt

/** 对比图的单日值：按本地日期取当天最后一条。 */
data class TrendDailyValue(val day: Long, val value: Double)

/** 归一化后的对比序列；key 由 UI 生成（metricId + fieldId）。 */
data class TrendCompareSeries(
    val key: String,
    val label: String,
    val samples: List<TrendSample>,
    val normalized: List<TrendSample>,
    val sampleCount: Int,
)

/** 两条序列的 Pearson 相关系数与成对样本数。 */
data class TrendCorrelation(
    val keyA: String,
    val keyB: String,
    val r: Double?,
    val n: Int,
)

/** 按本地日期取当天最后一条；输入按时间升序。 */
fun dailyLastValues(
    samples: List<TrendSample>,
    zone: ZoneId = ZoneId.systemDefault(),
): Map<Long, Double> {
    val result = LinkedHashMap<Long, Double>()
    samples.sortedBy { it.atMillis }.forEach { sample ->
        result[epochDayOf(sample.atMillis, zone)] = sample.value
    }
    return result
}

/** z-score 归一化；标准差为 0 时全部置 0（保持时间轴，不伪造波动）。 */
fun normalizeSamples(samples: List<TrendSample>): List<TrendSample> {
    if (samples.isEmpty()) return emptyList()
    val values = samples.map { it.value }
    val mean = values.average()
    val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
    val sd = sqrt(variance)
    return if (sd == 0.0) {
        samples.map { it.copy(value = 0.0) }
    } else {
        samples.map { it.copy(value = (it.value - mean) / sd) }
    }
}

/**
 * Pearson r。只使用两边都有值的日期；n < [minSamples] 或任一方差为 0 时 r = null。
 *
 * 不做显著性检验；UI 必须标注「相关不等于因果」。
 */
fun pearsonCorrelation(
    a: Map<Long, Double>,
    b: Map<Long, Double>,
    minSamples: Int = 5,
): Pair<Double?, Int> {
    val common = a.keys.intersect(b.keys)
    val xs = common.map { a.getValue(it) }
    val ys = common.map { b.getValue(it) }
    val n = common.size
    if (n < minSamples) return null to n
    val meanX = xs.average()
    val meanY = ys.average()
    var covariance = 0.0
    var varianceX = 0.0
    var varianceY = 0.0
    for (i in 0 until n) {
        val dx = xs[i] - meanX
        val dy = ys[i] - meanY
        covariance += dx * dy
        varianceX += dx * dx
        varianceY += dy * dy
    }
    if (varianceX == 0.0 || varianceY == 0.0) return null to n
    val r = covariance / sqrt(varianceX * varianceY)
    return r.coerceIn(-1.0, 1.0) to n
}
