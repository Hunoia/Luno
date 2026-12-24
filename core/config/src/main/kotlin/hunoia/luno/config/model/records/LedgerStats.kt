package hunoia.luno.config.model.records

import java.time.YearMonth

/** 一个月的汇总：总支出 / 总收入 / 结余（收入 − 支出）。金额单位「分」。 */
data class LedgerMonthSummary(
    val yearMonth: YearMonth,
    val totalExpenseMinor: Long,
    val totalIncomeMinor: Long,
) {
    val balanceMinor: Long get() = totalIncomeMinor - totalExpenseMinor
}

/** 分类占比的一格：分类定义 + 该月金额 + 占当月同方向总额的比例（0..1）。 */
data class LedgerCategoryShare(
    val definition: LedgerDefinition,
    val amountMinor: Long,
    /** 占当月同方向总额比例；总额为 0 时为 0。 */
    val fraction: Float,
)

/** 月区间（含首尾）。 */
data class LedgerMonthRange(
    val startEpochDay: Long,
    val endEpochDay: Long,
) {
    fun contains(epochDay: Long): Boolean = epochDay in startEpochDay..endEpochDay
}

/** 自然月 → 区间（口径唯一入口：汇总、流水查询都用它）。 */
fun ledgerMonthRange(yearMonth: YearMonth): LedgerMonthRange = LedgerMonthRange(
    startEpochDay = yearMonth.atDay(1).toEpochDay(),
    endEpochDay = yearMonth.atEndOfMonth().toEpochDay(),
)

/**
 * 月汇总：只统计区间内条目，支出 / 收入分列。纯函数，量级 ≤1 万条直接线性扫。
 */
fun LedgerConfig.monthSummary(yearMonth: YearMonth): LedgerMonthSummary {
    val range = ledgerMonthRange(yearMonth)
    var expense = 0L
    var income = 0L
    for (entry in entries) {
        if (!range.contains(entry.occurredEpochDay)) continue
        if (entry.kind == LedgerEntryKind.TRANSFER) continue
        when (entry.direction) {
            LedgerDirection.EXPENSE -> expense += entry.amountMinor
            LedgerDirection.INCOME -> income += entry.amountMinor
        }
    }
    return LedgerMonthSummary(yearMonth, expense, income)
}

/**
 * 分类占比：区间内按 [direction] 方向的条目按 categoryId 聚合，降序返回。
 *
 * 归档分类照常出现（旧记录保留引用是归档制的语义）；已物理丢失的定义
 * （备份跨版本等）跳过，不虚构条目。
 */
fun LedgerConfig.categoryShares(
    yearMonth: YearMonth,
    direction: LedgerDirection,
): List<LedgerCategoryShare> {
    val range = ledgerMonthRange(yearMonth)
    val byCategory = LinkedHashMap<String, Long>()
    var total = 0L
    for (entry in entries) {
        if (entry.kind == LedgerEntryKind.TRANSFER) continue
        if (entry.direction != direction) continue
        if (!range.contains(entry.occurredEpochDay)) continue
        byCategory[entry.categoryId] = (byCategory[entry.categoryId] ?: 0L) + entry.amountMinor
        total += entry.amountMinor
    }
    if (total == 0L) return emptyList()
    return byCategory
        .mapNotNull { (id, amount) ->
            val def = definitions.firstOrNull { it.id == id && it.isCategory } ?: return@mapNotNull null
            LedgerCategoryShare(def, amount, amount.toFloat() / total.toFloat())
        }
        .sortedByDescending { it.amountMinor }
}

/** 连续月份序列（含 [end]），按时间正序；[count] <= 0 时为空。 */
fun ledgerMonthSequence(end: YearMonth, count: Int): List<YearMonth> = if (count <= 0) emptyList() else (count - 1 downTo 0).map { end.minusMonths(it.toLong()) }

/** 多个自然月的汇总（趋势图用）：按传入顺序逐个走 [monthSummary] 同一口径。 */
fun LedgerConfig.monthlySummaries(months: List<YearMonth>): List<LedgerMonthSummary> = months.map { monthSummary(it) }

/**
 * 某账户相关的全部条目：作为普通条目账户、转账转出账户或转入账户。
 *
 * 按发生日倒序、同日按录入时刻倒序（与主页列表同一排序口径）。
 */
fun LedgerConfig.entriesOfAccount(accountId: String): List<LedgerEntry> = entries
    .filter { entry ->
        entry.accountId == accountId ||
            (entry.kind == LedgerEntryKind.TRANSFER && entry.transferAccountId == accountId)
    }
    .sortedWith(
        compareByDescending<LedgerEntry> { it.occurredEpochDay }
            .thenByDescending { it.createdAtMillis },
    )

/** 某账户某月的收支与转账净额（账户详情头卡）。 */
data class LedgerAccountMonthTotals(
    val yearMonth: YearMonth,
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0,
    val transferInMinor: Long = 0,
    val transferOutMinor: Long = 0,
) {
    /** 当月该账户余额净变化（收入 + 转入 − 支出 − 转出）。 */
    val netMinor: Long get() = incomeMinor + transferInMinor - expenseMinor - transferOutMinor
}

/** 某账户在某月的收入 / 支出 / 转入 / 转出；转账两头都按账户视角计入。 */
fun LedgerConfig.accountMonthTotals(yearMonth: YearMonth, accountId: String): LedgerAccountMonthTotals {
    val range = ledgerMonthRange(yearMonth)
    var income = 0L
    var expense = 0L
    var transferIn = 0L
    var transferOut = 0L
    for (entry in entries) {
        if (!range.contains(entry.occurredEpochDay)) continue
        when (entry.kind) {
            LedgerEntryKind.NORMAL -> {
                if (entry.accountId != accountId) continue
                when (entry.direction) {
                    LedgerDirection.EXPENSE -> expense += entry.amountMinor
                    LedgerDirection.INCOME -> income += entry.amountMinor
                }
            }

            LedgerEntryKind.TRANSFER -> {
                if (entry.accountId == accountId) transferOut += entry.amountMinor
                if (entry.transferAccountId == accountId) transferIn += entry.amountMinor
            }
        }
    }
    return LedgerAccountMonthTotals(yearMonth, income, expense, transferIn, transferOut)
}

/**
 * 该方向下的分类，按「最近记账」倒序（快记选择器前置常用分类）。
 *
 * 「最近」用条目发生日 [LedgerEntry.occurredEpochDay]；同一天多次记账取较晚的按原序。
 * 从没用过的分类退回 [LedgerDefinition.sortOrder] 排在后面。纯函数，便于单测。
 */
fun LedgerConfig.categoriesByRecency(direction: LedgerDirection): List<LedgerDefinition> {
    val lastUsed = HashMap<String, Long>()
    for (entry in entries) {
        if (entry.kind == LedgerEntryKind.TRANSFER) continue
        if (entry.direction != direction) continue
        val id = entry.categoryId
        if (id.isBlank()) continue
        val prev = lastUsed[id]
        if (prev == null || entry.occurredEpochDay > prev) lastUsed[id] = entry.occurredEpochDay
    }
    return activeCategories(direction).sortedWith(
        compareByDescending<LedgerDefinition> { lastUsed[it.id] ?: Long.MIN_VALUE }
            .thenBy { it.sortOrder }
            .thenBy { it.name },
    )
}

/** 一个分类的当月预算进度（支出；转账不计）。 */
data class LedgerCategoryBudgetProgress(
    val category: LedgerDefinition,
    val spentMinor: Long,
    val limitMinor: Long,
) {
    val remainingMinor: Long get() = limitMinor - spentMinor
    val overLimit: Boolean get() = spentMinor > limitMinor

    /** 0..1 进度（超支钳到 1；限额 <=0 视为 0）。 */
    val progress: Float
        get() = if (limitMinor <= 0L) 0f else (spentMinor.toDouble() / limitMinor.toDouble()).toFloat().coerceIn(0f, 1f)
}

/**
 * 当月各支出分类预算进度：只返回设置了分类限额（>0）且分类仍存在的支出分类，按 sortOrder 排序。
 *
 * 口径与 [monthSummary] / [categoryShares] 一致：只算自然月内普通支出条目，转账不计；归档分类仍参与。
 */
fun LedgerConfig.categoryBudgetProgress(
    yearMonth: YearMonth,
    limits: Map<String, Long>,
): List<LedgerCategoryBudgetProgress> {
    if (limits.isEmpty()) return emptyList()
    val range = ledgerMonthRange(yearMonth)
    val spentByCategory = HashMap<String, Long>()
    for (entry in entries) {
        if (entry.kind != LedgerEntryKind.NORMAL || entry.direction != LedgerDirection.EXPENSE) continue
        if (entry.occurredEpochDay !in range.startEpochDay..range.endEpochDay) continue
        spentByCategory[entry.categoryId] = (spentByCategory[entry.categoryId] ?: 0L) + entry.amountMinor
    }
    return definitions
        .filter { it.isCategory && it.direction == LedgerDirection.EXPENSE && (limits[it.id] ?: 0L) > 0L }
        .sortedWith(compareBy({ it.sortOrder }, { it.name }))
        .map { category ->
            LedgerCategoryBudgetProgress(
                category = category,
                spentMinor = spentByCategory[category.id] ?: 0L,
                limitMinor = limits.getValue(category.id),
            )
        }
}
