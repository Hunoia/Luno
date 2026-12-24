package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 计数项的日聚合口径（`EntryDailyAggregate`）：一天记多条时，这一天算一个什么值。
 *
 * 守住三条判据：
 * - 直接录入：末值 / 均值 / 合计三档各按定义算；
 * - 步进录入：恒为当天增量求和（口径不适用）；
 * - 每日序列与单日取值同源（曲线 / 范围条 / 今日值不能各算各的）。
 */
class EntryAggregateTest {

    private fun count(aggregate: EntryDailyAggregate) = Entry(
        id = "e",
        name = "体重",
        form = EntryForm.COUNT,
        target = EntryTarget.LOG_ONLY,
        dailyAggregate = aggregate,
    )

    private fun step() = Entry(
        id = "s",
        name = "喝水",
        form = EntryForm.COUNT,
        target = EntryTarget.TARGET,
        dailyTarget = 8.0,
        steps = listOf(EntryStep(1.0)),
    )

    private fun event(day: Long, ts: Long, value: Double) = EntryEvent.of(entryId = "e", ts = ts, value = value, day = day)

    private val today = 100L

    @Test
    fun `末值口径取当天最后一条`() {
        val entry = count(EntryDailyAggregate.Last)
        val events = listOf(event(today, 100L, 70.0), event(today, 200L, 69.8))
        assertEquals(69.8, entry.dayValueOf(events, today)!!, 1e-9)
        assertEquals(listOf(today to 69.8), entry.dailyTotalsOf(events))
    }

    @Test
    fun `均值口径取当天平均`() {
        val entry = count(EntryDailyAggregate.Mean)
        val events = listOf(event(today, 100L, 70.0), event(today, 200L, 69.0))
        assertEquals(69.5, entry.dayValueOf(events, today)!!, 1e-9)
    }

    @Test
    fun `合计口径取当天求和`() {
        val entry = count(EntryDailyAggregate.Sum)
        val events = listOf(event(today, 100L, 70.0), event(today, 200L, 69.0))
        assertEquals(139.0, entry.dayValueOf(events, today)!!, 1e-9)
    }

    @Test
    fun `步进恒为当天增量求和`() {
        val entry = step()
        val events = listOf(
            EntryEvent.of(entryId = "s", ts = 100L, value = 10.0, day = today),
            EntryEvent.of(entryId = "s", ts = 200L, value = -3.0, day = today),
        )
        assertEquals(7.0, entry.dayValueOf(events, today)!!, 1e-9)
        assertEquals(listOf(today to 7.0), entry.dailyTotalsOf(events))
    }

    @Test
    fun `日账本与今天值同走 dailyAggregate 口径`() {
        fun targetEntry(aggregate: EntryDailyAggregate, target: Double = 2000.0, direction: EntryGoalDirection = EntryGoalDirection.HIGHER_IS_BETTER) = Entry(
            id = "e",
            name = "喝水",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = target,
            dailyAggregate = aggregate,
            goalDirection = direction,
        )

        val last = targetEntry(EntryDailyAggregate.Last)
        val lastConfig = EntryConfig(
            entries = listOf(last),
            events = listOf(event(today, 100L, 500.0), event(today, 200L, 500.0)),
        )
        assertEquals(500.0, lastConfig.dayLedger(last).countOf(today, 2000.0), 1e-9)
        assertTrue(lastConfig.dayLedger(last).checks.isEmpty())

        val mean = targetEntry(EntryDailyAggregate.Mean)
        val meanConfig = EntryConfig(
            entries = listOf(mean),
            events = listOf(event(today, 100L, 500.0), event(today, 200L, 1500.0)),
        )
        assertEquals(1000.0, meanConfig.dayLedger(mean).countOf(today, 2000.0), 1e-9)

        val sum = targetEntry(EntryDailyAggregate.Sum)
        val sumConfig = EntryConfig(
            entries = listOf(sum),
            events = listOf(event(today, 100L, 1000.0), event(today, 200L, 1000.0)),
        )
        assertTrue(today in sumConfig.dayLedger(sum).checks)

        // 越低越好 + 默认末值：同一天两次体重只取末值判定，不能把 62.5 + 62.0 求和后误判超限。
        val weight = targetEntry(EntryDailyAggregate.Last, target = 65.0, direction = EntryGoalDirection.LOWER_IS_BETTER)
        val weightConfig = EntryConfig(
            entries = listOf(weight),
            events = listOf(event(today, 100L, 62.5), event(today, 200L, 62.0)),
        )
        assertTrue(today in weightConfig.dayLedger(weight).checks)
        assertTrue(weightConfig.dayLedger(weight).counts.isEmpty())
    }

    @Test
    fun `没有记录的那天没有值`() {
        val entry = count(EntryDailyAggregate.Last)
        assertEquals(null, entry.dayValueOf(emptyList(), today))
    }
}
