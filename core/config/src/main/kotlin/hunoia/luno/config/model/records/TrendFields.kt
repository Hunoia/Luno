package hunoia.luno.config.model.records

import androidx.annotation.Keep

/**
 * 图表 / 统计消费的样本：已投影成单值序列，带测量时刻与补录标记。
 *
 * 记录 [TrendEntry] 是存储形态（字段映射）；[TrendSample] 是展示/分析形态。
 * 两者分开，图表和统计不需要知道字段是怎么存的。
 */
@Keep
data class TrendSample(
    val atMillis: Long,
    val value: Double,
    val backfilled: Boolean = false,
)

/**
 * 把一个字段投影成样本序列。
 *
 * - 测量字段：直接取 [TrendEntry.valueOf]；缺失跳过。
 * - 派生字段：按公式即时求值；缺字段 / 除零 / 公式非法跳过。
 * - 输出按时间升序，与记录落盘顺序一致。
 */
fun TrendMetric.samplesFor(
    entries: List<TrendEntry>,
    field: TrendField,
): List<TrendSample> = entries.mapNotNull { entry ->
    val value = valueFor(entry, field) ?: return@mapNotNull null
    TrendSample(atMillis = entry.atMillis, value = value, backfilled = entry.isBackfilled)
}

/** 单条记录在某字段上的值；派生字段即时求值。 */
fun TrendMetric.valueFor(
    entry: TrendEntry,
    field: TrendField,
): Double? = when {
    field.isMeasured -> entry.valueOf(field.id)
    else -> derivedValue(entry, field)
}

/** 派生字段在一条记录上的值；不是派生字段或算不出时返回 null。 */
fun TrendMetric.derivedValue(
    entry: TrendEntry,
    field: TrendField,
): Double? {
    if (!field.isDerived || field.formula.isBlank()) return null
    val measuredIds = measuredFields.map { it.id }
    return (evaluateTrendFormula(entry.fieldValues, field.formula, measuredIds) as? TrendFormulaResult.Ok)?.value
}

/** 派生字段在最新一条记录上的值；没有记录或算不出返回 null。 */
fun TrendMetric.latestDerivedValue(
    entries: List<TrendEntry>,
    field: TrendField,
): Double? = entries.lastOrNull()?.let { derivedValue(it, field) }
