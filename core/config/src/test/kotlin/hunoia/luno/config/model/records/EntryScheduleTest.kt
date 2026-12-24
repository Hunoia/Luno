package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 记录项频率（每 N 天 / 每周 N 次 / 指定星期）与显式跳过日的排期 / 连击 / 统计 / 强度分。 */
class EntryScheduleTest {

    // 2026-11-09 周一
    private val monday = LocalDate.of(2026, 11, 9).toEpochDay()

    private fun entry(
        kind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
        interval: Int = 1,
        timesPerWeek: Int = 3,
        weekdays: Set<Int> = emptySet(),
    ) = Entry(
        id = "e",
        name = "跑步",
        form = EntryForm.CHECK,
        target = EntryTarget.DONE,
        interval = interval,
        frequencyKind = kind,
        timesPerWeek = timesPerWeek,
        weekdays = weekdays,
    )

    private fun Entry.state(checks: Set<Long>, day: Long, today: Long = day, skips: Set<Long> = emptySet()) = habitDayState(checks, day, interval, today, frequencyKind, timesPerWeek, weekdays, skips)

    private fun Entry.streak(checks: Set<Long>, today: Long, skips: Set<Long> = emptySet()) = currentStreak(checks, today, interval, frequencyKind, timesPerWeek, weekdays, skips)

    private fun Entry.longest(checks: Set<Long>, skips: Set<Long> = emptySet()) = longestStreak(checks, interval, frequencyKind, timesPerWeek, weekdays, skips)

    private fun Entry.stats(checks: Set<Long>, today: Long, skips: Set<Long> = emptySet(), window: Int = 365) = habitStats(checks, today, interval, window, frequencyKind, timesPerWeek, weekdays, skips)

    @Test
    fun `weekdays schedule marks due overdue rest and skipped`() {
        val e = entry(kind = EntryFrequencyKind.WEEKDAYS, weekdays = setOf(1, 3, 5))
        val checks = setOf(monday - 7) // 上周一已打，已开始
        // 本周三（monday + 2）是应打卡日 → 今天 DUE；周二、周四 → SKIPPED（休整）
        assertEquals(HabitDayState.DUE, e.state(checks, monday + 2, today = monday + 2))
        assertEquals(HabitDayState.SKIPPED, e.state(checks, monday + 1, today = monday + 2))
        assertEquals(HabitDayState.SKIPPED, e.state(checks, monday + 3, today = monday + 2))
        // 周三未打，到了周四 → 周三 OVERDUE；周四本身是休息日
        assertEquals(HabitDayState.OVERDUE, e.state(checks, monday + 2, today = monday + 3))
        assertEquals(HabitDayState.SKIPPED, e.state(checks, monday + 3, today = monday + 3))
        // 历史未打卡且尚无任何打卡记录 → INACTIVE
        assertEquals(HabitDayState.INACTIVE, e.state(emptySet(), monday + 2, today = monday + 2))
    }

    @Test
    fun `weekdays streak breaks when a scheduled weekday is missed`() {
        val e = entry(kind = EntryFrequencyKind.WEEKDAYS, weekdays = setOf(1, 3, 5))
        // 上周三、周五 + 本周一、周三 连续 → 未漏任何应打卡日
        val good = setOf(monday - 5, monday - 3, monday, monday + 2)
        // 到今天周五（尚未打卡，不算漏）：链条从上周三开始
        assertEquals(monday + 4 - (monday - 5) + 1, e.streak(good, monday + 4))
        assertEquals(monday + 2 - (monday - 5) + 1, e.longest(good))
        // 漏掉本周一：本周三、周五与上周链条断，当前链从本周三开始
        val missed = setOf(monday - 5, monday - 3, monday + 2)
        assertEquals(monday + 4 - (monday + 2) + 1, e.streak(missed, monday + 4))
        assertEquals(monday - 3 - (monday - 5) + 1, e.longest(missed))
    }

    @Test
    fun `weekly quota marks days and counts streaks in weeks`() {
        val e = entry(kind = EntryFrequencyKind.WEEKLY, timesPerWeek = 3)
        // 上周（周一到周三）打满 3 次
        val lastWeek = setOf(monday - 7, monday - 6, monday - 5)
        // 本周周一、周二各打一次，未满 3 次
        val checks = lastWeek + setOf(monday, monday + 1)
        // 本周周三仍在配额未满 → DUE
        assertEquals(HabitDayState.DUE, e.state(checks, monday + 2, today = monday + 2))
        // 上周配额已满：上周四（非打卡）是 SKIPPED（不算逾期）
        assertEquals(HabitDayState.SKIPPED, e.state(checks, monday - 4, today = monday + 2))
        // 当前周尚未达成：连击保留上周的 1 周
        assertEquals(1L, e.streak(checks, monday + 2))
        // 补上本周第 3 次（周三）→ 当前连击 2 周，最长 2 周
        val metBoth = checks + setOf(monday + 2)
        assertEquals(2L, e.streak(metBoth, monday + 2))
        assertEquals(2L, e.longest(metBoth))
        // 本周剩余日子视为已达成后的休息日
        assertEquals(HabitDayState.SKIPPED, e.state(metBoth, monday + 3, today = monday + 3))
        // 统计：上周达成 + 本周达成 = 2/2
        val stats = e.stats(metBoth, monday + 3)
        assertEquals(1f, stats.completionRate!!, 1e-6f)
        assertEquals(2L, stats.currentStreak)
        assertEquals(2L, stats.longestStreak)
    }

    @Test
    fun `weekly stats counts missed weeks in denominator`() {
        val e = entry(kind = EntryFrequencyKind.WEEKLY, timesPerWeek = 2)
        // 上周只打 1 次（未达成），本周 2 次（达成）
        val checks = setOf(monday - 7, monday, monday + 1)
        val stats = e.stats(checks, monday + 1)
        assertEquals(1f / 2f, stats.completionRate!!, 1e-6f)
        assertEquals(1L, stats.currentStreak)
        assertEquals(1L, stats.longestStreak)
    }

    @Test
    fun `explicit skip day does not break streak or completion denominator`() {
        val e = entry(interval = 1)
        val checks = setOf(monday - 2, monday) // 上周六、本周一（中间周日跳过）
        val skips = setOf(monday - 1)
        // 今天周二未打：跳过周日不破链
        assertEquals(4L, e.streak(checks, monday + 1, skips))
        assertEquals(3L, e.longest(checks, skips))
        assertEquals(HabitDayState.SKIPPED, e.state(checks, monday - 1, today = monday + 1, skips = skips))
        // 今天（周二）应打卡，跳过不延后应打卡窗口（interval=1 → 周一之后到周二已到应打卡日；effective=1 → DUE）
        assertEquals(HabitDayState.DUE, e.state(checks, monday + 1, today = monday + 1, skips = skips))
        // 跳过日不计入完成率分母
        val stats = e.stats(checks, monday + 1, skips, window = 5)
        assertEquals(1f, stats.completionRate!!, 1e-6f)
    }

    @Test
    fun `skip day is neutral for score`() {
        val checks = (0L until 5L).map { monday + it }.toSet()
        val e = entry(interval = 1)
        val base = habitScore(
            checks,
            emptyMap(),
            1.0,
            1,
            monday + 4,
            monday,
            frequencyKind = e.frequencyKind,
            timesPerWeek = e.timesPerWeek,
            weekdays = e.weekdays,
        )
        val withSkipToday = habitScore(
            checks,
            emptyMap(),
            1.0,
            1,
            monday + 5,
            monday,
            frequencyKind = e.frequencyKind,
            timesPerWeek = e.timesPerWeek,
            weekdays = e.weekdays,
            skipDays = setOf(monday + 5),
        )
        assertEquals(base, withSkipToday, 1e-9)
    }

    @Test
    fun `weekly score gives positive progress and weekday schedule affects canCheck`() {
        val weekly = entry(kind = EntryFrequencyKind.WEEKLY, timesPerWeek = 2)
        val checks = setOf(monday, monday + 1)
        val score = habitScore(
            checks,
            emptyMap(),
            1.0,
            1,
            monday + 1,
            monday,
            frequencyKind = weekly.frequencyKind,
            timesPerWeek = weekly.timesPerWeek,
            weekdays = weekly.weekdays,
        )
        assertTrue(score > 0.0)
        val weekdays = entry(kind = EntryFrequencyKind.WEEKDAYS, weekdays = setOf(1))
        assertTrue(
            canCheck(
                setOf(monday - 7),
                monday + 7,
                weekdays.interval,
                monday + 7,
                weekdays.frequencyKind,
                weekdays.timesPerWeek,
                weekdays.weekdays,
            ),
        )
        assertFalse(
            canCheck(
                setOf(monday - 7),
                monday + 1,
                weekdays.interval,
                monday + 1,
                weekdays.frequencyKind,
                weekdays.timesPerWeek,
                weekdays.weekdays,
            ),
        )
    }

    @Test
    fun `overdue gap restarts schedule from today`() {
        val e = entry(interval = 2)
        val checks = setOf(monday - 4)
        // 历史逾期日仍 OVERDUE；今天漏打超期则从当日重排为 DUE（连击仍断）。
        assertEquals(HabitDayState.OVERDUE, habitDayState(checks, monday - 2, 2, monday))
        assertEquals(HabitDayState.OVERDUE, habitDayState(checks, monday - 1, 2, monday))
        assertEquals(HabitDayState.DUE, habitDayState(checks, monday, 2, monday))
        assertEquals(0L, e.streak(checks, monday))
        val stats = e.stats(checks, monday, window = 5)
        assertEquals(1f / 3f, stats.completionRate!!, 1e-6f)
        // 若今天补打，则重新以今天为锚点：明天休整、后天应打卡。
        val restarted = checks + monday
        assertEquals(HabitDayState.SKIPPED, habitDayState(restarted, monday + 1, 2, monday + 2))
        assertEquals(HabitDayState.DUE, habitDayState(restarted, monday + 2, 2, monday + 2))
    }

    @Test
    fun `skip events stay out of ledger and values`() {
        val e = entry(interval = 1)
        val events = listOf(
            EntryEvent.of("e", ts = monday, value = 1.0, day = monday),
            EntryEvent(id = "skip:e:${monday + 1}", entryId = "e", ts = monday + 1, day = monday + 1, skip = true),
        )
        val ledger = e.dayLedgerOf(events)
        assertEquals(setOf(monday), ledger.checks)
        assertEquals(setOf(monday + 1), ledger.skips)
        assertEquals(null, e.dayValueOf(events, monday + 1))
        // normalized 保留新字段
        val custom = e.copy(frequencyKind = EntryFrequencyKind.WEEKDAYS, weekdays = setOf(0, 2, 9)).normalized()
        assertEquals(EntryFrequencyKind.WEEKDAYS, custom.frequencyKind)
        assertEquals(setOf(2), custom.weekdays)
        assertEquals(7, e.copy(timesPerWeek = 99).normalized().timesPerWeek)
    }
}
