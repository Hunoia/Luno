package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.time.YearMonth

/**
 * 记账月度总预算（单月总额，按月独立）。
 *
 * 存于 [AdvancedSettings]（DataStore），不落记账 Room 表——记账 schema 变更会清库，
 * 预算放设置里既不冒清库风险，也能随备份域带走。
 *
 * key = `yyyy-MM`，value = 预算金额（分，>0）。没有记录 = 该月未设预算。
 */
@Serializable
@Keep
data class LedgerBudgetSettings(
    val monthly: Map<String, Long> = emptyMap(),
    /** 分类每月预算（categoryId → 金额分，>0）；缺省 = 未设，按月循环生效。 */
    val categoryLimits: Map<String, Long> = emptyMap(),
) {
    fun budgetOf(yearMonth: YearMonth): Long? = monthly[keyOf(yearMonth)]

    fun categoryLimitOf(categoryId: String): Long? = categoryLimits[categoryId]?.takeIf { it > 0L }

    fun withCategoryLimit(categoryId: String, minor: Long?): LedgerBudgetSettings {
        val next = categoryLimits.toMutableMap()
        if (minor == null || minor <= 0L) next.remove(categoryId) else next[categoryId] = minor
        return copy(categoryLimits = next)
    }

    fun withBudget(yearMonth: YearMonth, minor: Long?): LedgerBudgetSettings {
        val key = keyOf(yearMonth)
        val next = monthly.toMutableMap()
        if (minor == null || minor <= 0L) next.remove(key) else next[key] = minor
        return copy(monthly = next)
    }

    companion object {
        fun keyOf(yearMonth: YearMonth): String = "%04d-%02d".format(yearMonth.year, yearMonth.monthValue)
    }
}
