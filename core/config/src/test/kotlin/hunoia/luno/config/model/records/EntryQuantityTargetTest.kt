package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 计数项的数量目标（Double，≤[EntryMaxValue]）——与打卡「每日 N 次」是两套口径。
 *
 * 回归：编辑页曾把计数目标当「每日次数」整数滑杆（1..20），导致 2000ml / 62.5kg 这类
 * 数量目标既设不了、又按次数展示。这里钉住模型侧口径。
 */
class EntryQuantityTargetTest {

    private val today = 700L

    private fun countEntry(target: Double, unit: String = "ml", decimals: Int = 0) = Entry(
        id = "q",
        name = "喝水",
        form = EntryForm.COUNT,
        target = EntryTarget.TARGET,
        dailyTarget = target,
        unit = unit,
        decimals = decimals,
    )

    private fun config(entry: Entry, values: List<Double>) = EntryConfig(
        entries = listOf(entry),
        events = values.mapIndexed { index, value -> EntryEvent.of(entry.id, ts = today + index, value = value, day = today) },
    )

    @Test
    fun `count target keeps quantity above the daily-times cap`() {
        assertEquals(2000.0, countEntry(2000.0).safeDailyTarget, 0.0)
        // 计数项不走「每日次数」口径。
        assertEquals(1, countEntry(2000.0).countTimes)
    }

    @Test
    fun `partial quantity progress is value over target`() {
        val entry = countEntry(2000.0, unit = "")
        val cfg = config(entry, listOf(500.0))
        assertFalse(cfg.isDoneOn(entry, today))
        assertEquals(500.0, cfg.dayCountOf(entry, today), 1e-9)
        assertEquals("500/2000", entry.progressText(cfg.dayCountOf(entry, today), false))
        assertEquals(0.25f, entry.progressOf(500.0, false), 1e-4f)
    }

    @Test
    fun `reaching the quantity target completes`() {
        val entry = countEntry(2000.0)
        assertTrue(config(entry, listOf(2000.0)).isDoneOn(entry, today))
    }

    @Test
    fun `decimal quantity target is preserved and evaluated`() {
        val entry = Entry(
            id = "w",
            name = "体重",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 62.5,
            decimals = 1,
            goalDirection = EntryGoalDirection.LOWER_IS_BETTER,
        )
        assertEquals(62.5, entry.safeDailyTarget, 0.0)
        assertTrue(config(entry, listOf(62.5)).isDoneOn(entry, today))
    }

    @Test
    fun `partial quantity yields a positive score`() {
        val entry = countEntry(2000.0)
        assertTrue(config(entry, listOf(500.0)).scoreOf(entry, today) > 0.0)
    }
}
