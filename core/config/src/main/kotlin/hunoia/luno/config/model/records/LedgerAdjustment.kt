package hunoia.luno.config.model.records

import java.util.UUID
import kotlin.math.abs

/**
 * 余额调整的预留分类（固定 id，不随 seed 下发）。
 *
 * 首次调整时才创建；已存在就复用（归档 / 方向漂移会被纠正）。分类名由 UI 传入，
 * 这样纯领域层不依赖 Android 资源。调整条目与普通条目同形，因此天然计入月收支、
 * 分类占比与预算。
 */
object LedgerAdjustmentCategories {
    const val ExpenseId = "ledger-adjustment-expense"
    const val IncomeId = "ledger-adjustment-income"

    private val ids = setOf(ExpenseId, IncomeId)

    /** 是否为余额调整预留分类：录入选择器据此隐藏，避免用户手选系统分类。 */
    fun isAdjustmentCategory(id: String?): Boolean = id in ids

    fun idOf(direction: LedgerDirection): String = when (direction) {
        LedgerDirection.EXPENSE -> ExpenseId
        LedgerDirection.INCOME -> IncomeId
    }
}

/** 余额调整计划：[category] 非空表示需要先 upsert 分类；[entry] 是待写入的普通条目。 */
data class LedgerBalanceAdjustmentPlan(
    val category: LedgerDefinition?,
    val entry: LedgerEntry,
)

/**
 * 把账户余额从当前值调整到 [targetBalanceMinor]：目标更高记收入、更低记支出、相等不生成。
 *
 * 账户不存在或已归档时返回 null；生成的条目走 [validateEntry] 同一套校验。
 * 复用已有分类时若方向 / 归档状态不对会顺手纠正（固定 id 只服务调整写入）。
 */
fun LedgerConfig.planBalanceAdjustment(
    accountId: String,
    targetBalanceMinor: Long,
    categoryName: String,
    occurredEpochDay: Long,
    createdAtMillis: Long = System.currentTimeMillis(),
    entryId: String = UUID.randomUUID().toString(),
): LedgerBalanceAdjustmentPlan? {
    val account = accountById(accountId) ?: return null
    if (account.archived) return null
    val current = accountBalances()[accountId] ?: account.openingBalanceMinor
    val delta = targetBalanceMinor - current
    if (delta == 0L) return null
    val direction = if (delta > 0) LedgerDirection.INCOME else LedgerDirection.EXPENSE
    val categoryId = LedgerAdjustmentCategories.idOf(direction)
    val existing = definitions.firstOrNull { it.id == categoryId }
    val category = when {
        existing == null -> LedgerDefinition(
            id = categoryId,
            kind = LedgerDefinitionKind.CATEGORY,
            name = categoryName,
            iconKey = "tune",
            // 排在用户分类之后，不抢选择器头部。
            sortOrder = Int.MAX_VALUE,
            direction = direction,
        )

        existing.archived || existing.direction != direction || !existing.isCategory -> existing.copy(
            kind = LedgerDefinitionKind.CATEGORY,
            archived = false,
            direction = direction,
        )

        else -> null
    }
    val entry = LedgerEntry(
        id = entryId,
        kind = LedgerEntryKind.NORMAL,
        direction = direction,
        amountMinor = abs(delta),
        categoryId = categoryId,
        accountId = accountId,
        occurredEpochDay = occurredEpochDay,
        createdAtMillis = createdAtMillis,
    )
    val next = when {
        category == null -> this
        existing != null -> copy(definitions = definitions.map { if (it.id == category.id) category else it })
        else -> copy(definitions = definitions + category)
    }
    if (next.validateEntry(entry) != null) return null
    return LedgerBalanceAdjustmentPlan(category, entry)
}
