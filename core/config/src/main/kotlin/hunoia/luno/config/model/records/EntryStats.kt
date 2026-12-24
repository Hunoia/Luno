package hunoia.luno.config.model.records

import androidx.annotation.Keep
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 记录项统计：全部从 [EntryEvent] 派生，口径与旧习惯（Loop Habit Tracker EMA）逐项一致。
 *
 * 旧模型的 `checks` / `counts` 是按天聚合；这里把某天事件折算成该天计数后，
 * 直接调用同一套 [habitDayState] / [habitScore] / [habitStats] 纯函数：
 * - `DONE`：当天有任意事件 → 达标（计数 = 1）；
 * - `TARGET`：当天计数值累计 ≥ 目标 → 达标（`checks`），否则是部分进度（`counts`）；
 * - `LOG_ONLY`：不参与完成 / 连击 / 强度分，只进时间轴与图表。
 */

/** 某天的事件折算成的「日计数」：target 达标日放进 checks 集合，部分进度放 counts。 */
@Keep
data class EntryDayLedger(
    val checks: Set<Long>,
    val counts: Map<Long, Double>,
    /** 显式跳过日（已排除当天已完成的；跳过日不参与完成 / 逾期 / 连击断裂）。 */
    val skips: Set<Long> = emptySet(),
) {
    fun countOf(day: Long, target: Double): Double {
        val safeTarget = target.coerceAtLeast(0.0)
        if (day in checks) return safeTarget
        return (counts[day] ?: 0.0).coerceIn(0.0, safeTarget)
    }
}

/** 打卡事件是否算「完成」：随记事件不参与完成态。 */
private fun EntryEvent.isTaskEvent(): Boolean = !skip && (text == null || value != null)

/**
 * 把某记录项的事件折算成逐日账本（checks / counts）。
 *
 * 计数型（TARGET / DONE）按天累计：`DONE` 有任意任务事件即达标；
 * `TARGET` 当日值（[dayValueOf]：直接录入按 [EntryDailyAggregate]，步进恒为增量求和）≥ 目标计入 checks，
 * 否则作为部分进度放进 counts；步进负向修正从当天累计里扣（至少 0，不写 checks）。
 */
fun EntryConfig.dayLedger(entry: Entry): EntryDayLedger = ledgerFor(entry)

/** 同上，但直接消费给定的事件集合（如按天查询的当天事件），不要求全量 [EntryConfig]。 */
fun Entry.dayLedgerOf(events: List<EntryEvent>): EntryDayLedger {
    if (target == EntryTarget.LOG_ONLY || form == EntryForm.NOTE) {
        return EntryDayLedger(checks = emptySet(), counts = emptyMap())
    }
    val rawSkips = events.filter { it.skip }.mapTo(HashSet()) { it.day }
    val byDay = events.filter { it.isTaskEvent() && it.value != null }
        .groupBy { it.day }
    val checks = mutableSetOf<Long>()
    val counts = mutableMapOf<Long, Double>()
    byDay.forEach { (day, list) ->
        when (target) {
            EntryTarget.DONE -> if (list.isNotEmpty()) checks += day

            EntryTarget.TARGET -> {
                // 当日值 = 与曲线 / 今日值同一份投影（直接录入按 dailyAggregate，步进恒为增量求和）。
                val value = dayValueOf(list) ?: return@forEach
                if (value <= 0.0) return@forEach
                if (goalDirection == EntryGoalDirection.LOWER_IS_BETTER) {
                    // 越低越好：没超上限就是达标（超了就是没做到，不进部分进度）。
                    if (value <= safeDailyTarget + 1e-9) checks += day
                } else if (value >= safeDailyTarget - 1e-9) {
                    checks += day
                } else {
                    // 未达标：保留当天累计数量（Double，保留小数），用于部分进度展示。
                    counts[day] = value
                }
            }
        }
    }
    return EntryDayLedger(
        checks = checks,
        counts = counts,
        skips = rawSkips.filterNot { it in checks }.toSet(),
    )
}

/** 记录项在 [day] 的当日进度（未完成时的次数 / 已完成取目标）。 */
fun EntryConfig.dayCountOf(entry: Entry, day: Long): Double {
    val ledger = dayLedger(entry)
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget
    return ledger.countOf(day, target)
}

/** 记录项在 [day] 是否完成。 */
fun EntryConfig.isDoneOn(entry: Entry, day: Long): Boolean {
    if (entry.target == EntryTarget.LOG_ONLY || entry.form == EntryForm.NOTE) return false
    return day in dayLedger(entry).checks
}

/** 记录项是否属于「需要打卡 / 目标」的日历语义（`LOG_ONLY` 与随记不是）。 */
val Entry.hasCalendarSemantics: Boolean
    get() = form != EntryForm.NOTE && target != EntryTarget.LOG_ONLY

/** 某天的状态（沿用 [HabitDayState] 五态语义）；`LOG_ONLY` 恒为 [HabitDayState.INACTIVE]。 */
fun EntryConfig.dayState(entry: Entry, day: Long, today: Long): HabitDayState {
    if (!entry.hasCalendarSemantics) return HabitDayState.INACTIVE
    val ledger = dayLedger(entry)
    return habitDayState(
        ledger.checks,
        day,
        entry.interval,
        today,
        entry.frequencyKind,
        entry.timesPerWeek,
        entry.weekdays,
        ledger.skips,
    )
}

/** 当前连击（沿用 [currentStreak] 口径）。 */
fun EntryConfig.currentStreakOf(entry: Entry, today: Long): Long {
    if (!entry.hasCalendarSemantics) return 0L
    val ledger = dayLedger(entry)
    return currentStreak(
        ledger.checks,
        today,
        entry.interval,
        entry.frequencyKind,
        entry.timesPerWeek,
        entry.weekdays,
        ledger.skips,
    )
}

/** 最长连击（按全量事件重算；第一版不裁剪）。 */
fun EntryConfig.longestStreakOf(entry: Entry): Long {
    if (!entry.hasCalendarSemantics) return 0L
    val ledger = dayLedger(entry)
    return longestStreak(
        ledger.checks,
        entry.interval,
        entry.frequencyKind,
        entry.timesPerWeek,
        entry.weekdays,
        ledger.skips,
    )
}

/** 清除某天的全部事件（改历史 / 取消打卡）。 */
fun EntryConfig.clearDay(entryId: String, day: Long): EntryConfig = copy(
    events = events.filterNot { it.entryId == entryId && it.day == day },
)

/**
 * 当日「还差多少达标」型进度：0..1，未达标返回已累计 / 目标。
 * 用于卡片进度弧与点阵颜色；`LOG_ONLY` 恒 0。
 */
fun Entry.progressOf(value: Double, done: Boolean): Float = when {
    target == EntryTarget.LOG_ONLY || form == EntryForm.NOTE -> 0f
    target == EntryTarget.DONE -> if (done) 1f else 0f
    done -> 1f
    else -> (value / safeDailyTarget.coerceAtLeast(1e-9)).toFloat().coerceIn(0f, 1f)
}

/** 某天某记录项的事件（时间轴 / 详情用）。 */
fun EntryConfig.dayEvents(entryId: String, day: Long): List<EntryEvent> = eventsOfDay(entryId, day)

/** 时间轴分组：一天一组，天内按时刻倒序（新的在前）。 */
@Keep
data class EntryDayGroup(
    val day: Long,
    val events: List<EntryEvent>,
)

/** 随记时间轴：按天分组（最近的在前），组内时刻倒序；可按标签过滤。 */
fun EntryConfig.timelineOf(entryId: String, tag: String? = null): List<EntryDayGroup> {
    val list = eventsOf(entryId).filter { ev ->
        ev.text != null && (tag == null || tag in ev.tags)
    }
    return list.groupBy { it.day }
        .map { (day, evs) -> EntryDayGroup(day, evs.sortedWith(compareByDescending<EntryEvent> { it.ts }.thenByDescending { it.recordedAt })) }
        .sortedByDescending { it.day }
}

/** 数值序列：按事件时刻升序的 (ts, 值)，用于近 30 天 / 趋势线。 */
fun EntryConfig.seriesOf(entryId: String, field: String? = null): List<Pair<Long, Double>> = eventsOf(entryId)
    .mapNotNull { ev ->
        val v = if (field == null) ev.primaryValue() else ev.fieldValue(field)
        if (v == null) null else ev.ts to v
    }

/**
 * 记数曲线（趋势日聚合）：同一指标按天取最后一个值作为当天点位。
 */
fun EntryConfig.dailySeriesOf(entry: Entry, field: String = "f1"): List<Pair<Long, Double>> {
    val byDay = eventsOf(entry.id).filter { it.values.isNotEmpty() || it.value != null }
        .groupBy { it.day }
    return byDay.mapNotNull { (day, evs) ->
        val last = evs.sortedWith(compareBy<EntryEvent> { it.ts }.thenBy { it.recordedAt }).lastOrNull()
        val v = last?.fieldValue(field)
        if (v == null) null else day to v
    }.sortedBy { it.first }
}

/** 多字段事件的字段值（含单值 `value` 视作 `f1` 的兼容读法，只在读侧本地折算）。 */
fun EntryEvent.fieldValue(fieldId: String): Double? = values[fieldId] ?: if (fieldId == "f1") value else null

/**
 * 记录项某天的值（今日进度 / 卡片主值共用）。
 *
 * 口径按**录入方式**分：直接录入按 [Entry.dailyAggregate]（末值 / 均值 / 合计）；
 * 步进取当天增量之和。
 */
fun EntryConfig.todayValueOf(entry: Entry, today: Long): Double = entry.dayValueOf(eventsOf(entry.id), today) ?: 0.0

/** 某天的正午毫秒：补卡事件不带具体时刻时落在当天中间，避免与真实时刻混淆。 */
fun noonMillis(day: Long): Long {
    val date = LocalDate.ofEpochDay(day)
    return date.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
}

/** 记录项的强度评分（0..1）：沿用 [habitScore]，输入为事件折算后的逐日账本。 */
fun EntryConfig.scoreOf(entry: Entry, today: Long): Double {
    if (entry.target == EntryTarget.LOG_ONLY || entry.form == EntryForm.NOTE) return 0.0
    val ledger = dayLedger(entry)
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget
    return habitScore(
        ledger.checks,
        ledger.counts,
        target,
        entry.interval,
        today,
        frequencyKind = entry.frequencyKind,
        timesPerWeek = entry.timesPerWeek,
        weekdays = entry.weekdays,
        skipDays = ledger.skips,
    )
}

/** 评分曲线（近 90 天，含预热）。 */
fun EntryConfig.scoreHistoryOf(
    entry: Entry,
    today: Long,
    days: Int = HabitScoreHistoryDays,
): List<Pair<Long, Double>> {
    if (!entry.hasCalendarSemantics) return emptyList()
    val ledger = dayLedger(entry)
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget
    return habitScoreHistory(
        ledger.checks,
        ledger.counts,
        target,
        entry.interval,
        today,
        days,
        frequencyKind = entry.frequencyKind,
        timesPerWeek = entry.timesPerWeek,
        weekdays = entry.weekdays,
        skipDays = ledger.skips,
    )
}

/** 再漏一天会掉多少分。 */
fun EntryConfig.scoreDropIfMissed(entry: Entry, today: Long): Double {
    if (!entry.hasCalendarSemantics) return 0.0
    val ledger = dayLedger(entry)
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget
    return habitScoreDropIfMissed(
        ledger.checks,
        ledger.counts,
        target,
        entry.interval,
        today,
        frequencyKind = entry.frequencyKind,
        timesPerWeek = entry.timesPerWeek,
        weekdays = entry.weekdays,
        skipDays = ledger.skips,
    )
}

/** 记录项的统计快照（详情页 / 卡片）：窗口量与长期量都从事件重算，第一版不裁剪。 */
fun EntryConfig.statsOf(
    entry: Entry,
    today: Long,
    windowDays: Int = EntryDetailDays,
): HabitStats {
    if (!entry.hasCalendarSemantics) return HabitStats()
    val ledger = dayLedger(entry)
    val window = habitStats(
        ledger.checks,
        today,
        entry.interval,
        windowDays,
        entry.frequencyKind,
        entry.timesPerWeek,
        entry.weekdays,
        ledger.skips,
    )
    return window.copy(
        currentStreak = currentStreak(
            ledger.checks,
            today,
            entry.interval,
            entry.frequencyKind,
            entry.timesPerWeek,
            entry.weekdays,
            ledger.skips,
        ),
        longestStreak = longestStreak(
            ledger.checks,
            entry.interval,
            entry.frequencyKind,
            entry.timesPerWeek,
            entry.weekdays,
            ledger.skips,
        ),
        checkCount = ledger.checks.size,
        // 周内分布按全量事件重算（旧 HabitHistory 无时间上限；新模型第一版不裁剪）。
        weekdayCounts = ledger.checks
            .groupingBy { LocalDate.ofEpochDay(it).dayOfWeek.value - 1 }
            .eachCount()
            .let { m -> List(7) { i -> m[i] ?: 0 } },
    )
}

/** 近 N 天点阵（旧 → 新；含今天）。 */
fun EntryConfig.lastNDaysDotsOf(
    entry: Entry,
    today: Long,
    n: Int,
): List<HabitDot> {
    if (!entry.hasCalendarSemantics) return emptyList()
    val ledger = dayLedger(entry)
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget
    return lastNDaysDots(
        checks = ledger.checks,
        today = today,
        interval = entry.interval,
        n = n,
        counts = ledger.counts,
        target = target,
        frequencyKind = entry.frequencyKind,
        timesPerWeek = entry.timesPerWeek,
        weekdays = entry.weekdays,
        skipDays = ledger.skips,
    )
}

/** 数值显示：按小数位 / 单位格式化；[integerOnly] 为 true（计数型）不显示小数。 */
fun formatEntryValue(value: Double, decimals: Int, unit: String, integerOnly: Boolean): String {
    val safeDecimals = if (integerOnly) 0 else decimals.coerceIn(0, EntryMaxDecimals)
    val base = if (safeDecimals == 0) value.roundToLong().toString() else "%.${safeDecimals}f".format(value)
    return if (unit.isBlank()) base else "$base$unit"
}

/** 数值显示：按小数位 / 单位格式化（计数型不显示小数）。 */
fun Entry.formatValue(value: Double): String = formatEntryValue(value, decimals, unit, isCountTarget)

/** 步进值格式化（步长可能是小数）。 */
fun Entry.formatStep(step: Double): String {
    val decimals = when {
        abs(step - step.roundToLong()) < 1e-9 -> 0
        else -> decimals.coerceAtLeast(1)
    }
    val base = if (decimals == 0) step.roundToLong().toString() else "%.${decimals}f".format(step).trimEnd('0').trimEnd('.')
    return if (unit.isBlank()) base else "$base$unit"
}

/** 目标进度摘要：`3/8` 或 `—`（只记录型）。 */
fun Entry.progressText(value: Double, done: Boolean): String? = when {
    target == EntryTarget.LOG_ONLY || form == EntryForm.NOTE -> null
    target == EntryTarget.DONE -> null
    done -> "${formatValue(safeDailyTarget)}/${formatValue(safeDailyTarget)}"
    else -> "${formatValue(value)}/${formatValue(safeDailyTarget)}"
}
