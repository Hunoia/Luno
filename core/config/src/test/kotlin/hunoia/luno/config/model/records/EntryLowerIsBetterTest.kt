package hunoia.luno.config.model.records

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「越低越好」目标的完成判定（`EntryGoalDirection.LOWER_IS_BETTER`）。
 *
 * 守住判据：上限不是目标——没超上限才算做到，超了就是没做到（不进部分进度）。
 */
class EntryLowerIsBetterTest {

    private val today = 500L

    private fun limitEntry(target: Int, direction: EntryGoalDirection) = Entry(
        id = "e",
        name = "咖啡",
        form = EntryForm.COUNT,
        target = EntryTarget.TARGET,
        dailyTarget = target.toDouble(),
        goalDirection = direction,
        unit = "杯",
    )

    private fun config(entry: Entry, value: Double) = EntryConfig(
        entries = listOf(entry),
        events = listOf(EntryEvent.of("e", ts = today, value = value, day = today)),
    )

    @Test
    fun `没超上限算做到`() {
        val entry = limitEntry(3, EntryGoalDirection.LOWER_IS_BETTER)
        assertTrue(config(entry, 2.0).isDoneOn(entry, today))
    }

    @Test
    fun `超上限不算做到`() {
        val entry = limitEntry(3, EntryGoalDirection.LOWER_IS_BETTER)
        val config = config(entry, 5.0)
        assertFalse(config.isDoneOn(entry, today))
        // 不进部分进度：超了就是超了，没有「差一点」。
        assertTrue(config.dayLedger(entry).counts.isEmpty())
    }

    @Test
    fun `越高越好仍按达到目标算做到`() {
        val entry = limitEntry(3, EntryGoalDirection.HIGHER_IS_BETTER)
        assertTrue(config(entry, 5.0).isDoneOn(entry, today))
        assertFalse(config(entry, 1.0).isDoneOn(entry, today))
    }
}
