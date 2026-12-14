package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.LocalDate

/**
 * 习惯详情页的统计快照（ui-guidelines §4.1.1 / archive §29「记录中心」）。
 *
 * 分两类口径：
 * - 窗口量（完成率）：只看最近 [HabitDetailDays] 天明细，今天未完成不进分母；
 * - 长期量（当前 / 最长连击、累计次数、周内分布）：明细裁剪后由 [HabitHistory]
 *   压缩摘要保真，**没有时间上限**。
 */
@Keep
data class HabitStats(
    val currentStreak: Long = 0L,
    /** 保留窗口内最长的一段连续（与 [currentStreak] 同一套「每 x 日」语义）。 */
    val longestStreak: Long = 0L,
    /** 保留窗口内达标（完成全部目标次数）的天数。 */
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
 * 最长连续：按 [interval] 的「每 x 日」语义，把相邻间隔 ≤ x 的打卡日串成链，
 * 连续天数 = 链尾 − 链首 + 1（与 [currentStreak] 同一口径）。
 */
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

/**
 * 汇总 [checks] 在最近 [windowDays] 天（含今天）内的统计。
 *
 * 完成率只算应打卡日：跳过日、习惯开始前的 INACTIVE 日不计；今天未完成不计入分母，
 * 避免上午打开详情页就被今天拉低。逾期日计入分母（漏打就是没完成）。
 */
fun habitStats(
    checks: Set<Long>,
    today: Long,
    interval: Int,
    windowDays: Int = HabitDetailDays,
): HabitStats {
    val safeWindow = windowDays.coerceAtLeast(1).toLong()
    val firstDay = today - safeWindow + 1
    var expected = 0
    var done = 0
    for (day in firstDay..today) {
        if (day == today) {
            // 今天只看已完成的：未完成不算漏打，不能把当天算进分母。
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

/**
 * 配置口径的统计快照：长期量走压缩摘要，窗口量（完成率）仍只看明细。
 *
 * UI / 部件都应优先用这个重载；纯 [habitStats] 保留给只拿到 checks 的场景与单测。
 */
fun HabitConfig.habitStats(
    habit: Habit,
    today: Long,
    windowDays: Int = HabitDetailDays,
): HabitStats {
    val window = habitStats(checks[habit.id].orEmpty(), today, habit.interval, windowDays)
    val summary = historyOf(habit.id)
    val current = currentStreakOf(habit.id, today)
    val span = chainSpanWithCarry(
        checks = checks[habit.id].orEmpty(),
        carryStartDay = summary.carryStartDay,
        carryEndDay = summary.carryEndDay,
        interval = habit.interval,
    )
    return window.copy(
        currentStreak = current,
        // 三个来源取最大：摘要里的历史峰值、保留明细内的最长（覆盖升级前没有摘要的旧数据）、
        // 当前带 carry 的链跨度（明细窗口内算不全时）。
        longestStreak = maxOf(summary.bestStreak, window.longestStreak, span),
        checkCount = summary.totalChecks,
        weekdayCounts = summary.weekdayChecks,
    )
}
