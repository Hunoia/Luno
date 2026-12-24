package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.LocalDate

/** 记录项日历里一天的状态（由 [habitDayState] 唯一派生）。 */
@Keep
enum class HabitDayState {
    /** 当天已完成全部目标次数。 */
    CHECKED,

    /** 休整日 / 显式跳过日：主色半透明，部件不可点。 */
    SKIPPED,

    /** 应打卡日：空心主色描边，部件可点。 */
    DUE,

    /** 错过应打卡日：弱灰 + 断签描边，仍可补打，但 streak 断。 */
    OVERDUE,

    /** 该日之前没有任何打卡记录（记录项尚未开始）。部件上视为可随时开始。 */
    INACTIVE,
}

/** 规范化打卡星期集合（1=周一…7=周日）。 */
private fun safeWeekdays(weekdays: Set<Int>): Set<Int> = weekdays.filterTo(LinkedHashSet()) { it in 1..7 }

private fun weekStartEpochDay(day: Long): Long = day - (LocalDate.ofEpochDay(day).dayOfWeek.value - 1)

private fun isScheduledWeekday(day: Long, weekdays: Set<Int>): Boolean = LocalDate.ofEpochDay(day).dayOfWeek.value in weekdays

private fun upperBound(sorted: List<Long>, key: Long): Int {
    var lo = 0
    var hi = sorted.size
    while (lo < hi) {
        val mid = (lo + hi) ushr 1
        if (sorted[mid] <= key) lo = mid + 1 else hi = mid
    }
    return lo
}

/** 已排序跳过日里落在 (fromExclusive, toInclusive] 的数量。 */
private fun countSkipsBetween(sortedSkips: List<Long>, fromExclusive: Long, toInclusive: Long): Int {
    if (sortedSkips.isEmpty() || toInclusive <= fromExclusive) return 0
    return (upperBound(sortedSkips, toInclusive) - upperBound(sortedSkips, fromExclusive)).coerceAtLeast(0)
}

/**
 * 每 N 天模式：最新打卡日之后已漏过应打卡日（超期）→ 后续排期从当日重新开始。
 *
 * 历史逾期日仍保留 [HabitDayState.OVERDUE]，连击仍断；只把「今天及以后」的锚点重置到当日，
 * 避免一直刷逾期。跳过日只作中性顺延，不单独触发重排。
 */
private fun shouldRestartFromToday(
    checks: Set<Long>,
    skipList: List<Long>,
    interval: Int,
    today: Long,
    frequencyKind: EntryFrequencyKind,
): Boolean {
    if (frequencyKind != EntryFrequencyKind.INTERVAL) return false
    val latest = checks.filter { it <= today }.maxOrNull() ?: return false
    val effective = (today - latest) - countSkipsBetween(skipList, latest, today)
    return effective > interval.coerceAtLeast(1).toLong()
}

/** 某记录项在某天的状态（带频率 / 跳过日）。 */
fun habitDayState(
    checks: Set<Long>,
    day: Long,
    interval: Int,
    today: Long,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): HabitDayState {
    if (day in checks) return HabitDayState.CHECKED
    if (day in skipDays) return HabitDayState.SKIPPED
    var anchor: Long? = null
    for (c in checks) {
        if (c <= day && (anchor == null || c > anchor)) anchor = c
    }
    if (anchor == null) return HabitDayState.INACTIVE
    val skipList = (skipDays - checks).sorted()
    val days = safeWeekdays(weekdays).ifEmpty { setOf(1) }
    val weekCount: (Long) -> Int = if (frequencyKind == EntryFrequencyKind.WEEKLY) {
        { week ->
            checks.count { weekStartEpochDay(it) == week }
        }
    } else {
        { 0 }
    }
    if (day >= today && shouldRestartFromToday(checks, skipList, interval, today, frequencyKind)) {
        // 超期重排：当日（及之后）以当日为新起点，不再延续历史逾期。
        return dayStateFromAnchor(
            anchor = today,
            day = day,
            interval = interval,
            today = today,
            frequencyKind = frequencyKind,
            timesPerWeek = timesPerWeek,
            weekdays = days,
            checks = checks,
            skipList = skipList,
            weekCount = weekCount,
        )
    }
    return dayStateFromAnchor(
        anchor = anchor,
        day = day,
        interval = interval,
        today = today,
        frequencyKind = frequencyKind,
        timesPerWeek = timesPerWeek,
        weekdays = days,
        checks = checks,
        skipList = skipList,
        weekCount = weekCount,
    )
}

/** 已知最近打卡日 anchor 时的状态判定（各模式共用这一份规则）。 */
private fun dayStateFromAnchor(
    anchor: Long,
    day: Long,
    interval: Int,
    today: Long,
    frequencyKind: EntryFrequencyKind,
    timesPerWeek: Int,
    weekdays: Set<Int>,
    checks: Set<Long>,
    skipList: List<Long>,
    weekCount: (Long) -> Int,
): HabitDayState {
    if (day in checks) return HabitDayState.CHECKED
    return when (frequencyKind) {
        EntryFrequencyKind.INTERVAL -> {
            val safeInterval = interval.coerceAtLeast(1).toLong()
            val skipped = countSkipsBetween(skipList, anchor, day)
            val delta = day - anchor - skipped
            when {
                // 超期重排把当日作为新起点：当日即应打卡，不是休整日。
                anchor == today && day == today -> HabitDayState.DUE

                delta < safeInterval -> HabitDayState.SKIPPED

                delta == safeInterval && day >= today -> HabitDayState.DUE

                else -> HabitDayState.OVERDUE
            }
        }

        EntryFrequencyKind.WEEKDAYS -> if (isScheduledWeekday(day, weekdays)) {
            if (day >= today) HabitDayState.DUE else HabitDayState.OVERDUE
        } else {
            HabitDayState.SKIPPED
        }

        EntryFrequencyKind.WEEKLY -> {
            val quota = timesPerWeek.coerceIn(1, 7)
            if (weekCount(weekStartEpochDay(day)) >= quota) {
                HabitDayState.SKIPPED
            } else if (day >= today) {
                HabitDayState.DUE
            } else {
                HabitDayState.OVERDUE
            }
        }
    }
}

/**
 * 某日可否打卡：已完成 / 跳过日不可点；应打卡、逾期（补打）与尚未开始可点。
 */
fun canCheck(
    checks: Set<Long>,
    day: Long,
    interval: Int,
    today: Long,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): Boolean = when (
    habitDayState(checks, day, interval, today, frequencyKind, timesPerWeek, weekdays, skipDays)
) {
    HabitDayState.DUE, HabitDayState.OVERDUE, HabitDayState.INACTIVE -> true
    HabitDayState.CHECKED, HabitDayState.SKIPPED -> false
}

/**
 * 连续记录（记录项当前 streak）。
 *
 * - `INTERVAL`：连续自然天数（跳过日不破链、不计逾期）；
 * - `WEEKDAYS`：固定星期排期，漏掉某个应打卡星期即断链（当天应打卡未做不算漏）；
 * - `WEEKLY`：连续达成每周配额的周数（当前周未达成前保留此前连续周数）。
 */
fun currentStreak(
    checks: Set<Long>,
    today: Long,
    interval: Int,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): Long {
    if (checks.isEmpty()) return 0
    val quota = timesPerWeek.coerceIn(1, 7)
    if (frequencyKind == EntryFrequencyKind.WEEKLY) return currentWeeklyStreak(checks, today, quota)
    val skipSet = skipDays - checks
    val skipList = skipSet.sorted()
    val sorted = checks.sorted()
    val d0 = sorted.last()
    if (today !in checks) {
        if (frequencyKind == EntryFrequencyKind.INTERVAL) {
            val safeInterval = interval.coerceAtLeast(1).toLong()
            val effective = (today - d0) - countSkipsBetween(skipList, d0, today)
            if (effective > safeInterval) return 0
        } else {
            val days = safeWeekdays(weekdays).ifEmpty { setOf(1) }
            if (hasMissedScheduledDay(d0, today, days, checks, skipSet)) return 0
        }
    }
    var start = d0
    var prev = d0
    for (d in sorted.asReversed().drop(1)) {
        val linked = if (frequencyKind == EntryFrequencyKind.INTERVAL) {
            val safeInterval = interval.coerceAtLeast(1).toLong()
            val effective = (prev - d) - countSkipsBetween(skipList, d, prev)
            effective <= safeInterval
        } else {
            val days = safeWeekdays(weekdays).ifEmpty { setOf(1) }
            !hasMissedScheduledDay(d, prev, days, checks, skipSet)
        }
        if (!linked) break
        start = d
        prev = d
    }
    return (today - start + 1).coerceAtLeast(0)
}

/** 区间 (from, to)（两端不含）内是否有漏掉的应打卡星期。 */
private fun hasMissedScheduledDay(
    from: Long,
    to: Long,
    weekdays: Set<Int>,
    checks: Set<Long>,
    skipSet: Set<Long>,
): Boolean {
    var day = from + 1
    while (day < to) {
        if (day !in checks && day !in skipSet && isScheduledWeekday(day, weekdays)) return true
        day++
    }
    return false
}

/** 最长连续：按模式把相邻打卡串成链，自然日模式取日历跨度，每周模式取连续达成周数。 */
fun longestStreak(
    checks: Set<Long>,
    interval: Int,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): Long {
    if (checks.isEmpty()) return 0L
    if (frequencyKind == EntryFrequencyKind.WEEKLY) {
        return longestWeeklyStreak(checks, timesPerWeek.coerceIn(1, 7))
    }
    val skipSet = skipDays - checks
    val skipList = skipSet.sorted()
    val sorted = checks.sorted()
    val days = safeWeekdays(weekdays).ifEmpty { setOf(1) }
    var start = sorted.first()
    var prev = start
    var best = 0L
    for (day in sorted.drop(1)) {
        val linked = if (frequencyKind == EntryFrequencyKind.INTERVAL) {
            val safeInterval = interval.coerceAtLeast(1).toLong()
            val effective = (day - prev) - countSkipsBetween(skipList, prev, day)
            effective <= safeInterval
        } else {
            !hasMissedScheduledDay(prev, day, days, checks, skipSet)
        }
        if (linked) {
            prev = day
        } else {
            best = maxOf(best, prev - start + 1)
            start = day
            prev = day
        }
    }
    return maxOf(best, prev - start + 1)
}

private fun currentWeeklyStreak(checks: Set<Long>, today: Long, quota: Int): Long {
    val counts = checks.groupingBy { weekStartEpochDay(it) }.eachCount()
    val currentWeek = weekStartEpochDay(today)
    var week = if ((counts[currentWeek] ?: 0) >= quota) currentWeek else currentWeek - 7
    var weeks = 0L
    while ((counts[week] ?: 0) >= quota) {
        weeks++
        week -= 7
    }
    return weeks
}

private fun longestWeeklyStreak(checks: Set<Long>, quota: Int): Long {
    val met = checks.groupingBy { weekStartEpochDay(it) }.eachCount()
        .filterValues { it >= quota }
        .keys
        .sorted()
    if (met.isEmpty()) return 0L
    var best = 1L
    var run = 1L
    for (i in 1 until met.size) {
        if (met[i] - met[i - 1] == 7L) run++ else run = 1
        if (run > best) best = run
    }
    return best
}

/** 点阵里一个格子的状态。 */
@Keep
data class HabitDot(
    val day: Long,
    val state: HabitDayState,
    /** 当日已完成数量（打卡=次数，计数=数量）；已完成日 = [target]。 */
    val count: Double = 0.0,
    /** 当日目标（打卡=次数≤20，计数=数量）；1 表示单次记录项。 */
    val target: Double = 1.0,
) {
    /** 部分完成（未达标但已至少记录一点）。 */
    val isPartial: Boolean
        get() = target > 1.0 && count > 0.0 && count < target

    /** 完成进度 0..1；已完成日 = 1。 */
    val progress: Float
        get() = if (target <= 0.0) 0f else (count / target).toFloat().coerceIn(0f, 1f)
}

/** 最近 [n] 个自然日（含今天）的点阵，旧 → 新。 */
fun lastNDaysDots(
    checks: Set<Long>,
    today: Long,
    interval: Int,
    n: Int,
    counts: Map<Long, Double> = emptyMap(),
    target: Double = 1.0,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): List<HabitDot> {
    val count = n.coerceAtLeast(1)
    val safeTarget = target.coerceAtLeast(1e-9)
    val sorted = checks.sorted()
    val skipSet = skipDays - checks
    val skipList = skipSet.sorted()
    val days = safeWeekdays(weekdays).ifEmpty { setOf(1) }
    val weekCounts: Map<Long, Int> = if (frequencyKind == EntryFrequencyKind.WEEKLY) {
        checks.groupingBy { weekStartEpochDay(it) }.eachCount()
    } else {
        emptyMap()
    }
    val restartFromToday = shouldRestartFromToday(checks, skipList, interval, today, frequencyKind)
    val firstDay = today - (count - 1)
    var idx = -1
    while (idx + 1 < sorted.size && sorted[idx + 1] < firstDay) idx++
    val out = ArrayList<HabitDot>(count)
    for (off in count - 1 downTo 0) {
        val day = today - off
        while (idx + 1 < sorted.size && sorted[idx + 1] <= day) idx++
        val anchor = if (idx >= 0) sorted[idx] else null
        val done = anchor == day
        val state = when {
            done -> HabitDayState.CHECKED

            day in skipSet -> HabitDayState.SKIPPED

            day >= today && restartFromToday -> HabitDayState.DUE

            anchor == null -> HabitDayState.INACTIVE

            else -> dayStateFromAnchor(
                anchor = anchor,
                day = day,
                interval = interval,
                today = today,
                frequencyKind = frequencyKind,
                timesPerWeek = timesPerWeek,
                weekdays = days,
                checks = checks,
                skipList = skipList,
                weekCount = { week -> weekCounts[week] ?: 0 },
            )
        }
        out += HabitDot(
            day = day,
            state = state,
            count = if (done) safeTarget else (counts[day] ?: 0.0).coerceIn(0.0, safeTarget),
            target = safeTarget,
        )
    }
    return out
}

/** 记录项详情页的统计快照。 */
@Keep
data class HabitStats(
    val currentStreak: Long = 0L,
    val longestStreak: Long = 0L,
    val checkCount: Int = 0,
    /** 窗口内应打卡日（每周模式为应达成周）的完成率 0..1；没有应打卡日时为 null。 */
    val completionRate: Float? = null,
    /** 一~日 7 项，窗口内每天的达标次数。 */
    val weekdayCounts: List<Int> = List(7) { 0 },
) {
    /** 打卡最多的一天（0=周一…6=周日）；没有打卡时为 null。 */
    val bestWeekday: Int?
        get() {
            val max = weekdayCounts.maxOrNull() ?: return null
            return if (max <= 0) null else weekdayCounts.indexOf(max)
        }
}

/**
 * 汇总 [checks] 在最近 [windowDays] 天（含今天）内的统计。
 *
 * 完成率只算应打卡日 / 应达成周：跳过日、记录项开始前的 INACTIVE 日不计；今天未完成不计入分母。
 * 逾期日计入分母（漏打就是没完成）。
 */
fun habitStats(
    checks: Set<Long>,
    today: Long,
    interval: Int,
    windowDays: Int = EntryDetailDays,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): HabitStats {
    val safeWindow = windowDays.coerceAtLeast(1).toLong()
    val firstDay = today - safeWindow + 1
    if (checks.isEmpty()) return HabitStats()
    val weekdaysDist = IntArray(7)
    var checkCount = 0
    for (day in checks) {
        if (day !in firstDay..today) continue
        checkCount++
        weekdaysDist[LocalDate.ofEpochDay(day).dayOfWeek.value - 1]++
    }
    if (frequencyKind == EntryFrequencyKind.WEEKLY) {
        val quota = timesPerWeek.coerceIn(1, 7)
        val countsByWeek = checks.groupingBy { weekStartEpochDay(it) }.eachCount()
        val firstCheckWeek = if (checks.isEmpty()) weekStartEpochDay(firstDay) else weekStartEpochDay(checks.min())
        var week = maxOf(weekStartEpochDay(firstDay), firstCheckWeek)
        val currentWeek = weekStartEpochDay(today)
        var expected = 0
        var done = 0
        while (week <= currentWeek) {
            val met = (countsByWeek[week] ?: 0) >= quota
            if (week == currentWeek) {
                if (met) {
                    expected++
                    done++
                }
            } else {
                expected++
                if (met) done++
            }
            week += 7
        }
        return HabitStats(
            currentStreak = currentWeeklyStreak(checks, today, quota),
            longestStreak = longestWeeklyStreak(checks, quota),
            checkCount = checkCount,
            completionRate = if (expected > 0) done.toFloat() / expected else null,
            weekdayCounts = weekdaysDist.toList(),
        )
    }
    val skipSet = skipDays - checks
    val skipList = skipSet.sorted()
    val days = safeWeekdays(weekdays).ifEmpty { setOf(1) }
    var expected = 0
    var done = 0
    val sorted = checks.sorted()
    var idx = -1
    while (idx + 1 < sorted.size && sorted[idx + 1] < firstDay) idx++
    var day = firstDay
    while (day <= today) {
        while (idx + 1 < sorted.size && sorted[idx + 1] <= day) idx++
        val anchor = if (idx >= 0) sorted[idx] else null
        if (day == today) {
            if (anchor == day) {
                expected++
                done++
            }
        } else if (day in skipSet) {
            // 显式跳过日不计入分母
        } else if (anchor != null) {
            when (
                dayStateFromAnchor(
                    anchor = anchor,
                    day = day,
                    interval = interval,
                    today = today,
                    frequencyKind = frequencyKind,
                    timesPerWeek = timesPerWeek,
                    weekdays = days,
                    checks = checks,
                    skipList = skipList,
                    weekCount = { 0 },
                )
            ) {
                HabitDayState.CHECKED -> {
                    expected++
                    done++
                }

                HabitDayState.OVERDUE -> expected++

                else -> Unit
            }
        }
        day++
    }
    return HabitStats(
        currentStreak = currentStreak(checks, today, interval, frequencyKind, timesPerWeek, days, skipSet),
        longestStreak = longestStreak(checks, interval, frequencyKind, timesPerWeek, days, skipSet),
        checkCount = checkCount,
        completionRate = if (expected > 0) done.toFloat() / expected else null,
        weekdayCounts = weekdaysDist.toList(),
    )
}

/** 面板部件参数：`internal.habitHistory` / `internal.habitHeatmap` 指向的记录项。 */
@androidx.annotation.Keep
@kotlinx.serialization.Serializable
data class EntryWidgetParams(val entryId: String)
