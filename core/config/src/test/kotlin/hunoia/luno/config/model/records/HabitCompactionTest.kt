package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Random

/**
 * 压缩摘要的不变量：明细裁剪之后，长期统计必须与「从不裁剪」的参考实现完全一致。
 *
 * 参考实现只用全量打卡日集合（[referenceChecks]）重算；被测实现每天写一次 + 裁剪一次，
 * 模拟真实使用路径（写入 → 惰性裁剪）。
 */
class HabitCompactionTest {

    private val habit = Habit(id = "h", name = "读一页", interval = 1)
    private val habitEveryThree = Habit(id = "h3", name = "每三日", interval = 3)

    @Test
    fun `每日习惯：三年随机打卡后统计与全量参考一致`() {
        assertMatchesReference(habit, seed = 42, interval = 1)
    }

    @Test
    fun `每三日习惯：链跨越窗口边界仍保真`() {
        assertMatchesReference(habitEveryThree, seed = 7, interval = 3)
    }

    @Test
    fun `补卡与取消打卡不会让摘要漂移`() {
        val start = LocalDate.of(2024, 1, 1).toEpochDay()
        val random = Random(99L)
        var config = HabitConfig().addHabit(habit)
        val reference = sortedSetOf<Long>()

        for (day in start..(start + 1100)) {
            when (random.nextInt(10)) {
                0, 1 -> Unit

                else -> {
                    config = config.withCheck(habit.id, day)
                    reference += day
                }
            }
            // 偶尔回退到最近 30 天里补卡 / 取消，覆盖「写历史」的两条路径。
            if (day % 17 == 0L) {
                val target = day - random.nextInt(30).toLong()
                if (target >= start) {
                    if (target in reference) {
                        config = config.withoutCheck(habit.id, target)
                        reference -= target
                    } else {
                        config = config.withCheck(habit.id, target)
                        reference += target
                    }
                }
            }
            config = config.pruneChecks(day, HabitDetailDays)
            // 回改历史后「最长连击」按单调口径保留（曾经达到过），其余量仍要逐项精确。
            if (day % 11 == 0L) assertSnapshot(config, reference, day, habit, bestExact = false)
        }
        assertSnapshot(config, reference, start + 1100, habit, bestExact = false)
    }

    @Test
    fun `当前连击在裁剪边界处不会缩到窗口长度`() {
        val start = LocalDate.of(2023, 1, 1).toEpochDay()
        var config = HabitConfig().addHabit(habit)
        val last = start + 800
        for (day in start..last) {
            config = config.withCheck(habit.id, day).pruneChecks(day, HabitDetailDays)
        }
        // 明细只剩最近 365 天，但连击是真实的 801 天。
        assertEquals(801L, config.currentStreakOf(habit.id, last))
        assertEquals(801L, config.habitStats(habit, last).longestStreak)
        assertEquals(801L, config.habitStats(habit, last).currentStreak)
        assertEquals(801, config.habitStats(habit, last).checkCount)
        // 明细确实被裁掉了。
        assertEquals(HabitDetailDays + 1, config.checks[habit.id].orEmpty().size)
    }

    @Test
    fun `旧数据没有摘要时长连击仍按明细保真`() {
        val today = LocalDate.of(2026, 1, 1).toEpochDay()
        // 40 天连击结束于 11 天前，近 3 天又断着打了两天：当前链只有 1 天，历史最长必须仍是 40。
        val oldStreak = (0 until 40).map { today - 50 + it }.toSet()
        val recent = setOf(today - 2, today)
        val config = HabitConfig(
            habits = listOf(habit),
            checks = mapOf(habit.id to oldStreak + recent),
        )
        val stats = config.habitStats(habit, today)
        assertEquals(40L, stats.longestStreak)
        assertEquals(1L, stats.currentStreak)
        assertEquals((oldStreak + recent).size, stats.checkCount)
    }

    private fun assertMatchesReference(habit: Habit, seed: Int, interval: Int) {
        val start = LocalDate.of(2023, 1, 1).toEpochDay()
        val random = Random(seed.toLong())
        var config = HabitConfig().addHabit(habit)
        val reference = sortedSetOf<Long>()

        for (day in start..(start + 1095)) {
            // 平均 7 天打 5 次：既有连续段，也有漏打。
            if (random.nextInt(7) != 0) {
                config = config.withCheck(habit.id, day)
                reference += day
            }
            config = config.pruneChecks(day, HabitDetailDays)
            if (day % 13 == 0L) assertSnapshot(config, reference, day, habit)
        }
        assertSnapshot(config, reference, start + 1095, habit)
        assertSnapshot(config, reference, start + 1095, habit, interval)
    }

    private fun assertSnapshot(
        config: HabitConfig,
        reference: Set<Long>,
        today: Long,
        habit: Habit,
        interval: Int = habit.interval,
        bestExact: Boolean = true,
    ) {
        val stats = config.habitStats(habit, today)
        val expectedCurrent = currentStreak(reference, today, interval)
        val expectedBest = longestStreak(reference, interval)
        assertEquals("current @ $today", expectedCurrent, stats.currentStreak)
        if (bestExact) {
            assertEquals("best @ $today", expectedBest, stats.longestStreak)
        } else {
            assertTrue("best @ $today", stats.longestStreak >= expectedBest)
        }
        assertEquals("total @ $today", reference.size, stats.checkCount)
        assertEquals("weekday @ $today", weekdayCounts(reference), stats.weekdayCounts)
    }

    private fun weekdayCounts(checks: Set<Long>): List<Int> {
        val counts = IntArray(7)
        checks.forEach { counts[LocalDate.ofEpochDay(it).dayOfWeek.value - 1]++ }
        return counts.toList()
    }
}
