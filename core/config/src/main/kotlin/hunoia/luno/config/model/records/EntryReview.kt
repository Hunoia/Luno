package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.DayOfWeek
import java.time.LocalDate

/** 回顾周期。 */
enum class EntryReviewPeriod {
    /** 本周（周一到今天）。 */
    Week,

    /** 本月（1 号到今天）。 */
    Month,
}

/** 回顾的一行：一个记录项在周期内的每日状态。 */
@Keep
data class EntryReviewRow(
    val entry: Entry,
    /** 每天是否有记录（与周期天序对齐）。 */
    val days: List<Boolean>,
) {
    /** 周期内有记录的天数。 */
    val recordedDays: Int get() = days.count { it }
}

/** 回顾流水的一条：某天某记录项的一条事件。 */
@Keep
data class EntryReviewEvent(
    val day: Long,
    val entry: Entry,
    val event: EntryEvent,
)

/** 周期内的自然日（epochDay 升序，含今天；不越界到未来）。 */
fun reviewDays(today: Long, period: EntryReviewPeriod): List<Long> {
    val date = LocalDate.ofEpochDay(today)
    val start = when (period) {
        EntryReviewPeriod.Week -> date.with(DayOfWeek.MONDAY)
        EntryReviewPeriod.Month -> date.withDayOfMonth(1)
    }
    val end = when (period) {
        EntryReviewPeriod.Week -> start.plusDays(6)
        EntryReviewPeriod.Month -> date.withDayOfMonth(date.lengthOfMonth())
    }
    val last = minOf(end.toEpochDay(), today)
    if (last < start.toEpochDay()) return emptyList()
    return (start.toEpochDay()..last).toList()
}

/** 周期内每个记录项的每日状态（概览段用）。 */
fun EntryConfig.reviewRows(today: Long, period: EntryReviewPeriod): List<EntryReviewRow> {
    val days = reviewDays(today, period)
    if (days.isEmpty()) return emptyList()
    // 只扫周期内事件一次（按记录项归并天集合），不逐记录项扫全量历史。
    val range = days.first()..days.last()
    val recordedByEntry = HashMap<String, MutableSet<Long>>()
    for (event in events) {
        if (!event.skip && event.day in range) recordedByEntry.getOrPut(event.entryId) { HashSet() }.add(event.day)
    }
    return entries.filterNot { it.archived }.map { entry ->
        val recorded = recordedByEntry[entry.id].orEmpty()
        EntryReviewRow(entry = entry, days = days.map { it in recorded })
    }
}

/** 周期内的全部事件（流水段用）：按天倒序，一天内按时刻倒序。 */
fun EntryConfig.reviewEvents(today: Long, period: EntryReviewPeriod): List<EntryReviewEvent> {
    val days = reviewDays(today, period).toSet()
    if (days.isEmpty()) return emptyList()
    return events
        .filter { !it.skip && it.day in days }
        .mapNotNull { event ->
            val entry = entryById(event.entryId) ?: return@mapNotNull null
            if (entry.archived) return@mapNotNull null
            EntryReviewEvent(day = event.day, entry = entry, event = event)
        }
        .sortedWith(
            compareByDescending<EntryReviewEvent> { it.day }
                .thenByDescending { it.event.ts },
        )
}
