package hunoia.luno.records.reminder.entry

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.habitDayState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Entry 提醒的纯时间策略（无 Android 依赖）：下一个触发时刻与当天补弹槽。
 *
 * 口径：
 * - 有打卡语义的记录项：排未来的「应打卡日」（DUE）与「逾期日」（OVERDUE，仍可补打）；
 *   休整日（SKIPPED）与已完成（CHECKED）不提醒；未开始（无打卡记录）从今天起每日提醒。
 * - 只记录型（记数 / 随记）：今天没记录则今天该槽提醒，已记录则顺延到明天；今天已记录不补弹。
 */
internal object EntryReminderPolicy {

    /** 未来应打卡日的搜索上界：interval 上限 30，60 天内必能命中下一个应打卡日。 */
    private const val LOOKAHEAD_DAYS = 60L

    /** 某提醒槽下一次触发时刻；无未来应打卡日返回 null。 */
    fun nextTriggerMillis(
        entry: Entry,
        checks: Set<Long>,
        todayEpochDay: Long,
        now: Long,
        slotMinutes: Int,
        weekdays: Set<Int> = emptySet(),
        skipDays: Set<Long> = emptySet(),
    ): Long? {
        val zone = ZoneId.systemDefault()
        if (checks.isEmpty()) {
            // 未开始：从今天起找最近一个「提醒星期 + 记录项排期」都允许且槽未过的日子。
            for (offset in 0L..7L) {
                val day = todayEpochDay + offset
                if (!weekdayAllowed(day, weekdays) || !entryDayAllowed(entry, day)) continue
                val trigger = triggerAtMillis(day, slotMinutes, zone)
                if (trigger > now) return trigger
            }
            return null
        }
        val interval = entry.interval.coerceAtLeast(1)
        var day = todayEpochDay
        while (day <= todayEpochDay + LOOKAHEAD_DAYS) {
            // 应打卡日（DUE）与逾期日（OVERDUE，仍可补打）都要提醒；休整 / 跳过日不提醒。
            // 逾期后每天都提醒（常驻通知按 id 刷新），直到用户补打回到正常周期。
            when (
                habitDayState(
                    checks,
                    day,
                    interval,
                    todayEpochDay,
                    entry.frequencyKind,
                    entry.timesPerWeek,
                    entry.weekdays,
                    skipDays,
                )
            ) {
                HabitDayState.DUE, HabitDayState.OVERDUE -> {
                    if (weekdayAllowed(day, weekdays)) {
                        val trigger = triggerAtMillis(day, slotMinutes, zone)
                        if (trigger > now) return trigger
                    }
                }

                else -> Unit
            }
            day++
        }
        return null
    }

    /** 记录项自身排期是否允许在该日打卡（固定星期 / 每周 N 次周内任意一天）。 */
    private fun entryDayAllowed(entry: Entry, day: Long): Boolean = when (entry.frequencyKind) {
        hunoia.luno.config.model.records.EntryFrequencyKind.WEEKDAYS ->
            LocalDate.ofEpochDay(day).dayOfWeek.value in entry.weekdays

        else -> true
    }

    /** 只记录型（记数 / 随记）：今天没记录则今天该槽提醒，已记录则顺延到明天。 */
    fun nextTriggerMillisQuick(
        recordedToday: Boolean,
        todayEpochDay: Long,
        now: Long,
        slotMinutes: Int,
        weekdays: Set<Int> = emptySet(),
    ): Long? {
        val zone = ZoneId.systemDefault()
        val fromDay = if (recordedToday) todayEpochDay + 1 else todayEpochDay
        var day = fromDay
        while (day <= todayEpochDay + 7) {
            if (weekdayAllowed(day, weekdays)) {
                val trigger = triggerAtMillis(day, slotMinutes, zone)
                if (trigger > now) return trigger
            }
            day++
        }
        return null
    }

    private fun weekdayAllowed(day: Long, weekdays: Set<Int>): Boolean = weekdays.isEmpty() || LocalDate.ofEpochDay(day).dayOfWeek.value in weekdays

    /** 只记录型（记数 / 随记）的补弹槽：今天已记录就不补弹。 */
    fun latestCatchUpSlotQuick(
        entry: Entry,
        recordedToday: Boolean,
        todayEpochDay: Long,
        now: Long,
        lastNotifiedDay: Long,
        lastNotifiedSlot: Int = Int.MIN_VALUE,
    ): Int? {
        if (recordedToday) return null
        val slots = entry.reminderTimes.filter { it.matchesDay(todayEpochDay) }
        if (slots.isEmpty()) return null
        val zone = ZoneId.systemDefault()
        val latestPast = slots.lastOrNull { reminder ->
            triggerAtMillis(todayEpochDay, reminder.minutesOfDay, zone) <= now
        } ?: return null
        val slot = latestPast.minutesOfDay
        return if (lastNotifiedDay == todayEpochDay && lastNotifiedSlot == slot) null else slot
    }

    /**
     * 当天最近一个已过的提醒槽、且该槽还没补弹过时，返回该槽（分钟）；否则 null。
     * 只看最近一个已过槽：用户下午打开应用时，不会把上午所有错过的提醒一次弹完。
     */
    fun latestCatchUpSlot(
        entry: Entry,
        checks: Set<Long>,
        todayEpochDay: Long,
        now: Long,
        lastNotifiedDay: Long,
        lastNotifiedSlot: Int = Int.MIN_VALUE,
        skipDays: Set<Long> = emptySet(),
    ): Int? {
        val slots = entry.reminderTimes.filter { it.matchesDay(todayEpochDay) }
        if (slots.isEmpty()) return null
        val state = habitDayState(
            checks,
            todayEpochDay,
            entry.interval.coerceAtLeast(1),
            todayEpochDay,
            entry.frequencyKind,
            entry.timesPerWeek,
            entry.weekdays,
            skipDays,
        )
        if (state == HabitDayState.CHECKED || state == HabitDayState.SKIPPED) return null
        val zone = ZoneId.systemDefault()
        val latestPast = slots.lastOrNull { reminder ->
            triggerAtMillis(todayEpochDay, reminder.minutesOfDay, zone) <= now
        } ?: return null
        val slot = latestPast.minutesOfDay
        return if (lastNotifiedDay == todayEpochDay && lastNotifiedSlot == slot) null else slot
    }

    private fun triggerAtMillis(day: Long, slotMinutes: Int, zone: ZoneId): Long {
        val date = LocalDate.ofEpochDay(day)
        val safeSlot = slotMinutes.coerceIn(0, 23 * 60 + 59)
        return LocalDateTime.of(
            date.year,
            date.monthValue,
            date.dayOfMonth,
            safeSlot / 60,
            safeSlot % 60,
        ).atZone(zone).toInstant().toEpochMilli()
    }
}
