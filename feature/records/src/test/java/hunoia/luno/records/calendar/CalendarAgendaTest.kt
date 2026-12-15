package hunoia.luno.records.calendar

import hunoia.luno.bridge.system.CalendarStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** 记录中心日程展示的纯格式化 / 过滤逻辑。 */
class CalendarAgendaTest {

    private fun event(
        id: Long,
        begin: Long,
        end: Long = begin + 60_000L,
        allDay: Boolean = false,
        canceled: Boolean = false,
        title: String = "e$id",
    ) = CalendarStore.CalendarEvent(
        eventId = id,
        calendarId = 1L,
        title = title,
        location = "",
        beginMillis = begin,
        endMillis = end,
        allDay = allDay,
        canceled = canceled,
    )

    @Test
    fun `upcomingAgenda 过滤已结束、按开始升序、同事件只留一次`() {
        val now = 1_000L
        val list = listOf(
            event(1, 2_000L),
            event(2, -100_000L), // 已结束
            event(3, 1_500L),
            event(1, 5_000L), // 同 eventId 的后续循环实例
        )
        val upcoming = list.upcomingAgenda(now)
        assertEquals(listOf(3L, 1L), upcoming.map { it.eventId })
    }

    @Test
    fun `全天事件在当天下午仍然保留`() {
        val zone = ZoneId.systemDefault()
        val dayStart = LocalDate.of(2026, 3, 5).atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = dayStart + 86_400_000L
        val afternoon = dayStart + 15 * 3_600_000L
        val upcoming = listOf(event(1, dayStart, end = dayEnd, allDay = true)).upcomingAgenda(afternoon)
        assertEquals(listOf(1L), upcoming.map { it.eventId })
    }

    @Test
    fun `已取消的日程不展示`() {
        val list = listOf(event(1, 2_000L, canceled = true), event(2, 3_000L))
        assertEquals(listOf(2L), list.upcomingAgenda(1_000L).map { it.eventId })
    }

    @Test
    fun `groupAgendaByDay 按本地日分组且组内升序`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val day1 = LocalDate.of(2026, 3, 5).atStartOfDay(zone).toInstant().toEpochMilli()
        val day2 = day1 + 86_400_000L
        val list = listOf(
            event(1, day2 + 3_600_000L),
            event(2, day1 + 7_200_000L),
            event(3, day1 + 3_600_000L),
        )
        val grouped = list.groupAgendaByDay(zone)
        assertEquals(2, grouped.size)
        assertEquals(listOf(3L, 2L), grouped[0].second.map { it.eventId })
        assertEquals(listOf(1L), grouped[1].second.map { it.eventId })
    }

    @Test
    fun `agendaSubtitle 拼接时间与地点并省略空段`() {
        assertEquals("10:00 · 办公室", agendaSubtitle("10:00", "办公室"))
        assertEquals("10:00", agendaSubtitle("10:00", ""))
        assertEquals("办公室", agendaSubtitle("", "办公室"))
        assertEquals("", agendaSubtitle("", ""))
    }

    @Test
    fun `日程列表在 limit 内保持升序`() {
        val list = (1..5).map { event(it.toLong(), it * 1_000L) }
        val upcoming = list.upcomingAgenda(0L)
        assertTrue(upcoming.zipWithNext().all { (a, b) -> a.beginMillis <= b.beginMillis })
    }
}
