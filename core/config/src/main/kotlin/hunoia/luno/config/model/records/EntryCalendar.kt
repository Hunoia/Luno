package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.LocalDate

/** 记录项日历里一天的状态（由 [habitDayState] 唯一派生）。 */
@Keep
enum class HabitDayState {
    /** 当天已完成全部目标次数。 */
    CHECKED,

    /** 两个应打卡日之间的休整日：主色半透明，部件不可点。 */
    SKIPPED,

    /** 应打卡日：空心主色描边，部件可点。 */
    DUE,

    /** 错过应打卡日：弱灰 + 断签描边，仍可补打，但 streak 断。 */
    OVERDUE,

    /** 该日之前没有任何打卡记录（记录项尚未开始）。部件上视为可随时开始。 */
    INACTIVE,
}

/**
 * [day] 的状态：取 `≤ day` 的最近完成日 c，按 `day − c` 与 [interval] 比较。
 * 只向后看，因为历史可以补卡，未来的记录不该倒推历史；[today] 用于把「已过去的应打卡日」
 * 判为逾期。
 */
fun habitDayState(checks: Set<Long>, day: Long, interval: Int, today: Long): HabitDayState {
    val safeInterval = interval.coerceAtLeast(1).toLong()
    var anchor: Long? = null
    for (c in checks) {
        if (c <= day && (anchor == null || c > anchor)) anchor = c
    }
    val last = anchor ?: return HabitDayState.INACTIVE
    val delta = day - last
    return when {
        delta == 0L -> HabitDayState.CHECKED
        delta < safeInterval -> HabitDayState.SKIPPED
        delta == safeInterval && day >= today -> HabitDayState.DUE
        else -> HabitDayState.OVERDUE
    }
}

/**
 * 某日可否打卡：已完成 / 跳过日不可点；应打卡、逾期（补打）与尚未开始可点。
 */
fun canCheck(checks: Set<Long>, day: Long, interval: Int, today: Long): Boolean = when (habitDayState(checks, day, interval, today)) {
    HabitDayState.DUE, HabitDayState.OVERDUE, HabitDayState.INACTIVE -> true
    HabitDayState.CHECKED, HabitDayState.SKIPPED -> false
}

/**
 * 连续自然天数（记录项当前 streak）。与 [habitDayState] 同一套「每 x 日」语义：
 * - [checks] 为空 → 0；
 * - 今天未打且已过最近打卡日 c 的应打卡日 c + x（即 today > c + x，逾期）→ streak 断为 0；
 * - 否则从最近打卡日往前找「相邻打卡间隔 ≤ x」的最长连续链，
 *   连续自然天数 = 今天 − 链起点 + 1。
 */
fun currentStreak(checks: Set<Long>, today: Long, interval: Int): Long {
    if (checks.isEmpty()) return 0
    val safeInterval = interval.coerceAtLeast(1)
    val d0 = checks.max()
    if (today !in checks && d0 + safeInterval < today) return 0
    var start = d0
    var prev = d0
    for (d in checks.sortedDescending().drop(1)) {
        if (prev - d <= safeInterval) {
            start = d
            prev = d
        } else {
            break
        }
    }
    return (today - start + 1).coerceAtLeast(0)
}

/** 最长连续：把相邻间隔 ≤ interval 的打卡日串成链，连续天数 = 链尾 − 链首 + 1。 */
fun longestStreak(checks: Set<Long>, interval: Int): Long {
    if (checks.isEmpty()) return 0L
    val safeInterval = interval.coerceAtLeast(1).toLong()
    val sorted = checks.sorted()
    var start = sorted.first()
    var prev = start
    var best = 0L
    for (day in sorted.drop(1)) {
        if (day - prev <= safeInterval) {
            prev = day
        } else {
            best = maxOf(best, prev - start + 1)
            start = day
            prev = day
        }
    }
    return maxOf(best, prev - start + 1)
}

/** 点阵里一个格子的状态。 */
@Keep
data class HabitDot(
    val day: Long,
    val state: HabitDayState,
    /** 当日已完成次数；已完成日 = [target]。 */
    val count: Int = 0,
    /** 当日目标次数；1 表示单次记录项。 */
    val target: Int = 1,
) {
    /** 部分完成（未达标但已至少完成一次）。 */
    val isPartial: Boolean
        get() = target > 1 && count in 1 until target

    /** 完成进度 0..1；已完成日 = 1。 */
    val progress: Float
        get() = if (target <= 0) 0f else (count.toFloat() / target).coerceIn(0f, 1f)
}

/** 最近 [n] 个自然日（含今天）的点阵，旧 → 新。 */
fun lastNDaysDots(
    checks: Set<Long>,
    today: Long,
    interval: Int,
    n: Int,
    counts: Map<Long, Int> = emptyMap(),
    target: Int = 1,
): List<HabitDot> {
    val count = n.coerceAtLeast(1)
    val safeTarget = target.coerceIn(1, EntryMaxDailyTarget)
    return (count - 1 downTo 0).map { off ->
        val day = today - off
        val done = day in checks
        HabitDot(
            day = day,
            state = habitDayState(checks, day, interval, today),
            count = if (done) safeTarget else (counts[day] ?: 0).coerceIn(0, safeTarget),
            target = safeTarget,
        )
    }
}

/** 记录项详情页的统计快照。 */
@Keep
data class HabitStats(
    val currentStreak: Long = 0L,
    val longestStreak: Long = 0L,
    val checkCount: Int = 0,
    /** 窗口内应打卡日的完成率 0..1；没有应打卡日时为 null。 */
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
 * 完成率只算应打卡日：跳过日、记录项开始前的 INACTIVE 日不计；今天未完成不计入分母。
 * 逾期日计入分母（漏打就是没完成）。
 */
fun habitStats(
    checks: Set<Long>,
    today: Long,
    interval: Int,
    windowDays: Int = EntryDetailDays,
): HabitStats {
    val safeWindow = windowDays.coerceAtLeast(1).toLong()
    val firstDay = today - safeWindow + 1
    var expected = 0
    var done = 0
    for (day in firstDay..today) {
        if (day == today) {
            if (day in checks) {
                expected++
                done++
            }
            continue
        }
        when (habitDayState(checks, day, interval, today)) {
            HabitDayState.CHECKED -> {
                expected++
                done++
            }

            HabitDayState.OVERDUE -> expected++

            else -> Unit
        }
    }

    val weekdays = IntArray(7)
    var checkCount = 0
    for (day in checks) {
        if (day !in firstDay..today) continue
        checkCount++
        weekdays[LocalDate.ofEpochDay(day).dayOfWeek.value - 1]++
    }

    return HabitStats(
        currentStreak = currentStreak(checks, today, interval),
        longestStreak = longestStreak(checks, interval),
        checkCount = checkCount,
        completionRate = if (expected > 0) done.toFloat() / expected else null,
        weekdayCounts = weekdays.toList(),
    )
}

/** 面板部件参数：`internal.habitHistory` / `internal.habitHeatmap` 指向的记录项。 */
@androidx.annotation.Keep
@kotlinx.serialization.Serializable
data class EntryWidgetParams(val entryId: String)
