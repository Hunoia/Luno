package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HabitStatsTest {
    private val today = LocalDate.of(2026, 6, 15).toEpochDay()

    @Test
    fun `空记录给出空统计`() {
        val stats = habitStats(emptySet(), today, interval = 1)
        assertEquals(0L, stats.currentStreak)
        assertEquals(0L, stats.longestStreak)
        assertEquals(0, stats.checkCount)
        assertNull(stats.completionRate)
        assertEquals(List(7) { 0 }, stats.weekdayCounts)
        assertNull(stats.bestWeekday)
    }

    @Test
    fun `每日连续按自然天数计`() {
        val checks = setOf(today - 2, today - 1, today)
        val stats = habitStats(checks, today, interval = 1)
        assertEquals(3L, stats.currentStreak)
        assertEquals(3L, stats.longestStreak)
        assertEquals(3, stats.checkCount)
        assertEquals(1f, stats.completionRate)
    }

    @Test
    fun `漏打后的当前连续与最长连续分开计算`() {
        val checks = setOf(today - 5, today - 4, today - 1)
        val stats = habitStats(checks, today, interval = 1)
        assertEquals(2L, stats.currentStreak)
        assertEquals(2L, stats.longestStreak)
        assertEquals(3, stats.checkCount)
        assertEquals(0.6f, stats.completionRate)
    }

    @Test
    fun `每三日按间隔串链`() {
        val checks = setOf(today - 9, today - 6, today - 3)
        val stats = habitStats(checks, today, interval = 3)
        assertEquals(10L, stats.currentStreak)
        assertEquals(7L, stats.longestStreak)
        assertEquals(3, stats.checkCount)
        assertEquals(1f, stats.completionRate)
    }

    @Test
    fun `完成率排除跳过日与开始前的日子`() {
        val checks = setOf(today - 6, today - 3)
        val stats = habitStats(checks, today, interval = 3)
        // 只有 today-6 / today-3 两个应打卡日，且都完成；跳过日不计。
        assertEquals(1f, stats.completionRate)
    }

    @Test
    fun `窗口外的打卡不计入完成数与星期分布`() {
        val old = today - HabitHistoryRetentionDays - 10
        val stats = habitStats(setOf(old), today, interval = 1)
        assertEquals(0, stats.checkCount)
        assertEquals(List(7) { 0 }, stats.weekdayCounts)
        assertEquals(1L, stats.longestStreak)
        assertEquals(0f, stats.completionRate)
    }

    @Test
    fun `星期分布按周一到周日归位`() {
        val monday = LocalDate.of(2026, 6, 15).toEpochDay()
        assertTrue(LocalDate.ofEpochDay(monday).dayOfWeek == DayOfWeek.MONDAY)
        val checks = setOf(monday - 7, monday, monday - 1)
        val stats = habitStats(checks, monday, interval = 1)
        assertEquals(2, stats.weekdayCounts[DayOfWeek.MONDAY.value - 1])
        assertEquals(1, stats.weekdayCounts[DayOfWeek.SUNDAY.value - 1])
        assertEquals(DayOfWeek.MONDAY.value - 1, stats.bestWeekday)
    }
}
