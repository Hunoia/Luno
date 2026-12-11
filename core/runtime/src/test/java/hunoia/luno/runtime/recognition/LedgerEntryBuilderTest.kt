package hunoia.luno.runtime.recognition

import hunoia.luno.config.model.recognition.LedgerDelivery
import hunoia.luno.config.model.recognition.RecognitionLedgerSpec
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.records.LedgerDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerEntryBuilderTest {

    private fun item(
        value: String,
        text: String = "微信支付 12.50 星巴克",
        groups: List<String> = emptyList(),
    ) = RecognizedItem(
        ruleId = "rule-1",
        ruleName = "微信",
        value = value,
        urls = emptyList(),
        output = RecognitionOutput.Ledger(),
        sourceText = text,
        groups = groups,
    )

    private fun spec(
        noteTemplate: String = "{text}",
        amountFromCapture: Boolean = true,
        fixed: Long = 0,
    ) = RecognitionLedgerSpec(
        direction = LedgerDirection.EXPENSE,
        categoryId = "food",
        accountId = "wechat",
        amountFromCapture = amountFromCapture,
        fixedAmountMinor = fixed,
        noteTemplate = noteTemplate,
        delivery = LedgerDelivery.Direct,
    )

    @Test
    fun `captured amount converts to minor units`() {
        val entry = item("12.50").toLedgerEntry(spec(), idempotencyKey = "k1")
        assertNotNull(entry)
        assertEquals(1250L, entry!!.amountMinor)
        assertEquals("food", entry.categoryId)
        assertEquals("wechat", entry.accountId)
        assertEquals("k1", entry.sourceKey)
    }

    @Test
    fun `fixed amount used when capture disabled`() {
        val entry = item("ignored").toLedgerEntry(
            spec(amountFromCapture = false, fixed = 9900),
            idempotencyKey = "k2",
        )
        assertEquals(9900L, entry!!.amountMinor)
    }

    @Test
    fun `invalid amount returns null`() {
        assertNull(item("abc").toLedgerEntry(spec(), idempotencyKey = "k3"))
        assertNull(item("0").toLedgerEntry(spec(), idempotencyKey = "k4"))
        assertNull(item("-5").toLedgerEntry(spec(), idempotencyKey = "k5"))
    }

    @Test
    fun `deterministic id keeps retries idempotent`() {
        val first = item("12.50").toLedgerEntry(spec(), idempotencyKey = "same")
        val second = item("12.50").toLedgerEntry(spec(), idempotencyKey = "same")
        assertEquals(first!!.id, second!!.id)

        val other = item("12.50").toLedgerEntry(spec(), idempotencyKey = "other")
        assertTrue(first.id != other!!.id)
    }

    @Test
    fun `note template resolves placeholders and trims newlines`() {
        val entry = item("12.50", text = "微信支付\n12.50 星巴克").toLedgerEntry(
            spec(noteTemplate = "{rule} · {text}"),
            idempotencyKey = "k6",
        )
        assertEquals("微信 · 微信支付 12.50 星巴克", entry!!.note)
    }

    @Test
    fun `blank template falls back to captured value`() {
        val entry = item("12.50").toLedgerEntry(spec(noteTemplate = ""), idempotencyKey = "k7")
        assertEquals("12.50", entry!!.note)
    }

    @Test
    fun `note template resolves capture group placeholders`() {
        val entry = item("12.50", groups = listOf("12.50", "星巴克")).toLedgerEntry(
            spec(noteTemplate = "{1} @ {2}"),
            idempotencyKey = "k8",
        )
        assertEquals("12.50 @ 星巴克", entry!!.note)
    }

    @Test
    fun `amount parser strips currency symbols and separators`() {
        assertEquals(123450L, parseLedgerAmountMinor("¥1,234.50"))
        assertEquals(1200L, parseLedgerAmountMinor("￥12"))
        assertEquals(100L, parseLedgerAmountMinor("1元"))
        assertNull(parseLedgerAmountMinor(""))
    }

    @Test
    fun `prefill keeps parsed amount and blank definitions`() {
        val prefill = item("12.50", text = "微信支付 12.50 星巴克").toLedgerPrefill(
            RecognitionLedgerSpec(
                direction = LedgerDirection.INCOME,
                categoryId = "",
                accountId = "",
                noteTemplate = "{rule} · {text}",
                delivery = LedgerDelivery.Capsule,
            ),
        )
        assertEquals(1250L, prefill.amountMinor)
        assertEquals(LedgerDirection.INCOME, prefill.direction)
        assertEquals("", prefill.categoryId)
        assertEquals("", prefill.accountId)
        assertEquals("微信 · 微信支付 12.50 星巴克", prefill.note)
    }

    @Test
    fun `prefill leaves amount empty when the capture is not an amount`() {
        val prefill = item("星巴克").toLedgerPrefill(
            RecognitionLedgerSpec(
                direction = LedgerDirection.EXPENSE,
                noteTemplate = "{value}",
                delivery = LedgerDelivery.Capsule,
            ),
        )
        assertNull(prefill.amountMinor)
        assertEquals("星巴克", prefill.note)
    }
}
