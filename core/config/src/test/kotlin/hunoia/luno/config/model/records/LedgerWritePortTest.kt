package hunoia.luno.config.model.records

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LedgerWritePortTest {

    private val day = LocalDate.of(2026, 12, 1).toEpochDay()

    private fun config(
        categoryArchived: Boolean = false,
        accountArchived: Boolean = false,
    ) = LedgerConfig(
        definitions = listOf(
            LedgerDefinition(
                id = "food",
                kind = LedgerDefinitionKind.CATEGORY,
                name = "餐饮",
                direction = LedgerDirection.EXPENSE,
                archived = categoryArchived,
            ),
            LedgerDefinition(
                id = "cash",
                kind = LedgerDefinitionKind.ACCOUNT,
                name = "现金",
                accountType = LedgerAccountType.CASH,
                archived = accountArchived,
            ),
            LedgerDefinition(
                id = "bank",
                kind = LedgerDefinitionKind.ACCOUNT,
                name = "银行卡",
                accountType = LedgerAccountType.BANK,
            ),
        ),
    )

    private fun entry(category: String = "food", account: String = "cash") = LedgerEntry(
        direction = LedgerDirection.EXPENSE,
        amountMinor = 1250,
        categoryId = category,
        accountId = account,
        occurredEpochDay = day,
    )

    @Test
    fun `recognition write accepts active definitions`() {
        assertNull(config().validateRecognitionEntry(entry()))
    }

    @Test
    fun `recognition write rejects archived category or account`() {
        assertEquals(
            LedgerRecognitionReject.CATEGORY_ARCHIVED.name,
            config(categoryArchived = true).validateRecognitionEntry(entry()),
        )
        assertEquals(
            LedgerRecognitionReject.ACCOUNT_ARCHIVED.name,
            config(accountArchived = true).validateRecognitionEntry(entry()),
        )
    }

    @Test
    fun `recognition write still enforces base validation`() {
        assertEquals(
            LedgerEntryError.CATEGORY_MISSING.name,
            config().validateRecognitionEntry(entry(category = "missing")),
        )
        assertEquals(
            LedgerEntryError.AMOUNT_INVALID.name,
            config().validateRecognitionEntry(entry().copy(amountMinor = 0)),
        )
    }

    @Test
    fun `missing port fails closed instead of throwing`() = runBlocking {
        LedgerWritePorts.install(null)
        val result = LedgerWritePorts.current.record(entry(), "key")
        assertTrue(result is LedgerWriteResult.Failure)
        assertTrue(!LedgerWritePorts.current.undo("any"))
    }

    @Test
    fun `installed port is used and can be reset`() = runBlocking {
        val recorded = mutableListOf<LedgerEntry>()
        LedgerWritePorts.install(object : LedgerWritePort {
            override suspend fun record(entry: LedgerEntry, idempotencyKey: String?): LedgerWriteResult {
                recorded += entry
                return LedgerWriteResult.Success(entry.id)
            }

            override suspend fun undo(entryId: String): Boolean = true
        })
        val result = LedgerWritePorts.current.record(entry(), "key")
        assertEquals(1, recorded.size)
        assertTrue(result is LedgerWriteResult.Success)
        assertTrue(LedgerWritePorts.current.undo("any"))
        LedgerWritePorts.install(null)
    }
}
