package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 回顾的纯函数（`EntryReview.kt`）：周 / 月概览 + 跨记录项流水。
 *
 * 守住三条判据：
 * - 周期天数：本周从周一开始、本月从 1 号开始，都不越界到今天之后；
 * - 概览：每天一个「有没有记录」的点；
 * - 流水：跨记录项、按天倒序，记录项被删了的事件不出现。
 */
class EntryReviewTest {

    /** 2026-12-16 是周三。 */
    private val today = LocalDate.of(2026, 12, 16).toEpochDay()

    private fun check(id: String) = Entry(id = id, name = id, form = EntryForm.CHECK, target = EntryTarget.DONE)

    private fun note(id: String) = Entry(id = id, name = id, form = EntryForm.NOTE, target = EntryTarget.LOG_ONLY)

    private fun event(entryId: String, day: Long, ts: Long, text: String? = null, value: Double? = null) = EntryEvent.of(entryId = entryId, ts = ts, text = text, value = value, day = day)

    @Test
    fun `本周从周一开始且不越界到今天`() {
        val days = reviewDays(today, EntryReviewPeriod.Week)
        assertEquals(3, days.size)
        assertEquals(LocalDate.of(2026, 12, 14).toEpochDay(), days.first())
        assertEquals(today, days.last())
    }

    @Test
    fun `本月从一号开始且不越界到今天`() {
        val days = reviewDays(today, EntryReviewPeriod.Month)
        assertEquals(16, days.size)
        assertEquals(LocalDate.of(2026, 12, 1).toEpochDay(), days.first())
        assertEquals(today, days.last())
    }

    @Test
    fun `概览每天一个有无记录的点`() {
        val config = EntryConfig(
            entries = listOf(check("a"), note("b")),
            events = listOf(
                event("a", today, today * 86_400_000L, value = 1.0),
                event("b", today - 1, (today - 1) * 86_400_000L, text = "一句"),
            ),
        )
        val rows = config.reviewRows(today, EntryReviewPeriod.Week)
        val a = rows.first { it.entry.id == "a" }
        val b = rows.first { it.entry.id == "b" }
        assertEquals(listOf(false, false, true), a.days)
        assertEquals(listOf(false, true, false), b.days)
        assertEquals(1, a.recordedDays)
    }

    @Test
    fun `流水跨记录项按天倒序`() {
        val config = EntryConfig(
            entries = listOf(check("a"), note("b")),
            events = listOf(
                event("a", today, today * 86_400_000L + 100, value = 1.0),
                event("b", today, today * 86_400_000L + 200, text = "一句"),
                event("a", today - 1, (today - 1) * 86_400_000L, value = 1.0),
            ),
        )
        val events = config.reviewEvents(today, EntryReviewPeriod.Week)
        assertEquals(3, events.size)
        assertEquals(today, events[0].day)
        assertTrue("同一天按时刻倒序", events[0].event.ts > events[1].event.ts)
        assertEquals(today - 1, events.last().day)
    }

    @Test
    fun `归档记录项不进回顾概览与流水`() {
        val config = EntryConfig(
            entries = listOf(check("a"), check("archived").copy(archived = true)),
            events = listOf(
                event("a", today, today * 86_400_000L, value = 1.0),
                event("archived", today, today * 86_400_000L + 10, value = 1.0),
            ),
        )
        val rows = config.reviewRows(today, EntryReviewPeriod.Week)
        assertEquals(listOf("a"), rows.map { it.entry.id })
        val events = config.reviewEvents(today, EntryReviewPeriod.Week)
        assertEquals(listOf("a"), events.map { it.entry.id })
    }

    @Test
    fun `记录项被删了的事件不进入流水`() {
        val config = EntryConfig(
            entries = listOf(check("a")),
            events = listOf(
                event("a", today, today * 86_400_000L, value = 1.0),
                event("gone", today, today * 86_400_000L + 10, value = 1.0),
            ),
        )
        val events = config.reviewEvents(today, EntryReviewPeriod.Week)
        assertEquals(1, events.size)
        assertEquals("a", events.single().entry.id)
    }
}
