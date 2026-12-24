package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** 分类每月预算：只算当月普通支出，转账 / 收入 / 跨月不计；超支与进度口径。 */
class LedgerCategoryBudgetTest {

    private val month = YearMonth.of(2026, 11)
    private val range = ledgerMonthRange(month)

    private fun cat(id: String, name: String = id, archived: Boolean = false) = LedgerDefinition(
        id = id,
        kind = LedgerDefinitionKind.CATEGORY,
        name = name,
        direction = LedgerDirection.EXPENSE,
        archived = archived,
    )

    private fun entry(
        categoryId: String,
        amount: Long,
        day: Long = range.startEpochDay,
        direction: LedgerDirection = LedgerDirection.EXPENSE,
        kind: LedgerEntryKind = LedgerEntryKind.NORMAL,
    ) = LedgerEntry(
        kind = kind,
        direction = direction,
        amountMinor = amount,
        categoryId = categoryId,
        accountId = "acc",
        occurredEpochDay = day,
    )

    @Test
    fun `progress sums month expenses only`() {
        val config = LedgerConfig(
            definitions = listOf(cat("food"), cat("coffee"), cat("archived", archived = true)),
            entries = listOf(
                entry("food", 3000),
                entry("food", 2000, day = range.endEpochDay),
                entry("food", 9999, day = range.endEpochDay + 1), // 下月不计
                entry("food", 5000, direction = LedgerDirection.INCOME), // 收入不计
                entry("food", 7000, kind = LedgerEntryKind.TRANSFER), // 转账不计
                entry("coffee", 900),
                entry("archived", 100),
            ),
        )
        val limits = mapOf("food" to 6000L, "coffee" to 800L, "archived" to 50L, "ghost" to 100L)
        val rows = config.categoryBudgetProgress(month, limits)
        assertEquals(listOf("archived", "coffee", "food"), rows.map { it.category.id })

        val food = rows.first { it.category.id == "food" }
        assertEquals(5000L, food.spentMinor)
        assertEquals(6000L, food.limitMinor)
        assertFalse(food.overLimit)
        assertEquals(1000L, food.remainingMinor)
        assertEquals(5000f / 6000f, food.progress, 1e-4f)

        val coffee = rows.first { it.category.id == "coffee" }
        assertTrue(coffee.overLimit)
        assertEquals(1f, coffee.progress, 0f)

        val archived = rows.first { it.category.id == "archived" }
        assertTrue(archived.overLimit)
    }

    @Test
    fun `no limits returns empty and zero limit is ignored`() {
        val config = LedgerConfig(definitions = listOf(cat("food")), entries = listOf(entry("food", 100)))
        assertTrue(config.categoryBudgetProgress(month, emptyMap()).isEmpty())
        assertTrue(config.categoryBudgetProgress(month, mapOf("food" to 0L)).isEmpty())
    }

    @Test
    fun `budget settings with category limit adds and clears`() {
        val settings = LedgerBudgetSettings()
            .withCategoryLimit("food", 6000L)
            .withCategoryLimit("coffee", 0L)
        assertEquals(mapOf("food" to 6000L), settings.categoryLimits)
        assertEquals(6000L, settings.categoryLimitOf("food"))
        assertEquals(null, settings.categoryLimitOf("coffee"))
        assertTrue(settings.withCategoryLimit("food", null).categoryLimits.isEmpty())
    }
}
