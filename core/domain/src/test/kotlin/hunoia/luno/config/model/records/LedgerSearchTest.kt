package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LedgerSearchTest {

    private val month = YearMonth.of(2026, 11)

    private fun day(monthValue: Int, d: Int) = LocalDate.of(2026, monthValue, d).toEpochDay()

    private val definitions = listOf(
        LedgerDefinition(
            id = "food",
            kind = LedgerDefinitionKind.CATEGORY,
            name = "餐饮",
            sortOrder = 1,
            direction = LedgerDirection.EXPENSE,
        ),
        LedgerDefinition(
            id = "traffic",
            kind = LedgerDefinitionKind.CATEGORY,
            name = "交通",
            sortOrder = 2,
            direction = LedgerDirection.EXPENSE,
        ),
        LedgerDefinition(
            id = "wage",
            kind = LedgerDefinitionKind.CATEGORY,
            name = "工资",
            sortOrder = 3,
            direction = LedgerDirection.INCOME,
        ),
        LedgerDefinition(
            id = "cash",
            kind = LedgerDefinitionKind.ACCOUNT,
            name = "现金",
            sortOrder = 1,
            accountType = LedgerAccountType.CASH,
        ),
        LedgerDefinition(
            id = "bank",
            kind = LedgerDefinitionKind.ACCOUNT,
            name = "银行卡",
            sortOrder = 2,
            accountType = LedgerAccountType.BANK,
        ),
    )

    private val lunch = LedgerEntry(
        id = "lunch",
        direction = LedgerDirection.EXPENSE,
        amountMinor = 1_234,
        categoryId = "food",
        accountId = "cash",
        occurredEpochDay = day(11, 5),
        createdAtMillis = 1,
        note = "午饭",
    )

    private val metro = LedgerEntry(
        id = "metro",
        direction = LedgerDirection.EXPENSE,
        amountMinor = 300,
        categoryId = "traffic",
        accountId = "bank",
        occurredEpochDay = day(11, 6),
        createdAtMillis = 2,
        note = "地铁",
    )

    private val wage = LedgerEntry(
        id = "wage-entry",
        direction = LedgerDirection.INCOME,
        amountMinor = 600_000,
        categoryId = "wage",
        accountId = "bank",
        occurredEpochDay = day(11, 7),
        createdAtMillis = 3,
        note = "工资",
    )

    private val transfer = LedgerEntry(
        id = "transfer",
        kind = LedgerEntryKind.TRANSFER,
        direction = LedgerDirection.EXPENSE,
        amountMinor = 50_000,
        accountId = "cash",
        transferAccountId = "bank",
        occurredEpochDay = day(11, 8),
        createdAtMillis = 4,
        note = "转给银行",
    )

    private val octoberLunch = LedgerEntry(
        id = "october-lunch",
        direction = LedgerDirection.EXPENSE,
        amountMinor = 1_000,
        categoryId = "food",
        accountId = "cash",
        occurredEpochDay = day(10, 20),
        createdAtMillis = 5,
        note = "十月午饭",
    )

    private val config = LedgerConfig(
        definitions = definitions,
        entries = listOf(lunch, metro, wage, transfer, octoberLunch),
    )

    @Test
    fun `query matches note across months`() {
        val result = config.searchEntries(LedgerSearchFilter(query = "午饭"))
        assertEquals(listOf("lunch", "october-lunch"), result.map { it.id })
    }

    @Test
    fun `month filter narrows to natural month`() {
        val result = config.searchEntries(
            LedgerSearchFilter(query = "午饭", month = month),
        )
        assertEquals(listOf("lunch"), result.map { it.id })
    }

    @Test
    fun `query matches category account and amount text`() {
        assertEquals(listOf("metro"), config.searchEntries(LedgerSearchFilter(query = "交通")).map { it.id })
        // 「银行卡」命中账户为 bank 的条目：地铁、工资、转账（转入）。
        assertEquals(
            listOf("transfer", "wage-entry", "metro"),
            config.searchEntries(LedgerSearchFilter(query = "银行卡")).map { it.id },
        )
        assertEquals(listOf("lunch"), config.searchEntries(LedgerSearchFilter(query = "12.34")).map { it.id })
        // 分值整数也命中。
        assertEquals(listOf("lunch"), config.searchEntries(LedgerSearchFilter(query = "1234")).map { it.id })
        // 列表展示带千分位：按展示形态输入也要命中（工资 6000.00 → 6,000.00）。
        assertEquals(listOf("wage-entry"), config.searchEntries(LedgerSearchFilter(query = "6,000.00")).map { it.id })
    }

    @Test
    fun `scope separates transfer from income and expense`() {
        assertEquals(
            listOf("october-lunch", "lunch", "metro").sorted(),
            config.searchEntries(LedgerSearchFilter(scope = LedgerSearchScope.EXPENSE)).map { it.id }.sorted(),
        )
        assertEquals(
            listOf("wage-entry"),
            config.searchEntries(LedgerSearchFilter(scope = LedgerSearchScope.INCOME)).map { it.id },
        )
        assertEquals(
            listOf("transfer"),
            config.searchEntries(LedgerSearchFilter(scope = LedgerSearchScope.TRANSFER)).map { it.id },
        )
    }

    @Test
    fun `category and account filters apply`() {
        assertEquals(
            listOf("lunch", "october-lunch"),
            config.searchEntries(LedgerSearchFilter(categoryId = "food")).map { it.id },
        )
        // 现金作为转出账户也命中；银行卡作为转入账户在另一条上命中。
        assertEquals(
            listOf("transfer", "lunch", "october-lunch"),
            config.searchEntries(LedgerSearchFilter(accountId = "cash")).map { it.id },
        )
    }

    @Test
    fun `empty filter returns all entries newest first`() {
        assertEquals(
            listOf("transfer", "wage-entry", "metro", "lunch", "october-lunch"),
            config.searchEntries(LedgerSearchFilter()).map { it.id },
        )
    }

    @Test
    fun `unknown category query does not fabricate entries`() {
        val orphan = lunch.copy(id = "orphan", categoryId = "missing")
        val cfg = config.copy(entries = listOf(orphan))
        assertEquals(emptyList<LedgerEntry>(), cfg.searchEntries(LedgerSearchFilter(query = "餐饮")))
        assertEquals(listOf("orphan"), cfg.searchEntries(LedgerSearchFilter(query = "午饭")).map { it.id })
    }
}
