package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 记录项强度评分（0..1）：Loop Habit Tracker 的指数移动平均 + 滚动窗口口径。
 *
 * 单日「做没做」会大起大落，所以先按窗口算完成比例，再喂给 EMA：
 * - 每日布尔记录项：窗口 1 天，比例 = 今天是否完成；
 * - 每 N 日记录项：窗口 2N 天、需 2 次（Loop 把非每日记录项的分子分母同时翻倍，
 *   抹平「周二周四练」这类不规律排期）；
 * - 次数型记录项：比例 = 窗口内累计次数 / 目标次数，可拿到部分分。
 *
 * EMA 系数 `multiplier = 0.5^(sqrt(frequency)/13)`（frequency = 目标次数 / 间隔天数）。
 *
 * 每天都更新：非每日记录项的休整日里，滚动窗口仍包含上一次打卡，比例维持在 1，
 * 所以「休整日」不会被误扣分——这比按日跳过更平滑（Loop 同口径）。
 *
 * 评分是派生量，不落盘：只依赖打卡集合与部分次数。
 */
fun habitScore(
    checks: Set<Long>,
    counts: Map<Long, Double>,
    target: Double,
    interval: Int,
    today: Long,
    fromDay: Long = today - EntryDetailDays,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): Double {
    val rule = ScoreRule.of(target, interval, frequencyKind, timesPerWeek, weekdays)
    val effectiveSkips = skipDays - checks
    val start = minOf(fromDay, checks.minOrNull() ?: fromDay, counts.keys.minOrNull() ?: fromDay)
    var score = 0.0
    var day = start
    while (day <= today) {
        if (day !in effectiveSkips) {
            score = rule.step(score, day, checks, counts, effectiveSkips)
        }
        day++
    }
    return score.coerceIn(0.0, 1.0)
}

/**
 * 评分曲线：逐日回放，返回 `day to score`（含起点）。
 *
 * 回放从窗口之前开始预热，避免曲线开头从 0 突然爬升。
 */
fun habitScoreHistory(
    checks: Set<Long>,
    counts: Map<Long, Double>,
    target: Double,
    interval: Int,
    today: Long,
    days: Int = HabitScoreHistoryDays,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): List<Pair<Long, Double>> {
    val rule = ScoreRule.of(target, interval, frequencyKind, timesPerWeek, weekdays)
    val effectiveSkips = skipDays - checks
    val window = days.coerceAtLeast(1)
    val fromDay = today - window + 1
    val warmup = fromDay - HabitScoreWarmupDays
    val start = minOf(warmup, checks.minOrNull() ?: warmup, counts.keys.minOrNull() ?: warmup)
    var score = 0.0
    val out = ArrayList<Pair<Long, Double>>(window + 1)
    var day = start
    while (day <= today) {
        if (day !in effectiveSkips) {
            score = rule.step(score, day, checks, counts, effectiveSkips)
        }
        if (day >= fromDay) out += day to score.coerceIn(0.0, 1.0)
        day++
    }
    return out
}

/** 评分分档：给 UI 一句可读的状态（阈值沿用 Loop 的档位语义）。 */
fun habitScoreLevel(score: Double): HabitScoreLevel = when {
    score < 0.2 -> HabitScoreLevel.Starting
    score < 0.4 -> HabitScoreLevel.Building
    score < 0.6 -> HabitScoreLevel.Stable
    score < 0.8 -> HabitScoreLevel.Solid
    else -> HabitScoreLevel.Automatic
}

@Keep
enum class HabitScoreLevel { Starting, Building, Stable, Solid, Automatic }

/** 再漏一天会掉多少分（0..1 的差值）：把评分变成可决策的信息。 */
fun habitScoreDropIfMissed(
    checks: Set<Long>,
    counts: Map<Long, Double>,
    target: Double,
    interval: Int,
    today: Long,
    frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    timesPerWeek: Int = 3,
    weekdays: Set<Int> = emptySet(),
    skipDays: Set<Long> = emptySet(),
): Double {
    val current = habitScore(checks, counts, target, interval, today, frequencyKind = frequencyKind, timesPerWeek = timesPerWeek, weekdays = weekdays, skipDays = skipDays)
    val rule = ScoreRule.of(target, interval, frequencyKind, timesPerWeek, weekdays)
    // 漏一天 = 今天的完成比例为 0；其余项不变，直接套一次 EMA。
    val missed = current * rule.multiplier
    return (current - missed).coerceAtLeast(0.0)
}

/** 评分规则：窗口长度、窗口内目标次数与 EMA 系数。 */
private class ScoreRule(
    private val window: Int,
    private val expected: Double,
    /** 完成一天记多少：布尔 = 1，次数型 = 当日目标。 */
    private val perCheck: Double,
    val multiplier: Double,
    /** 每天只按「完成 1 次」计（每周 / 指定星期模式），不与目标次数 / 数量混量纲。 */
    private val unitDay: Boolean = false,
) {
    fun step(
        previous: Double,
        day: Long,
        checks: Set<Long>,
        counts: Map<Long, Double>,
        skipDays: Set<Long> = emptySet(),
    ): Double {
        if (day in skipDays && day !in checks) return previous
        var sum = 0.0
        var active = 0
        var d = day - window + 1
        while (d <= day) {
            if (d !in skipDays || d in checks) {
                active++
                sum += dayCount(d, checks, counts)
            }
            d++
        }
        if (active == 0) return previous
        val scaledExpected = expected * active / window
        val ratio = min(1.0, sum / scaledExpected.coerceAtLeast(1e-9))
        return previous * multiplier + ratio * (1 - multiplier)
    }

    private fun dayCount(day: Long, checks: Set<Long>, counts: Map<Long, Double>): Double = when {
        unitDay -> if (day in checks) 1.0 else 0.0
        day in checks -> perCheck
        else -> counts[day] ?: 0.0
    }

    companion object {
        fun of(
            target: Double,
            interval: Int,
            frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
            timesPerWeek: Int = 3,
            weekdays: Set<Int> = emptySet(),
        ): ScoreRule {
            if (frequencyKind != EntryFrequencyKind.INTERVAL) {
                val occurrencesPerWeek = when (frequencyKind) {
                    EntryFrequencyKind.WEEKLY -> timesPerWeek.coerceIn(1, 7)
                    EntryFrequencyKind.WEEKDAYS -> weekdays.count { it in 1..7 }.coerceAtLeast(1)
                    EntryFrequencyKind.INTERVAL -> 7
                }
                val frequency = occurrencesPerWeek / 7.0
                val daily = occurrencesPerWeek >= 7
                val window = if (daily) 7 else 14
                val expected = if (daily) 7.0 else 2.0 * occurrencesPerWeek
                return ScoreRule(
                    window = window,
                    expected = expected,
                    perCheck = 1.0,
                    multiplier = 0.5.pow(sqrt(frequency) / 13.0),
                    unitDay = true,
                )
            }
            val safeTarget = target.coerceAtLeast(1e-9)
            val safeInterval = interval.coerceAtLeast(1)
            var numerator = safeTarget
            var denominator = safeInterval
            val frequency = safeTarget / safeInterval
            // 非每日记录项：分子分母同时翻倍，抹平不规律排期（Loop 同口径）。
            if (frequency < 1.0) {
                numerator *= 2
                denominator *= 2
            }
            return ScoreRule(
                window = denominator.toInt(),
                expected = numerator,
                perCheck = safeTarget,
                multiplier = 0.5.pow(sqrt(frequency) / 13.0),
            )
        }
    }
}

/** 评分曲线默认窗口：三个月，和记录项详情的「近 90 天」一致。 */
const val HabitScoreHistoryDays = 90

/** 曲线预热天数：让第一天的分数已经带有历史，不从 0 起步。 */
const val HabitScoreWarmupDays = 120
