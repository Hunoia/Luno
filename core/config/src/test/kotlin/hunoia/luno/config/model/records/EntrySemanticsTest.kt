package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记录语义投影（`EntrySemantics.kt`）：UI 分派的事实源。
 *
 * 守住三条判据：
 * - 记录方式三类（打卡 / 计数 / 随记）；录入方式两档（直接录入 / 步进），由步长档位派生。
 * - 中心页可见性：**只有打卡是完成即隐藏**，其余常显。
 * - 每日累计值口径：步进 = 当天增量求和（负向修正抵扣），直接录入 = 当天最后一条。
 */
class EntrySemanticsTest {

    private fun entry(form: EntryForm, steps: List<EntryStep> = emptyList()) = Entry(id = "e", name = "x", form = form, steps = steps)

    private fun event(day: Long, ts: Long, value: Double) = EntryEvent.of(entryId = "e", ts = ts, value = value, day = day)

    @Test
    fun `input mode is derived from the step tiers`() {
        assertEquals(EntryInputMode.Direct, entry(EntryForm.COUNT).inputMode)
        assertEquals(EntryInputMode.Step, entry(EntryForm.COUNT, listOf(EntryStep(10.0))).inputMode)
        // 步长档位只对计数项有意义：打卡 / 随记即使带着档位也是直接录入。
        assertEquals(EntryInputMode.Direct, entry(EntryForm.CHECK, listOf(EntryStep(10.0))).inputMode)
    }

    @Test
    fun `only check kind hides after being settled today`() {
        assertFalse(EntryForm.CHECK.centerVisible(settledToday = true))
        assertTrue(EntryForm.CHECK.centerVisible(settledToday = false))
        assertTrue(EntryForm.COUNT.centerVisible(settledToday = true))
        assertTrue(EntryForm.NOTE.centerVisible(settledToday = true))
    }

    @Test
    fun `step daily totals sum increments and subtract corrections`() {
        val step = entry(EntryForm.COUNT, listOf(EntryStep(10.0)))
        val totals = step.dailyTotalsOf(
            listOf(
                event(day = 100L, ts = 100L, value = 10.0),
                event(day = 100L, ts = 200L, value = 10.0),
                event(day = 100L, ts = 300L, value = -4.0),
                event(day = 101L, ts = 400L, value = 10.0),
            ),
        )
        assertEquals(listOf(100L to 16.0, 101L to 10.0), totals)
    }

    @Test
    fun `direct daily totals keep the last value of the day`() {
        val count = entry(EntryForm.COUNT)
        val totals = count.dailyTotalsOf(
            listOf(
                event(day = 100L, ts = 100L, value = 60.0),
                event(day = 100L, ts = 200L, value = 62.5),
                event(day = 101L, ts = 300L, value = 61.0),
            ),
        )
        assertEquals(listOf(100L to 62.5, 101L to 61.0), totals)
    }

    @Test
    fun `daily totals ignore text events and stay empty without numeric ones`() {
        val note = entry(EntryForm.NOTE)
        val textEvent = EntryEvent.of(entryId = "e", ts = 100L, text = "随手一句", day = 100L)
        assertTrue(note.dailyTotalsOf(listOf(textEvent)).isEmpty())
        assertTrue(entry(EntryForm.COUNT).dailyTotalsOf(emptyList()).isEmpty())
    }

    @Test
    fun `count target shows integers only in step mode`() {
        val step = entry(EntryForm.COUNT, listOf(EntryStep(1.0))).copy(target = EntryTarget.TARGET, dailyTarget = 8.0)
        val direct = entry(EntryForm.COUNT).copy(target = EntryTarget.TARGET, dailyTarget = 8.0, decimals = 1)
        assertTrue(step.isCountTarget)
        assertFalse(direct.isCountTarget)
    }
}
