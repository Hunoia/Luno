package hunoia.luno.config.model.records

import java.time.YearMonth

/** 搜索的方向范围：转账单列，不混进收入 / 支出。 */
enum class LedgerSearchScope {
    ALL,
    EXPENSE,
    INCOME,
    TRANSFER,
}

/**
 * 记账搜索条件。全部字段可空 / 默认放开；[month] 为 null 表示跨月。
 *
 * 纯数据，不绑 UI：筛选行的 chip / 菜单只改它，结果由 [searchEntries] 统一算。
 */
data class LedgerSearchFilter(
    val query: String = "",
    val scope: LedgerSearchScope = LedgerSearchScope.ALL,
    val month: YearMonth? = null,
    val categoryId: String? = null,
    val accountId: String? = null,
)

/** 分 → 纯文本金额（`12.34`），搜索命中的文本口径，不依赖 UI 资源。 */
fun formatLedgerAmountText(amountMinor: Long): String {
    val abs = kotlin.math.abs(amountMinor)
    return "${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/**
 * 按 [filter] 过滤条目，按「发生日倒序 + 录入时刻倒序」返回（与主页列表同口径）。
 *
 * 查询串匹配备注、分类名、账户名、转账对方账户名、金额文本与分值本身；
 * 定义已物理丢失时名称按空串处理，不虚构。
 */
fun LedgerConfig.searchEntries(filter: LedgerSearchFilter): List<LedgerEntry> {
    val query = filter.query.trim()
    val range = filter.month?.let(::ledgerMonthRange)
    val definitionsById = definitions.associateBy { it.id }
    return entries.asSequence()
        .filter { entry ->
            when (filter.scope) {
                LedgerSearchScope.ALL -> true
                LedgerSearchScope.EXPENSE -> entry.kind == LedgerEntryKind.NORMAL && entry.direction == LedgerDirection.EXPENSE
                LedgerSearchScope.INCOME -> entry.kind == LedgerEntryKind.NORMAL && entry.direction == LedgerDirection.INCOME
                LedgerSearchScope.TRANSFER -> entry.kind == LedgerEntryKind.TRANSFER
            }
        }
        .filter { entry -> range == null || range.contains(entry.occurredEpochDay) }
        .filter { entry ->
            filter.categoryId == null || (entry.kind == LedgerEntryKind.NORMAL && entry.categoryId == filter.categoryId)
        }
        .filter { entry ->
            filter.accountId == null ||
                entry.accountId == filter.accountId ||
                (entry.kind == LedgerEntryKind.TRANSFER && entry.transferAccountId == filter.accountId)
        }
        .filter { entry ->
            query.isEmpty() || entry.searchText(definitionsById).contains(query, ignoreCase = true)
        }
        .sortedWith(
            compareByDescending<LedgerEntry> { it.occurredEpochDay }
                .thenByDescending { it.createdAtMillis },
        )
        .toList()
}

private fun LedgerEntry.searchText(definitionsById: Map<String, LedgerDefinition>): String = buildString {
    append(note)
    append(' ')
    append(definitionsById[categoryId]?.takeIf { it.isCategory }?.name.orEmpty())
    append(' ')
    append(definitionsById[accountId]?.takeIf { it.isAccount }?.name.orEmpty())
    append(' ')
    append(transferAccountId?.let { definitionsById[it]?.takeIf { d -> d.isAccount }?.name }.orEmpty())
    append(' ')
    append(formatLedgerAmountText(amountMinor))
    append(' ')
    append(amountMinor)
}
