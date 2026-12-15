package hunoia.luno.records.calendar

import hunoia.luno.bridge.system.CalendarStore
import java.time.Instant
import java.time.ZoneId

/**
 * 「接下来日程」：保留尚未结束、未取消的日程，按开始时间升序，循环事件只留最近一次。
 *
 * 用 [CalendarStore.CalendarEvent.endMillis] 而非 begin 判过去：全天事件的 begin 是当天 0 点，
 * 按 begin 过滤会让当天全天日程在上午之后就消失。
 */
fun List<CalendarStore.CalendarEvent>.upcomingAgenda(nowMillis: Long): List<CalendarStore.CalendarEvent> = filter { !it.canceled && it.endMillis > nowMillis }
    .sortedBy { it.beginMillis }
    .distinctBy { it.eventId }

/** 按本地日（epochDay）分组，日升序、组内按开始时间升序。 */
fun List<CalendarStore.CalendarEvent>.groupAgendaByDay(
    zone: ZoneId = ZoneId.systemDefault(),
): List<Pair<Long, List<CalendarStore.CalendarEvent>>> = groupBy {
    Instant.ofEpochMilli(it.beginMillis).atZone(zone).toLocalDate().toEpochDay()
}
    .toSortedMap()
    .map { (day, list) -> day to list.sortedBy { it.beginMillis } }

/** 日程副标题：时间 + 地点，空段自动省略。 */
fun agendaSubtitle(timeText: String, location: String): String = listOf(timeText, location).filter { it.isNotEmpty() }.joinToString(" · ")
