package hunoia.luno.records.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerAmountInputTest {

    private fun type(vararg keys: LedgerAmountKey): String {
        var draft = LedgerEntryDraft()
        keys.forEach { draft = draft.press(it) }
        return draft.amountText
    }

    @Test
    fun `digits accumulate`() {
        assertEquals("12", type(LedgerAmountKey.D1, LedgerAmountKey.D2))
    }

    @Test
    fun `leading zeros collapse`() {
        assertEquals("0", type(LedgerAmountKey.D0))
        assertEquals("5", type(LedgerAmountKey.D0, LedgerAmountKey.D5))
    }

    @Test
    fun `dot accepts at most one and two decimals`() {
        assertEquals("12.3", type(LedgerAmountKey.D1, LedgerAmountKey.D2, LedgerAmountKey.Dot, LedgerAmountKey.D3))
        // 第二个小数点被忽略
        assertEquals(
            "12.3",
            type(LedgerAmountKey.D1, LedgerAmountKey.D2, LedgerAmountKey.Dot, LedgerAmountKey.D3, LedgerAmountKey.Dot),
        )
        // 第三位小数被忽略
        assertEquals(
            "12.34",
            type(
                LedgerAmountKey.D1,
                LedgerAmountKey.D2,
                LedgerAmountKey.Dot,
                LedgerAmountKey.D3,
                LedgerAmountKey.D4,
                LedgerAmountKey.D5,
            ),
        )
    }

    @Test
    fun `dot on empty starts with zero`() {
        assertEquals("0.", type(LedgerAmountKey.Dot))
    }

    @Test
    fun `integer part capped at nine digits`() {
        var draft = LedgerEntryDraft()
        repeat(12) { draft = draft.press(LedgerAmountKey.D9) }
        assertEquals("999999999", draft.amountText)
    }

    @Test
    fun `backspace and clear`() {
        var draft = LedgerEntryDraft()
        draft = draft.press(LedgerAmountKey.D1).press(LedgerAmountKey.D2).press(LedgerAmountKey.Backspace)
        assertEquals("1", draft.amountText)
        draft = draft.press(LedgerAmountKey.Clear)
        assertEquals("", draft.amountText)
    }

    @Test
    fun `parse amount to minor units`() {
        assertEquals(123456L, parseAmountMinor("1234.56"))
        assertEquals(1200L, parseAmountMinor("12"))
        assertEquals(50L, parseAmountMinor("0.5"))
        assertNull(parseAmountMinor(""))
        assertNull(parseAmountMinor("."))
        assertNull(parseAmountMinor("0"))
        assertNull(parseAmountMinor("-1"))
        assertNull(parseAmountMinor("abc"))
    }

    @Test
    fun `draft builds entry with transfer fields`() {
        val draft = LedgerEntryDraft(
            kind = hunoia.luno.config.model.records.LedgerEntryKind.TRANSFER,
            amountText = "100",
            categoryId = "ignored",
            accountId = "cash",
            transferAccountId = "bank",
        )
        val entry = draft.buildEntry(id = "e1", createdAtMillis = 1L)
        assertEquals(hunoia.luno.config.model.records.LedgerEntryKind.TRANSFER, entry.kind)
        assertEquals(10_000L, entry.amountMinor)
        assertEquals("", entry.categoryId)
        assertEquals("bank", entry.transferAccountId)
    }

    @Test
    fun `switch direction clears category`() {
        val draft = LedgerEntryDraft(categoryId = "food")
        val switched = draft.switchDirection(hunoia.luno.config.model.records.LedgerDirection.INCOME)
        assertEquals("", switched.categoryId)
        assertEquals(hunoia.luno.config.model.records.LedgerDirection.INCOME, switched.direction)
    }

    @Test
    fun `plus and minus keys build expression and replace operator`() {
        assertEquals("12+3", type(LedgerAmountKey.D1, LedgerAmountKey.D2, LedgerAmountKey.Plus, LedgerAmountKey.D3))
        assertEquals("12-3", type(LedgerAmountKey.D1, LedgerAmountKey.D2, LedgerAmountKey.Minus, LedgerAmountKey.D3))
        // 连续运算符只保留最后一个
        assertEquals(
            "12-3",
            type(LedgerAmountKey.D1, LedgerAmountKey.D2, LedgerAmountKey.Plus, LedgerAmountKey.Minus, LedgerAmountKey.D3),
        )
    }

    @Test
    fun `expression evaluates plus and minus`() {
        assertEquals(1470L, evaluateAmountMinor("12.5+3.2-1"))
        assertEquals(1000L, evaluateAmountMinor("10"))
        assertEquals(500L, evaluateAmountMinor("12-7"))
    }

    @Test
    fun `expression rejects incomplete and nonpositive`() {
        assertNull(evaluateAmountMinor("12+"))
        assertNull(evaluateAmountMinor("+12"))
        assertNull(evaluateAmountMinor("5-5"))
        assertNull(evaluateAmountMinor("5-8"))
        assertNull(evaluateAmountMinor(""))
    }

    @Test
    fun `draft amount uses expression`() {
        assertEquals(1500L, LedgerEntryDraft(amountText = "10+5").amountMinor())
        assertEquals(true, LedgerEntryDraft(amountText = "10+5").hasExpression())
        assertEquals(false, LedgerEntryDraft(amountText = "10").hasExpression())
    }

    @Test
    fun `amount display keeps raw input and never falls back to zero`() {
        // 纯输入显示原文，退格到小数 / 空输入都不回落 0.00。
        assertEquals("12", amountDisplayText("12"))
        assertEquals("12.3", amountDisplayText("12.3"))
        assertEquals("12.", amountDisplayText("12."))
        assertEquals("0.00", amountDisplayText(""))
        // 表达式完成后显示结果，未完成显示原文。
        assertEquals("15.00", amountDisplayText("10+5"))
        assertEquals("12+", amountDisplayText("12+"))
    }
}
