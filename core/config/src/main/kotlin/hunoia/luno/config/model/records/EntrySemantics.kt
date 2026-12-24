package hunoia.luno.config.model.records

/**
 * 记录项的**录入方式**：计数项怎么记。
 *
 * 步进不是独立的一类，只是计数的一种记法：
 * - [EntryInputMode.Direct]：直接录入（数字键盘），事件值 = 一次测量值，当天值取当天最后一条。
 * - [EntryInputMode.Step]：步进（`+N` 胶囊，可负向修正），事件值 = **本次增量**，当天值 = 当天增量求和。
 *
 * 录入方式由 [Entry.steps] 档位表派生（档位表非空 = 步进），不额外存字段。
 */
enum class EntryInputMode {
    /** 直接录入：数字键盘 / 步进以外的方式写一个数值。 */
    Direct,

    /** 步进：按档位累加或修正。 */
    Step,
}

/** 记录项的录入方式（派生属性，不落盘）：只有计数项才分录入方式。 */
val Entry.inputMode: EntryInputMode
    get() = if (form == EntryForm.COUNT && steps.isNotEmpty()) EntryInputMode.Step else EntryInputMode.Direct

/**
 * 记录中心的**每日次数**：这条记录项每天要做几次才算做到。
 *
 * - 打卡：1（完成即止）或 N（每日 N 次，`EntryTarget.TARGET`）；
 * - 计数 / 随记：1（口径由各自的目标判定，不走次数）。
 *
 * UI 与文案统一从这里取「每日 N 次」，不再各处自己判断 `form` / `target`。
 */
val Entry.countTimes: Int
    get() = when {
        form == EntryForm.CHECK && target == EntryTarget.TARGET ->
            safeDailyTarget.toInt().coerceIn(1, EntryMaxDailyTarget)

        else -> 1
    }

/**
 * 记录中心（一级「记录」页）的可见性策略：**只有打卡是完成即隐藏，其余常显**。
 *
 * - 打卡：今天完成了就没有动作要做，从中心页收起（完整列表里仍可见，可撤销 / 补卡）。
 *   「每日 N 次」的打卡以**达标**（做满 N 次）为准，没做满仍显示。
 * - 计数 / 随记：随时还能继续记，恒显示（带今日进度）。
 */
fun EntryForm.centerVisible(settledToday: Boolean): Boolean = when (this) {
    EntryForm.CHECK -> !settledToday
    EntryForm.COUNT, EntryForm.NOTE -> true
}

/**
 * 计数的**日聚合口径**：一天记了多条时，这一天算一个什么值。
 *
 * 只对直接录入的测量值有意义；步进录入恒为「当天增量求和」（那是步进本身的定义）。
 */
enum class EntryDailyAggregate {
    /** 当天最后一次记录的值（默认，保持既有行为）。 */
    Last,

    /** 当天所有记录的平均值（早晚各测一次的场景）。 */
    Mean,

    /** 当天所有记录求和（当天分多次累计的场景）。 */
    Sum,
}

/**
 * 「记一笔」的动作：一条记录项能被自动写成什么。
 *
 * - [EntryRecordAction.Check]：打卡 / 多次型 —— 写一个 1。
 * - [EntryRecordAction.Step]：步进 —— 写当前步长（负数即负向修正）。
 * - [EntryRecordAction.OpenRecord]：不能自动写 —— 直接录入的计数项写进去是假测量值，
 *   只能由调用方打开录入弹层（随记同理）。
 */
enum class EntryRecordAction {
    Check,
    Step,
    OpenRecord,
}

/** 这条记录项「记一笔」的动作（判据单源：列表 / 中心页 / 详情页 / 通知 / 部件共用）。 */
val Entry.recordAction: EntryRecordAction
    get() = when {
        inputMode == EntryInputMode.Step -> EntryRecordAction.Step
        form == EntryForm.CHECK -> EntryRecordAction.Check
        else -> EntryRecordAction.OpenRecord
    }

/**
 * 一行记录项的状态：只留判定，不含文案（文案随语言与语义变，留在 UI 层映射）。
 *
 * 取代「按记录方式分叉的 if 树」——列表行、中心卡、详情页摘要共用同一套状态口径。
 */
sealed interface EntryRowStatus {
    /** 今天还没记（待完成 / 待记录）。 */
    data object NotRecorded : EntryRowStatus

    /** 进行中：已累计 [current] / [target]（计数项直接录入时是测量值，其余是次数）。 */
    data class Progress(val current: Double, val target: Double) : EntryRowStatus

    /** 超出上限（越低越好目标）：已记录但超过目标上限，不算完成。 */
    data class OverLimit(val current: Double, val target: Double) : EntryRowStatus

    /** 今天已达标。 */
    data object Done : EntryRowStatus

    /** 今天无需记（跳过日 / 不在计划内）。 */
    data object Skipped : EntryRowStatus

    /** 已断签（逾期未完成）。 */
    data object Overdue : EntryRowStatus

    /** 今天已记录 [count] 条（随记 / 只记录型）。 */
    data class Recorded(val count: Int) : EntryRowStatus
}

/** 事件在这个记录项上的标量值（多字段取主测量字段）。 */
private fun EntryEvent.scalarOf(entry: Entry): Double? = values["f1"] ?: value

/**
 * 某一天的值（按 [Entry.dailyAggregate] 口径）：日账本、曲线、范围条、今日值共用这一份投影。
 *
 * - 步进：当天**增量求和**（`+10` 与 `-10` 相抵），即当天进度。
 * - 打卡：当天事件值求和（每次 +1，即当日次数；日聚合只对直接录入的测量值有意义）。
 * - 直接录入：末值 / 均值 / 合计（见 [EntryDailyAggregate]）。
 */
fun Entry.dayValueOf(events: List<EntryEvent>, day: Long): Double? = dayValueOf(events.filter { it.day == day })

/** 同上，但入参已经是「某一天的事件」（调用方自己筛过，避免重复扫全量）。 */
fun Entry.dayValueOf(dayEvents: List<EntryEvent>): Double? {
    val numeric = dayEvents.filter { it.text == null && it.value != null && !it.skip }
    if (numeric.isEmpty()) return null
    if (inputMode == EntryInputMode.Step || form == EntryForm.CHECK) {
        return numeric.sumOf { it.value ?: 0.0 }
    }
    val values = numeric.mapNotNull { it.scalarOf(this) }
    if (values.isEmpty()) return null
    return when (dailyAggregate) {
        EntryDailyAggregate.Last ->
            numeric
                .sortedWith(compareBy<EntryEvent> { it.ts }.thenBy { it.recordedAt })
                .lastOrNull()
                ?.scalarOf(this)

        EntryDailyAggregate.Mean -> values.average()

        EntryDailyAggregate.Sum -> values.sum()
    }
}

/**
 * 每天的累计值（按天升序）：数量型详情页的曲线与范围条消费这个投影。
 *
 * 纯函数：事件是唯一事实源，这里只投影（按天分组一次，不逐天重扫全量）。
 */
fun Entry.dailyTotalsOf(events: List<EntryEvent>): List<Pair<Long, Double>> {
    val numeric = events.filter { it.text == null && it.value != null && !it.skip }
    if (numeric.isEmpty()) return emptyList()
    val byDay = numeric.groupBy { it.day }
    return byDay.keys.sorted().mapNotNull { day ->
        dayValueOf(byDay[day].orEmpty())?.let { day to it }
    }
}
