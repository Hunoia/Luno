package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日账本缓存与大批量事件统计的回归（性能优化不能改口径）。
 */
class EntryLedgerCacheTest {

    @Test
    fun `同一份配置复用同一份日账本`() {
        val entry = Entry(id = "e", name = "喝水", form = EntryForm.COUNT, target = EntryTarget.TARGET, dailyTarget = 8.0, steps = listOf(EntryStep(1.0)))
        val config = EntryConfig(
            entries = listOf(entry),
            events = (0L until 10L).map { day -> EntryEvent.of("e", ts = day, value = 1.0, day = day) },
        )
        val first = config.dayLedger(entry)
        val second = config.dayLedger(entry)
        assertSame(first, second)
        // 传入未收录进 entries 的修改版记录项时不能误用缓存键：按它自己的目标重算。
        val changed = entry.copy(dailyTarget = 0.5)
        assertTrue(changed in config.entries == false)
        assertEquals(10, config.dayLedger(changed).checks.size)
        assertTrue(config.dayLedger(entry).checks.isEmpty())
    }

    @Test
    fun `大批量事件下统计与点阵口径一致`() {
        val days = 3650
        val today = 20_000L
        val checks = (0 until days).map { today - it.toLong() }.toSet()
        val entry = Entry(id = "c", name = "早起", form = EntryForm.CHECK, target = EntryTarget.DONE)
        val config = EntryConfig(
            entries = listOf(entry),
            events = checks.map { day -> EntryEvent.of("c", ts = noonMillis(day), value = 1.0, day = day) },
        )
        val ledger = config.dayLedger(entry)
        assertEquals(checks, ledger.checks)
        val stats = config.statsOf(entry, today)
        assertEquals(days.toLong(), stats.currentStreak)
        assertEquals(days.toLong(), stats.longestStreak)
        assertEquals(1f, stats.completionRate!!, 1e-6f)
        val dots = config.lastNDaysDotsOf(entry, today, 30)
        assertEquals(30, dots.size)
        assertTrue(dots.all { it.state == HabitDayState.CHECKED && it.count == 1.0 })
        assertTrue(config.scoreOf(entry, today) > 0.9)
    }

    @Test
    fun `数值格式化统一走 formatEntryValue`() {
        assertEquals("62.5kg", formatEntryValue(62.5, 1, "kg", integerOnly = false))
        assertEquals("63kg", formatEntryValue(62.5, 1, "kg", integerOnly = true))
        assertEquals("8", formatEntryValue(8.0, 2, "", integerOnly = true))
        assertEquals("2000ml", formatEntryValue(2000.0, 0, "ml", integerOnly = false))
    }
}
