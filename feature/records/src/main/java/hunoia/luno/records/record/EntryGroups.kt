package hunoia.luno.records.record

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.currentStreak
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.habitDayState
import hunoia.luno.config.model.records.lastNDaysDots
import hunoia.luno.config.model.records.progressOf
import hunoia.luno.config.model.records.todayValueOf

/** 点阵至少保留的格数（含今天，旧 → 新）；窄屏保底。 */
internal const val EntryTodayDotCount = 7

/** 点阵最多算多少天：UI 按行宽取最近 N 个，上限这么多。 */
internal const val EntryTodayDotMaxCount = 30

/**
 * 统一记录项一行的派生状态（纯数据，不含文案）。
 *
 * 文案依赖 `stringResource`，留在 UI 层取；这里只留判定，分组与打卡口径可单测
 * （[groupEntriesToday] 的门禁见 `EntryGroupsTest`）。
 */
internal data class EntryToday(
    val entry: Entry,
    val dayLedgerChecks: Set<Long>,
    val dayLedgerCounts: Map<Long, Int>,
    val state: HabitDayState,
    val checkedToday: Boolean,
    val count: Int,
    val target: Int,
    val streak: Long,
    val dots: List<hunoia.luno.config.model.records.HabitDot>,
    /** 记数 / 随记的「今天已记过」：不参与完成态，只影响列表分组。 */
    val recordedToday: Boolean,
    /** 今天已记录的数值（记数 / 步进修正用）。 */
    val todayValue: Double,
    /** 步进档位下标（STEP 用；默认 0 = 主步长，随卡片点按循环切换）。 */
    val stepIndex: Int = 0,
) {
    val entryId: String get() = entry.id

    val name: String get() = entry.name

    val form: EntryForm get() = entry.form

    val isCalendar: Boolean get() = entry.form != EntryForm.NOTE && entry.target != EntryTarget.LOG_ONLY

    /** 是否属于「今天已完成 / 已记过」。 */
    val settledToday: Boolean get() = if (isCalendar) checkedToday else recordedToday

    /** 部分完成（未达标但已至少一次）：进度弧只在这时画。 */
    val isPartial: Boolean get() = target > 1 && count in 1 until target

    /** 完成进度 0..1（与 [HabitDot.progress] 同一口径）。 */
    val progress: Float get() = entry.progressOf(count, checkedToday && isCalendar)

    /** 本次（打卡 / 步进）后要达到的次数。 */
    val nextCount: Int get() = if (checkedToday) count else (count + 1).coerceAtMost(target)
}

/** 一次打卡 / 撤销的确认上下文：弹层文案从这里派生。 */
internal data class PendingEntryCheck(
    val entryId: String,
    val name: String,
    /** true = 打卡（加进度）；false = 撤销今天。 */
    val checked: Boolean,
    /** 打卡后要达到的次数（展示用）；撤销时不使用。 */
    val nextCount: Int,
    val target: Int,
)

internal fun EntryToday.toPendingCheck(): PendingEntryCheck = PendingEntryCheck(
    entryId = entryId,
    name = name,
    // 步进 / 多次型即使今天已达标（checkedToday）仍可继续 +1；已完成日才会走撤销。
    checked = !(checkedToday && entry.target == EntryTarget.DONE),
    nextCount = nextCount,
    target = target,
)

/** 今日分组：待打卡 / 今日已完成 / 今日无需打卡（跳过 / 只记录型兜底）。 */
internal data class EntryTodayGroups(
    val due: List<EntryToday>,
    val done: List<EntryToday>,
    val skipped: List<EntryToday>,
)

/** 统一今日分组：按 [EntryConfig] 派生 [EntryToday] 行。 */
internal fun groupEntriesToday(config: EntryConfig, today: Long): EntryTodayGroups {
    val due = mutableListOf<EntryToday>()
    val done = mutableListOf<EntryToday>()
    val skipped = mutableListOf<EntryToday>()
    config.entries.forEach { entry ->
        val row = entryTodayRow(config, entry, today)
        when {
            row.settledToday -> done += row
            row.state == HabitDayState.SKIPPED -> skipped += row
            else -> due += row
        }
    }
    return EntryTodayGroups(due = due, done = done, skipped = skipped)
}

private fun entryTodayRow(config: EntryConfig, entry: Entry, today: Long): EntryToday {
    // dayLedger 只算一次：连击 / 点阵直接复用同一份 checks / counts，避免每个记录项重复扫事件。
    val ledger = config.dayLedger(entry)
    val isCalendar = entry.form != EntryForm.NOTE && entry.target != EntryTarget.LOG_ONLY
    val target = if (entry.target == EntryTarget.DONE) 1 else entry.safeDailyTarget.toInt().coerceAtLeast(1)
    val count = if (isCalendar) ledger.countOf(today, target) else 0
    val recorded = config.hasEventOn(entry.id, today)
    return EntryToday(
        entry = entry,
        dayLedgerChecks = ledger.checks,
        dayLedgerCounts = ledger.counts,
        state = if (isCalendar) habitDayState(ledger.checks, today, entry.interval, today) else HabitDayState.INACTIVE,
        checkedToday = isCalendar && today in ledger.checks,
        count = count,
        target = target,
        streak = if (isCalendar) currentStreak(ledger.checks, today, entry.interval) else 0L,
        dots = if (isCalendar) {
            lastNDaysDots(ledger.checks, today, entry.interval, EntryTodayDotMaxCount, ledger.counts, target)
        } else {
            emptyList()
        },
        recordedToday = recorded,
        todayValue = config.todayValueOf(entry, today),
        stepIndex = entry.safeStepIndex,
    )
}
