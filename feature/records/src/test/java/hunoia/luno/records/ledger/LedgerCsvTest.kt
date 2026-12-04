package hunoia.luno.records.ledger

import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LedgerCsvTest {
    private val today = LocalDate.of(2026, 11, 30)

    private fun sampleConfig(): LedgerConfig {
        val food = LedgerDefinition(
            id = "cat-food",
            kind = LedgerDefinitionKind.CATEGORY,
            name = "三餐",
            direction = LedgerDirection.EXPENSE,
            sortOrder = 1,
        )
        val salary = LedgerDefinition(
            id = "cat-salary",
            kind = LedgerDefinitionKind.CATEGORY,
            name = "工资",
            direction = LedgerDirection.INCOME,
            sortOrder = 2,
        )
        val alipay = LedgerDefinition(id = "acc-alipay", kind = LedgerDefinitionKind.ACCOUNT, name = "支付宝", sortOrder = 1)
        val bank = LedgerDefinition(id = "acc-bank", kind = LedgerDefinitionKind.ACCOUNT, name = "农业银行", sortOrder = 2)
        return LedgerConfig(
            definitions = listOf(food, salary, alipay, bank),
            entries = listOf(
                LedgerEntry(
                    id = "e1",
                    direction = LedgerDirection.EXPENSE,
                    amountMinor = 1199,
                    categoryId = "cat-food",
                    accountId = "acc-alipay",
                    occurredEpochDay = today.toEpochDay(),
                    note = "午餐, 加辣",
                ),
                LedgerEntry(
                    id = "e2",
                    direction = LedgerDirection.INCOME,
                    amountMinor = 10000,
                    categoryId = "cat-salary",
                    accountId = "acc-bank",
                    occurredEpochDay = today.toEpochDay(),
                ),
                LedgerEntry(
                    id = "e3",
                    kind = LedgerEntryKind.TRANSFER,
                    direction = LedgerDirection.EXPENSE,
                    amountMinor = 5000,
                    accountId = "acc-alipay",
                    transferAccountId = "acc-bank",
                    occurredEpochDay = today.toEpochDay(),
                ),
            ),
        )
    }

    @Test
    fun `encode then parse round trips entries`() {
        val original = sampleConfig()
        val csv = encodeLedgerCsv(original)
        val plan = parseLedgerCsv(csv, LedgerConfig())

        assertEquals(3, plan.entries.size)
        assertEquals(0, plan.skippedRows)
        // 分类 / 账户缺失应自动创建。
        assertTrue(plan.newDefinitions.any { it.name == "三餐" && it.direction == LedgerDirection.EXPENSE })
        assertTrue(plan.newDefinitions.any { it.name == "支付宝" && it.isAccount })

        val byAmount = plan.entries.associateBy { it.amountMinor }
        assertEquals(LedgerDirection.EXPENSE, byAmount.getValue(1199).direction)
        assertEquals("午餐, 加辣", byAmount.getValue(1199).note)
        assertEquals(LedgerEntryKind.TRANSFER, byAmount.getValue(5000).kind)
        assertNotNull(byAmount.getValue(5000).transferAccountId)
        assertEquals(LedgerDirection.INCOME, byAmount.getValue(10000).direction)
    }

    @Test
    fun `parse reuses existing definitions by name and direction`() {
        val original = sampleConfig()
        val csv = encodeLedgerCsv(original)
        val plan = parseLedgerCsv(csv, original)
        // 已存在的分类 / 账户不应再新建。
        assertTrue(plan.newDefinitions.isEmpty())
        assertEquals(3, plan.entries.size)
        assertTrue(plan.entries.all { it.categoryId != "" || it.isTransfer })
    }

    @Test
    fun `source id dedupes against existing entries`() {
        val csv = """
            日期,类型,分类,账户,对方账户,金额,备注,来源ID
            2026-11-30,支出,三餐,支付宝,,11.99,,qj-1
        """.trimIndent()
        val existing = LedgerConfig(
            definitions = emptyList(),
            entries = listOf(
                LedgerEntry(
                    direction = LedgerDirection.EXPENSE,
                    amountMinor = 1199,
                    occurredEpochDay = today.toEpochDay(),
                    sourceKey = "qj-1",
                ),
            ),
        )
        val plan = parseLedgerCsv(csv, existing)
        assertEquals(0, plan.entries.size)
        assertEquals(1, plan.skippedRows)
    }

    @Test
    fun `bad rows are skipped`() {
        val csv = """
            日期,类型,分类,账户,对方账户,金额,备注,来源ID
            ,支出,三餐,支付宝,,abc,,
            2026-11-30,支出,三餐,支付宝,,11.99,,
            2026-11-29,未知类型,三餐,支付宝,,11.99,,
        """.trimIndent()
        val plan = parseLedgerCsv(csv, LedgerConfig())
        assertEquals(1, plan.entries.size)
        assertEquals(2, plan.skippedRows)
        assertEquals(3, plan.totalRows)
    }

    @Test
    fun `default account is applied when blank`() {
        val csv = """
            日期,类型,分类,账户,对方账户,金额,备注,来源ID
            2026-11-30,支出,三餐,,,12.00,,
        """.trimIndent()
        val plan = parseLedgerCsv(csv, LedgerConfig())
        assertEquals(1, plan.entries.size)
        assertTrue(plan.newDefinitions.any { it.name == DefaultAccountName && it.isAccount })
    }

    @Test
    fun `amount with two decimals converts to cents`() {
        val csv = """
            日期,类型,分类,账户,对方账户,金额,备注,来源ID
            2026-11-30,收入,工资,农业银行,,1234.56,,
        """.trimIndent()
        val plan = parseLedgerCsv(csv, LedgerConfig())
        assertEquals(123456L, plan.entries.single().amountMinor)
    }
}
