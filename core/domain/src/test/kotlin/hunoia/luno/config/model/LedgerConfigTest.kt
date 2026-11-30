package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun payment(id: String, archived: Boolean = false) = LedgerDefinition(
        id = id,
        kind = LedgerDefinitionKind.PAYMENT,
        name = id,
        archived = archived,
    )

    private fun entry(
        id: String,
        direction: LedgerDirection,
        amount: Long,
        category: String,
        day: Long,
    ) = LedgerEntry(
        id = id,
        direction = direction,
        amountMinor = amount,
        categoryId = category,
        occurredEpochDay = day,
    )

    @Test
    fun `seed contains categories for both directions and payments`() {
        val seed = LedgerDefaults.seed()
        assertTrue(seed.activeCategories(LedgerDirection.EXPENSE).isNotEmpty())
        assertTrue(seed.activeCategories(LedgerDirection.INCOME).isNotEmpty())
        assertTrue(seed.activePayments().isNotEmpty())
        // 种子分类 id 稳定（重装 / 重 seed 不产生重复）。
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
                payment("p1"),
                payment("p2", archived = true),
            ),
        )
        assertEquals(listOf("a"), config.activeCategories(LedgerDirection.EXPENSE).map { it.id })
        assertEquals(listOf("c"), config.activeCategories(LedgerDirection.INCOME).map { it.id })
        assertEquals(listOf("p1"), config.activePayments().map { it.id })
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
            definitions = listOf(category("food")),
            entries = listOf(entry("e1", LedgerDirection.EXPENSE, 1500, "food", day)),
        )
        config = config.archiveDefinition("food")
        assertTrue(config.definitions.single().archived)
        // 旧记录不动，统计仍包含。
        assertEquals(1500, config.monthSummary(YearMonth.of(2026, 11)).totalExpenseMinor)
        assertTrue(config.activeCategories(LedgerDirection.EXPENSE).isEmpty())
        config = config.restoreDefinition("food")
        assertFalse(config.definitions.single().archived)
    }

    @Test
    fun `entry mutation helpers`() {
        val day = LocalDate.of(2026, 11, 2).toEpochDay()
        var config = LedgerConfig(entries = listOf(entry("e1", LedgerDirection.EXPENSE, 100, "c", day)))
        config = config.addEntry(entry("e2", LedgerDirection.INCOME, 200, "c", day))
        assertEquals(2, config.entries.size)
        config = config.updateEntry(config.entries.first().copy(amountMinor = 999))
        assertEquals(999, config.entries.first().amountMinor)
        config = config.deleteEntry("e1")
        assertEquals(1, config.entries.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative amount rejected`() {
        LedgerDefaults.seed().addEntry(
            entry("x", LedgerDirection.EXPENSE, -1, "c", 0),
        )
    }
}
