package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerConfigTest {

    private fun category(
        id: String,
        direction: LedgerDirection = LedgerDirection.EXPENSE,
        order: Int = 0,
        archived: Boolean = false,
    ) = LedgerDefinition(
        id = id,
        kind = LedgerDefinitionKind.CATEGORY,
        name = id,
        sortOrder = order,
        archived = archived,
        direction = direction,
    )

    private fun account(
        id: String,
        type: LedgerAccountType = LedgerAccountType.CASH,
        opening: Long = 0,
        archived: Boolean = false,
    ) = LedgerDefinition(
        id = id,
        kind = LedgerDefinitionKind.ACCOUNT,
        name = id,
        archived = archived,
        accountType = type,
        openingBalanceMinor = opening,
    )

    private fun entry(
        id: String,
        direction: LedgerDirection,
        amount: Long,
        category: String,
        day: Long,
        accountId: String = "cash",
    ) = LedgerEntry(
        id = id,
        direction = direction,
        amountMinor = amount,
        categoryId = category,
        accountId = accountId,
        occurredEpochDay = day,
    )

    @Test
    fun `seed contains categories for both directions and accounts`() {
        val seed = LedgerDefaults.seed()
        assertTrue(seed.activeCategories(LedgerDirection.EXPENSE).isNotEmpty())
        assertTrue(seed.activeCategories(LedgerDirection.INCOME).isNotEmpty())
        assertTrue(seed.activeAccounts().isNotEmpty())
        // 种子 id 稳定（重装 / 重 seed 不产生重复）。
        assertEquals(
            seed.definitions.map { it.id }.distinct(),
            seed.definitions.map { it.id },
        )
    }

    @Test
    fun `active selectors exclude archived and filter direction`() {
        val config = LedgerConfig(
            definitions = listOf(
                category("a", order = 1),
                category("b", archived = true, order = 2),
                category("c", direction = LedgerDirection.INCOME, order = 3),
                account("p1"),
                account("p2", archived = true),
            ),
        )
        assertEquals(listOf("a"), config.activeCategories(LedgerDirection.EXPENSE).map { it.id })
        assertEquals(listOf("c"), config.activeCategories(LedgerDirection.INCOME).map { it.id })
        assertEquals(listOf("p1"), config.activeAccounts().map { it.id })
    }

    @Test
    fun `upsert appends with trailing sort order and overwrites by id`() {
        var config = LedgerConfig(definitions = listOf(category("a", order = 5)))
        val added = LedgerDefinition(
            kind = LedgerDefinitionKind.CATEGORY,
            name = "b",
            direction = LedgerDirection.EXPENSE,
        )
        config = config.upsertDefinition(added)
        assertEquals(6, config.definitions.last().sortOrder)

        val renamed = config.definitions.last().copy(name = "b2")
        config = config.upsertDefinition(renamed)
        assertEquals(2, config.definitions.size)
        assertEquals("b2", config.definitions.last().name)
    }

    @Test
    fun `archive keeps records and hides from selector`() {
        val day = LocalDate.of(2026, 11, 15).toEpochDay()
        var config = LedgerConfig(
            definitions = listOf(category("food"), account("cash")),
            entries = listOf(entry("e1", LedgerDirection.EXPENSE, 1500, "food", day)),
        )
        config = config.archiveDefinition("food")
        assertTrue(config.definitions.first { it.id == "food" }.archived)
        // 旧记录不动，统计仍包含。
        assertEquals(1500, config.monthSummary(YearMonth.of(2026, 11)).totalExpenseMinor)
        assertTrue(config.activeCategories(LedgerDirection.EXPENSE).isEmpty())
        config = config.restoreDefinition("food")
        assertFalse(config.definitions.first { it.id == "food" }.archived)
    }

    @Test
    fun `delete archived account keeps entries and drops it from balances`() {
        val day = LocalDate.of(2026, 11, 15).toEpochDay()
        var config = LedgerConfig(
            definitions = listOf(
                category("food"),
                account("cash", opening = 1_000),
                account("old", opening = 500, archived = true),
            ),
            entries = listOf(
                entry("e1", LedgerDirection.EXPENSE, 200, "food", day, accountId = "cash"),
                entry("e2", LedgerDirection.EXPENSE, 300, "food", day, accountId = "old"),
            ),
        )
        assertEquals(1_000 + 500 - 200 - 300, config.netWorthMinor())
        config = config.deleteArchivedAccount("old")
        assertNull(config.accountById("old"))
        // 流水原样保留，只是余额 / 净资产跳过孤儿 id。
        assertEquals(2, config.entries.size)
        assertEquals(1_000 - 200, config.netWorthMinor())
        // 未归档账户与分类不参与删除。
        assertEquals(config, config.deleteArchivedAccount("cash"))
        assertEquals(config, config.deleteArchivedAccount("food"))
    }

    @Test
    fun `entry mutation helpers`() {
        val day = LocalDate.of(2026, 11, 2).toEpochDay()
        var config = LedgerConfig(
            definitions = listOf(category("c"), account("cash")),
            entries = listOf(entry("e1", LedgerDirection.EXPENSE, 100, "c", day)),
        )
        config = config.addEntry(entry("e2", LedgerDirection.INCOME, 200, "c", day))
        assertEquals(2, config.entries.size)
        config = config.updateEntry(config.entries.first().copy(amountMinor = 999))
        assertEquals(999, config.entries.first().amountMinor)
        config = config.deleteEntry("e1")
        assertEquals(1, config.entries.size)
    }

    @Test
    fun `account balances include opening income expense and transfers`() {
        val day = LocalDate.of(2026, 11, 2).toEpochDay()
        val config = LedgerConfig(
            definitions = listOf(
                category("food"),
                account("cash", opening = 10_000),
                account("bank", opening = 50_000),
                account("credit", type = LedgerAccountType.CREDIT, opening = -20_000),
            ),
            entries = listOf(
                entry("e1", LedgerDirection.EXPENSE, 1_500, "food", day, accountId = "cash"),
                entry("e2", LedgerDirection.INCOME, 6_000, "food", day, accountId = "cash"),
                LedgerEntry(
                    id = "t1",
                    kind = LedgerEntryKind.TRANSFER,
                    direction = LedgerDirection.EXPENSE,
                    amountMinor = 2_000,
                    accountId = "cash",
                    transferAccountId = "bank",
                    occurredEpochDay = day,
                ),
            ),
        )
        val balances = config.accountBalances()
        assertEquals(10_000 - 1_500 + 6_000 - 2_000, balances.getValue("cash"))
        assertEquals(50_000 + 2_000, balances.getValue("bank"))
        assertEquals(-20_000, balances.getValue("credit"))
        assertEquals(balances.values.sum(), config.netWorthMinor())
    }

    @Test
    fun `transfers are excluded from month summary and category shares`() {
        val day = LocalDate.of(2026, 11, 2).toEpochDay()
        val config = LedgerConfig(
            definitions = listOf(category("food"), account("cash"), account("bank")),
            entries = listOf(
                entry("e1", LedgerDirection.EXPENSE, 1_000, "food", day),
                LedgerEntry(
                    id = "t1",
                    kind = LedgerEntryKind.TRANSFER,
                    direction = LedgerDirection.EXPENSE,
                    amountMinor = 9_999,
                    accountId = "cash",
                    transferAccountId = "bank",
                    occurredEpochDay = day,
                ),
            ),
        )
        val summary = config.monthSummary(YearMonth.of(2026, 11))
        assertEquals(1_000, summary.totalExpenseMinor)
        assertEquals(0, summary.totalIncomeMinor)
        assertEquals(1_000, config.categoryShares(YearMonth.of(2026, 11), LedgerDirection.EXPENSE).single().amountMinor)
    }

    @Test
    fun `entry validation catches missing and invalid targets`() {
        val day = LocalDate.of(2026, 11, 2).toEpochDay()
        val config = LedgerConfig(
            definitions = listOf(category("food"), category("wage", LedgerDirection.INCOME), account("cash"), account("bank")),
        )
        assertNull(config.validateEntry(entry("e1", LedgerDirection.EXPENSE, 100, "food", day)))
        assertEquals(
            LedgerEntryError.CATEGORY_DIRECTION_MISMATCH,
            config.validateEntry(entry("e2", LedgerDirection.INCOME, 100, "food", day)),
        )
        assertEquals(
            LedgerEntryError.ACCOUNT_MISSING,
            config.validateEntry(entry("e3", LedgerDirection.EXPENSE, 100, "food", day, accountId = "missing")),
        )
        assertEquals(
            LedgerEntryError.TRANSFER_SAME_ACCOUNT,
            config.validateEntry(
                LedgerEntry(
                    kind = LedgerEntryKind.TRANSFER,
                    direction = LedgerDirection.EXPENSE,
                    amountMinor = 100,
                    accountId = "cash",
                    transferAccountId = "cash",
                    occurredEpochDay = day,
                ),
            ),
        )
    }
}
