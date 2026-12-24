package hunoia.luno.records.ledger

import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerRecurrenceUnit
import hunoia.luno.config.model.records.nextRecurrenceDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** 记一笔草稿：重复周期生成规则（下一期从当前发生日推进）；未选重复不生成。 */
class LedgerRecurrenceDraftTest {

    private val start = LocalDate.of(2026, 1, 1).toEpochDay()

    private fun draft(unit: LedgerRecurrenceUnit?) = LedgerEntryDraft(
        amountText = "120",
        categoryId = "rent",
        accountId = "bank",
        note = "房租",
        occurredEpochDay = start,
        repeatUnit = unit,
    )

    @Test
    fun `repeat unit builds recurrence with next occurrence after start`() {
        val entry: LedgerEntry = draft(LedgerRecurrenceUnit.MONTHLY).buildEntry(id = "e1", createdAtMillis = 10L)
        val rule = draft(LedgerRecurrenceUnit.MONTHLY).buildRecurrence(entry, nowMillis = 20L)!!
        assertEquals("rent", rule.categoryId)
        assertEquals("bank", rule.accountId)
        assertEquals(12000L, rule.amountMinor)
        assertEquals(start, rule.startEpochDay)
        assertEquals(LocalDate.of(2026, 2, 1).toEpochDay(), rule.nextEpochDay)
        assertEquals(rule.nextEpochDay, nextRecurrenceDay(rule, rule.startEpochDay))
        assertEquals(20L, rule.createdAtMillis)
    }

    @Test
    fun `no repeat unit builds no recurrence`() {
        val entry = draft(null).buildEntry(id = "e2")
        assertNull(draft(null).buildRecurrence(entry))
    }
}
