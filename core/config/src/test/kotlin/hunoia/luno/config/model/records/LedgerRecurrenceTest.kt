package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 周期记账：推进日期（月末锚定）、补生成游标 / 幂等 / 结束停用 / 单次上限。 */
class LedgerRecurrenceTest {

    private fun rule(
        unit: LedgerRecurrenceUnit = LedgerRecurrenceUnit.MONTHLY,
        start: Long,
        next: Long = start,
        end: Long? = null,
        enabled: Boolean = true,
        amount: Long = 12000L,
    ) = LedgerRecurrence(
        id = "r1",
        direction = LedgerDirection.EXPENSE,
        amountMinor = amount,
        categoryId = "c1",
        accountId = "a1",
        note = "房租",
        unit = unit,
        startEpochDay = start,
        endEpochDay = end,
        enabled = enabled,
        nextEpochDay = next,
    )

    @Test
    fun `monthly keeps anchor day at month end`() {
        val jan31 = LocalDate.of(2026, 1, 31).toEpochDay()
        val r = rule(start = jan31, next = jan31).copy(unit = LedgerRecurrenceUnit.MONTHLY)
        val feb = nextRecurrenceDay(r, jan31)
        assertEquals(LocalDate.of(2026, 2, 28).toEpochDay(), feb)
        val mar = nextRecurrenceDay(r, feb)
        assertEquals(LocalDate.of(2026, 3, 31).toEpochDay(), mar)
    }

    @Test
    fun `yearly keeps month and day`() {
        val leap = LocalDate.of(2024, 2, 29).toEpochDay()
        val r = rule(unit = LedgerRecurrenceUnit.YEARLY, start = leap, next = leap)
        assertEquals(LocalDate.of(2025, 2, 28).toEpochDay(), nextRecurrenceDay(r, leap))
    }

    @Test
    fun `weekly and daily advance simply`() {
        val r = rule(unit = LedgerRecurrenceUnit.WEEKLY, start = 100L, next = 100L)
        assertEquals(107L, nextRecurrenceDay(r, 100L))
        assertEquals(101L, nextRecurrenceDay(r.copy(unit = LedgerRecurrenceUnit.DAILY), 100L))
    }

    @Test
    fun `materialize generates due entries up to today and advances cursor`() {
        val start = LocalDate.of(2026, 1, 1).toEpochDay()
        val today = LocalDate.of(2026, 3, 1).toEpochDay()
        val recs = listOf(rule(unit = LedgerRecurrenceUnit.MONTHLY, start = start, next = start))
        val plan = materializeLedgerRecurrences(recs, emptySet(), today, nowMillis = 99L)
        assertEquals(3, plan.added)
        assertEquals(3, plan.entries.size)
        assertEquals(listOf(start, LocalDate.of(2026, 2, 1).toEpochDay(), today), plan.entries.map { it.occurredEpochDay })
        assertEquals("recurrence:r1:$start", plan.entries.first().id)
        assertEquals(12000L, plan.entries.first().amountMinor)
        // 下一期 4/1 > today，游标停在这里。
        assertEquals(LocalDate.of(2026, 4, 1).toEpochDay(), plan.recurrences.single().nextEpochDay)
    }

    @Test
    fun `materialize is idempotent with existing ids`() {
        val start = 100L
        val rec = rule(unit = LedgerRecurrenceUnit.DAILY, start = start, next = start)
        val first = materializeLedgerRecurrences(listOf(rec), emptySet(), 102L, 1L)
        assertEquals(3, first.added)
        val second = materializeLedgerRecurrences(first.recurrences, first.entries.map { it.id }.toSet(), 102L, 2L)
        assertEquals(0, second.added)
        assertTrue(second.entries.isEmpty())
        assertEquals(first.recurrences, second.recurrences)
    }

    @Test
    fun `end day stops rule and disables it`() {
        val start = LocalDate.of(2026, 1, 1).toEpochDay()
        val end = LocalDate.of(2026, 2, 1).toEpochDay()
        val rec = rule(start = start, next = start, end = end)
        val plan = materializeLedgerRecurrences(listOf(rec), emptySet(), LocalDate.of(2026, 5, 1).toEpochDay(), 1L)
        assertEquals(2, plan.added)
        assertFalse(plan.recurrences.single().enabled)
    }

    @Test
    fun `disabled rule generates nothing`() {
        val rec = rule(start = 100L, next = 100L, enabled = false)
        val plan = materializeLedgerRecurrences(listOf(rec), emptySet(), 200L, 1L)
        assertEquals(0, plan.added)
        assertFalse(plan.recurrences.single().enabled)
    }

    @Test
    fun `single materialize caps huge catch up`() {
        val rec = rule(unit = LedgerRecurrenceUnit.DAILY, start = 0L, next = 0L)
        val plan = materializeLedgerRecurrences(listOf(rec), emptySet(), 1000L, 1L)
        assertEquals(LedgerRecurrenceMaxCatchUp, plan.added)
        assertEquals(LedgerRecurrenceMaxCatchUp.toLong(), plan.recurrences.single().nextEpochDay)
    }
}
