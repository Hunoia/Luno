package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerAdjustmentTest {

    private val today = LocalDate.of(2026, 11, 15).toEpochDay()

    private fun config(
        entries: List<LedgerEntry> = emptyList(),
        definitions: List<LedgerDefinition> = emptyList(),
    ) = LedgerConfig(
        definitions = listOf(
            LedgerDefinition(
                id = "cash",
                kind = LedgerDefinitionKind.ACCOUNT,
                name = "现金",
                sortOrder = 1,
                accountType = LedgerAccountType.CASH,
                openingBalanceMinor = 10_000,
            ),
            LedgerDefinition(
                id = "bank",
                kind = LedgerDefinitionKind.ACCOUNT,
                name = "银行卡",
                sortOrder = 2,
                accountType = LedgerAccountType.BANK,
            ),
            LedgerDefinition(
                id = "food",
                kind = LedgerDefinitionKind.CATEGORY,
                name = "餐饮",
                sortOrder = 1,
                direction = LedgerDirection.EXPENSE,
            ),
        ) + definitions,
        entries = entries,
    )

    @Test
    fun `target above current creates income adjustment`() {
        val plan = config().planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 15_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
            createdAtMillis = 1L,
            entryId = "adj-1",
        )
        val category = requireNotNull(plan?.category)
        assertEquals(LedgerAdjustmentCategories.IncomeId, category.id)
        assertEquals(LedgerDirection.INCOME, category.direction)
        assertFalse(category.archived)
        assertEquals(Int.MAX_VALUE, category.sortOrder)
        assertEquals("余额调整", category.name)
        val entry = requireNotNull(plan).entry
        assertEquals("adj-1", entry.id)
        assertEquals(LedgerDirection.INCOME, entry.direction)
        assertEquals(5_000, entry.amountMinor)
        assertEquals(LedgerAdjustmentCategories.IncomeId, entry.categoryId)
        assertEquals("cash", entry.accountId)
        assertEquals(today, entry.occurredEpochDay)
    }

    @Test
    fun `target below current creates expense adjustment`() {
        val plan = config().planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 6_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
        )
        val category = requireNotNull(plan?.category)
        assertEquals(LedgerAdjustmentCategories.ExpenseId, category.id)
        assertEquals(LedgerDirection.EXPENSE, category.direction)
        val entry = requireNotNull(plan).entry
        assertEquals(LedgerDirection.EXPENSE, entry.direction)
        assertEquals(4_000, entry.amountMinor)
    }

    @Test
    fun `current balance includes existing entries`() {
        val spent = LedgerEntry(
            direction = LedgerDirection.EXPENSE,
            amountMinor = 2_500,
            categoryId = "food",
            accountId = "cash",
            occurredEpochDay = today,
        )
        val plan = config(entries = listOf(spent)).planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 10_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
        )
        // 当前 = 10000 - 2500 = 7500，目标 10000 → 收入 2500。
        val entry = requireNotNull(plan).entry
        assertEquals(LedgerDirection.INCOME, entry.direction)
        assertEquals(2_500, entry.amountMinor)
    }

    @Test
    fun `same target returns null`() {
        assertNull(
            config().planBalanceAdjustment(
                accountId = "cash",
                targetBalanceMinor = 10_000,
                categoryName = "余额调整",
                occurredEpochDay = today,
            ),
        )
    }

    @Test
    fun `unknown or archived account returns null`() {
        assertNull(
            config().planBalanceAdjustment(
                accountId = "missing",
                targetBalanceMinor = 1,
                categoryName = "余额调整",
                occurredEpochDay = today,
            ),
        )
        val archived = config().archiveDefinition("cash")
        assertNull(
            archived.planBalanceAdjustment(
                accountId = "cash",
                targetBalanceMinor = 1,
                categoryName = "余额调整",
                occurredEpochDay = today,
            ),
        )
    }

    @Test
    fun `existing healthy category is reused without upsert`() {
        val existing = LedgerDefinition(
            id = LedgerAdjustmentCategories.IncomeId,
            kind = LedgerDefinitionKind.CATEGORY,
            name = "余额调整",
            direction = LedgerDirection.INCOME,
        )
        val plan = config(definitions = listOf(existing)).planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 11_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
        )
        assertNull(requireNotNull(plan).category)
        assertEquals(LedgerAdjustmentCategories.IncomeId, plan.entry.categoryId)
    }

    @Test
    fun `archived or direction-drifted category is corrected`() {
        val archived = LedgerDefinition(
            id = LedgerAdjustmentCategories.IncomeId,
            kind = LedgerDefinitionKind.CATEGORY,
            name = "余额调整",
            direction = LedgerDirection.INCOME,
            archived = true,
        )
        val plan = config(definitions = listOf(archived)).planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 11_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
        )
        val category = requireNotNull(plan?.category)
        assertFalse(category.archived)
        assertEquals(LedgerDirection.INCOME, category.direction)

        // 固定 id 的支出分类被改成收入方向：调整写入时纠正回支出。
        val drifted = LedgerDefinition(
            id = LedgerAdjustmentCategories.ExpenseId,
            kind = LedgerDefinitionKind.CATEGORY,
            name = "余额调整",
            direction = LedgerDirection.INCOME,
        )
        val expensePlan = config(definitions = listOf(drifted)).planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 9_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
        )
        val corrected = requireNotNull(expensePlan?.category)
        assertEquals(LedgerDirection.EXPENSE, corrected.direction)
        assertTrue(expensePlan.entry.amountMinor == 1_000L)
    }

    @Test
    fun `adjustment category predicate only matches reserved ids`() {
        assertTrue(LedgerAdjustmentCategories.isAdjustmentCategory(LedgerAdjustmentCategories.ExpenseId))
        assertTrue(LedgerAdjustmentCategories.isAdjustmentCategory(LedgerAdjustmentCategories.IncomeId))
        assertFalse(LedgerAdjustmentCategories.isAdjustmentCategory("food"))
        assertFalse(LedgerAdjustmentCategories.isAdjustmentCategory(null))
    }

    @Test
    fun `month totals and account entries share the same account filter`() {
        // 预留分类口径与统计函数解耦：调整条目是普通条目，按账户 / 月份照常被统计。
        val month = YearMonth.of(2026, 11)
        val plan = config().planBalanceAdjustment(
            accountId = "cash",
            targetBalanceMinor = 12_000,
            categoryName = "余额调整",
            occurredEpochDay = today,
        )
        val entry = requireNotNull(plan).entry
        val cfg = config(entries = listOf(entry), definitions = listOfNotNull(plan.category))
        assertEquals(1, cfg.entriesOfAccount("cash").size)
        assertEquals(2_000, cfg.accountMonthTotals(month, "cash").incomeMinor)
    }
}
