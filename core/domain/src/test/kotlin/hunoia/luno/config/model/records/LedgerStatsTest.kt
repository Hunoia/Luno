package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerStatsTest {

    private val month = YearMonth.of(2026, 11)

    private fun config(entries: List<LedgerEntry>) = LedgerConfig(
        definitions = listOf(
            LedgerDefinition(
                id = "food",
                kind = LedgerDefinitionKind.CATEGORY,
                name = "餐饮",
                direction = LedgerDirection.EXPENSE,
            ),
            LedgerDefinition(
                id = "traffic",
                kind = LedgerDefinitionKind.CATEGORY,
                name = "交通",
                direction = LedgerDirection.EXPENSE,
            ),
            LedgerDefinition(
                id = "wage",
                kind = LedgerDefinitionKind.CATEGORY,
                name = "工资",
                direction = LedgerDirection.INCOME,
            ),
        ),
        entries = entries,
    )

    private fun day(d: Int) = LocalDate.of(2026, 11, d).toEpochDay()

    private fun entryOn(
        direction: LedgerDirection,
        amount: Long,
        category: String,
        epochDay: Long,
    ) = LedgerEntry(
        direction = direction,
        amountMinor = amount,
        categoryId = category,
        occurredEpochDay = epochDay,
    )

    private fun expense(amount: Long, dayOfMonth: Int, category: String = "food") = entryOn(LedgerDirection.EXPENSE, amount, category, day(dayOfMonth))

    private fun income(amount: Long, dayOfMonth: Int, category: String = "wage") = entryOn(LedgerDirection.INCOME, amount, category, day(dayOfMonth))

    @Test
    fun `month range covers natural month exactly`() {
        val range = ledgerMonthRange(month)
        assertEquals(day(1), range.startEpochDay)
        // 11 月 30 天：区间右端 = 11-30。
        assertEquals(LocalDate.of(2026, 11, 30).toEpochDay(), range.endEpochDay)
        assertTrue(range.contains(day(1)))
        assertTrue(range.contains(day(30)))
        assertFalse(range.contains(LocalDate.of(2026, 10, 31).toEpochDay()))
        assertFalse(range.contains(LocalDate.of(2026, 12, 1).toEpochDay()))
    }

    @Test
    fun `month summary sums directions separately`() {
        val summary = config(
            listOf(
                expense(1000, 1),
                expense(250, 15),
                income(6000, 10),
                // 跨月条目不计（10 月最后一天）。
                entryOn(LedgerDirection.EXPENSE, 999, "food", LocalDate.of(2026, 10, 31).toEpochDay()),
            ),
        ).monthSummary(month)
        assertEquals(1250, summary.totalExpenseMinor)
        assertEquals(6000, summary.totalIncomeMinor)
        assertEquals(4750, summary.balanceMinor)
    }

    @Test
    fun `empty month summary is zero`() {
        val summary = config(emptyList()).monthSummary(month)
        assertEquals(0, summary.totalExpenseMinor)
        assertEquals(0, summary.totalIncomeMinor)
        assertEquals(0, summary.balanceMinor)
    }

    @Test
    fun `category shares sorted desc with fraction of direction total`() {
        val shares = config(
            listOf(
                expense(300, 1, category = "food"),
                expense(100, 2, category = "traffic"),
                income(500, 4),
            ),
        ).categoryShares(month, LedgerDirection.EXPENSE)
        assertEquals(2, shares.size)
        assertEquals("food", shares[0].definition.id)
        assertEquals(300, shares[0].amountMinor)
        assertEquals(0.75f, shares[0].fraction, 1e-6f)
        assertEquals(100, shares[1].amountMinor)
        assertEquals(0.25f, shares[1].fraction, 1e-6f)
    }

    @Test
    fun `shares keep archived categories and skip orphan ids`() {
        val cfg = config(listOf(expense(100, 1, category = "food"), expense(100, 2, category = "traffic")))
            .archiveDefinition("food")
        val shares = cfg.categoryShares(month, LedgerDirection.EXPENSE)
        // 归档分类照常统计；同金额按 map 序稳定，都返回即验证「归档不丢」。
        assertEquals(2, shares.size)
        assertEquals(setOf("food", "traffic"), shares.map { it.definition.id }.toSet())
    }

    @Test
    fun `shares empty when month has no entries`() {
        val shares = config(emptyList()).categoryShares(month, LedgerDirection.EXPENSE)
        assertEquals(emptyList<LedgerCategoryShare>(), shares)
    }

    @Test
    fun `monthOf maps epoch day back to month`() {
        assertEquals(month, ledgerMonthOf(day(15)))
    }

    @Test
    fun `month sequence ends at given month in ascending order`() {
        assertEquals(
            listOf(
                YearMonth.of(2026, 6),
                YearMonth.of(2026, 7),
                YearMonth.of(2026, 8),
                YearMonth.of(2026, 9),
                YearMonth.of(2026, 10),
                YearMonth.of(2026, 11),
            ),
            ledgerMonthSequence(month, 6),
        )
        // 跨年回退。
        assertEquals(
            listOf(YearMonth.of(2025, 12), YearMonth.of(2026, 1)),
            ledgerMonthSequence(YearMonth.of(2026, 1), 2),
        )
        assertTrue(ledgerMonthSequence(month, 0).isEmpty())
        assertTrue(ledgerMonthSequence(month, -1).isEmpty())
    }

    @Test
    fun `monthly summaries use the same month summary per entry`() {
        val cfg = config(
            listOf(
                expense(1000, 1),
                income(3000, 2),
                entryOn(LedgerDirection.EXPENSE, 500, "food", LocalDate.of(2026, 10, 3).toEpochDay()),
            ),
        )
        val summaries = cfg.monthlySummaries(listOf(YearMonth.of(2026, 10), month))
        assertEquals(2, summaries.size)
        assertEquals(YearMonth.of(2026, 10), summaries[0].yearMonth)
        assertEquals(500, summaries[0].totalExpenseMinor)
        assertEquals(0, summaries[0].totalIncomeMinor)
        assertEquals(month, summaries[1].yearMonth)
        assertEquals(1000, summaries[1].totalExpenseMinor)
        assertEquals(3000, summaries[1].totalIncomeMinor)
        assertEquals(2000, summaries[1].balanceMinor)
    }

    private fun accountConfig(entries: List<LedgerEntry>) = config(entries).copy(
        definitions = config(emptyList()).definitions + listOf(
            LedgerDefinition(
                id = "cash",
                kind = LedgerDefinitionKind.ACCOUNT,
                name = "现金",
                accountType = LedgerAccountType.CASH,
            ),
            LedgerDefinition(
                id = "bank",
                kind = LedgerDefinitionKind.ACCOUNT,
                name = "银行卡",
                accountType = LedgerAccountType.BANK,
            ),
        ),
    )

    @Test
    fun `entries of account include normal and both transfer directions`() {
        val normal = LedgerEntry(
            id = "normal",
            direction = LedgerDirection.EXPENSE,
            amountMinor = 100,
            categoryId = "food",
            accountId = "cash",
            occurredEpochDay = day(5),
            createdAtMillis = 5,
        )
        val transferOut = LedgerEntry(
            id = "out",
            kind = LedgerEntryKind.TRANSFER,
            direction = LedgerDirection.EXPENSE,
            amountMinor = 200,
            accountId = "cash",
            transferAccountId = "bank",
            occurredEpochDay = day(6),
            createdAtMillis = 6,
        )
        val transferIn = LedgerEntry(
            id = "in",
            kind = LedgerEntryKind.TRANSFER,
            direction = LedgerDirection.EXPENSE,
            amountMinor = 300,
            accountId = "bank",
            transferAccountId = "cash",
            occurredEpochDay = day(7),
            createdAtMillis = 7,
        )
        val other = LedgerEntry(
            id = "other",
            direction = LedgerDirection.EXPENSE,
            amountMinor = 400,
            categoryId = "food",
            accountId = "bank",
            occurredEpochDay = day(8),
            createdAtMillis = 8,
        )
        val cfg = accountConfig(listOf(normal, transferOut, transferIn, other))

        assertEquals(listOf("in", "out", "normal"), cfg.entriesOfAccount("cash").map { it.id })
        assertEquals(listOf("other", "in", "out"), cfg.entriesOfAccount("bank").map { it.id })
    }

    @Test
    fun `account month totals split income expense and transfers`() {
        val entries = listOf(
            income(500, 1).copy(accountId = "cash"),
            expense(120, 2).copy(accountId = "cash"),
            LedgerEntry(
                id = "out",
                kind = LedgerEntryKind.TRANSFER,
                direction = LedgerDirection.EXPENSE,
                amountMinor = 1_000,
                accountId = "cash",
                transferAccountId = "bank",
                occurredEpochDay = day(3),
                createdAtMillis = 3,
            ),
            LedgerEntry(
                id = "in",
                kind = LedgerEntryKind.TRANSFER,
                direction = LedgerDirection.EXPENSE,
                amountMinor = 700,
                accountId = "bank",
                transferAccountId = "cash",
                occurredEpochDay = day(4),
                createdAtMillis = 4,
            ),
            // 跨月不计。
            entryOn(LedgerDirection.EXPENSE, 9_999, "food", LocalDate.of(2026, 12, 1).toEpochDay()),
        )
        val cfg = accountConfig(entries)

        val cash = cfg.accountMonthTotals(month, "cash")
        assertEquals(month, cash.yearMonth)
        assertEquals(500, cash.incomeMinor)
        assertEquals(120, cash.expenseMinor)
        assertEquals(700, cash.transferInMinor)
        assertEquals(1_000, cash.transferOutMinor)
        assertEquals(80, cash.netMinor)

        val bank = cfg.accountMonthTotals(month, "bank")
        assertEquals(0, bank.incomeMinor)
        assertEquals(0, bank.expenseMinor)
        assertEquals(1_000, bank.transferInMinor)
        assertEquals(700, bank.transferOutMinor)
        assertEquals(300, bank.netMinor)
    }
}
