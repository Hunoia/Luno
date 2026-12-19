package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.ZoneId

/**
 * 图表 / 统计消费的样本：已投影成单值序列，带测量时刻与补录标记。
 *
 * 记录 [EntryEvent] 是存储形态（字段映射）；[EntrySample] 是展示/分析形态。
 * 两者分开，图表和统计不需要知道字段是怎么存的。
 */
@Keep
data class EntrySample(
    val atMillis: Long,
    val value: Double,
    val backfilled: Boolean = false,
)

/** 该事件对字段 [field] 的值；派生字段按公式即时求值。 */
fun Entry.eventValueFor(event: EntryEvent, field: EntryField): Double? = when {
    field.isMeasured -> event.fieldValue(field.id)
    else -> derivedFieldValue(event, field)
}

/** 派生字段在一条事件上的值；不是派生字段或算不出时返回 null。 */
fun Entry.derivedFieldValue(
    event: EntryEvent,
    field: EntryField,
): Double? {
    if (!field.isDerived || field.formula.isBlank()) return null
    val measuredIds = effectiveFields.filter { it.isMeasured }.map { it.id }
    return (evaluateEntryFormula(event.values, field.formula, measuredIds) as? EntryFormulaResult.Ok)?.value
}

/**
 * 把一个字段投影成样本序列（按时刻升序）。
 *
 * - 测量字段：取事件该字段的值；缺失跳过。
 * - 派生字段：按公式即时求值；缺字段 / 除零 / 公式非法跳过。
 */
fun Entry.samplesFor(
    events: List<EntryEvent>,
    field: EntryField,
): List<EntrySample> = events
    .sortedWith(compareBy<EntryEvent> { it.ts }.thenBy { it.recordedAt })
    .mapNotNull { event ->
        val value = eventValueFor(event, field) ?: return@mapNotNull null
        EntrySample(atMillis = event.ts, value = value, backfilled = event.isBackfill)
    }

/** 最新一条事件上的字段值；没有事件或算不出返回 null。 */
fun Entry.latestFieldValue(
    events: List<EntryEvent>,
    field: EntryField,
): Double? = events.maxByOrNull { it.ts }?.let { eventValueFor(it, field) }

/** 本地日期（epochDay）；图表与「当天是否已记录」判断共用。 */
fun epochDayOf(
    atMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long = java.time.Instant
    .ofEpochMilli(atMillis)
    .atZone(zone)
    .toLocalDate()
    .toEpochDay()

/** 指定本地日期是否已有事件。 */
fun hasEventOn(
    events: List<EntryEvent>,
    day: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean = events.any { epochDayOf(it.ts, zone) == day }
