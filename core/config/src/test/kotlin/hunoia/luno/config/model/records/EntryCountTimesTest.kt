package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 打卡的「每日 N 次」（旧次数型习惯在统一记录项模型里的形态）。
 *
 * 守住四条判据：
 * - 没做满不算达标，做满才算今天做到；
 * - 未做满时保留**部分进度**（次数 / 目标）；
 * - 次数型打卡一律整数展示（不出现 "2.0/5.0"）；
 * - 派生口径一致：[Entry.countTimes] 与达标判定同源。
 */
class EntryCountTimesTest {

    private val today = 900L

    private fun check(times: Int) = Entry(
        id = "c",
        name = "喝水",
        form = EntryForm.CHECK,
        target = EntryTarget.TARGET,
        dailyTarget = times.toDouble(),
    )

    private fun event(day: Long, ts: Long, value: Double) = EntryEvent.of(entryId = "c", ts = ts, value = value, day = day)

    private fun configOf(entry: Entry, values: List<Double>): EntryConfig = EntryConfig(
        entries = listOf(entry),
        events = values.mapIndexed { index, value -> event(today, today + index, value) },
    )

    @Test
    fun `没做满不算达标`() {
        val entry = check(5)
        val config = configOf(entry, listOf(1.0, 1.0, 1.0))
        assertFalse(config.isDoneOn(entry, today))
        assertEquals(3.0, config.dayCountOf(entry, today), 1e-9)
    }

    @Test
    fun `做满次数算达标`() {
        val entry = check(5)
        val config = configOf(entry, listOf(1.0, 1.0, 1.0, 1.0, 1.0))
        assertTrue(config.isDoneOn(entry, today))
        assertEquals(5.0, config.dayCountOf(entry, today), 1e-9)
    }

    @Test
    fun `未做满时保留部分进度`() {
        val entry = check(5)
        val ledger = configOf(entry, listOf(1.0, 1.0)).dayLedger(entry)
        assertEquals(2.0, ledger.counts.getValue(today), 1e-9)
        assertFalse(today in ledger.checks)
    }

    @Test
    fun `计数派生与达标判定同源`() {
        assertEquals(5, check(5).countTimes)
        // 打卡一次：次数恒 1。
        assertEquals(
            1,
            Entry(id = "d", name = "读书", form = EntryForm.CHECK, target = EntryTarget.DONE).countTimes,
        )
        // 计数项不走「每日次数」。
        assertEquals(
            1,
            Entry(id = "n", name = "体重", form = EntryForm.COUNT, target = EntryTarget.TARGET, dailyTarget = 70.0).countTimes,
        )
    }

    @Test
    fun `次数型打卡一律整数展示`() {
        assertTrue(check(5).isCountTarget)
        assertEquals("3/5", check(5).progressText(3.0, false))
        assertEquals("5/5", check(5).progressText(5.0, true))
        // 计数项的直接录入是测量值：按小数位展示，不受打卡口径影响。
        val measurement = Entry(
            id = "w",
            name = "体重",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 70.0,
            decimals = 1,
        )
        assertFalse(measurement.isCountTarget)
    }
}
