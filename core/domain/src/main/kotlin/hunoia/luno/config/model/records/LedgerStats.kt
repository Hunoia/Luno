package hunoia.luno.config.model.records

import java.time.LocalDate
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

/** epochDay → 当月（展示层月份切换用）。 */
fun ledgerMonthOf(epochDay: Long): YearMonth = YearMonth.from(LocalDate.ofEpochDay(epochDay))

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
