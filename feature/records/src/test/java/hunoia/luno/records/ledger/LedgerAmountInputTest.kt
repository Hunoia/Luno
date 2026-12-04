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
        // 空态按 00 仍是一位 0，之后续写不再出现「005」。
        assertEquals("0", type(LedgerAmountKey.DoubleZero))
        assertEquals("5", type(LedgerAmountKey.DoubleZero, LedgerAmountKey.D5))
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
    fun `double zero appends two digits and respects decimals`() {
        assertEquals("500", type(LedgerAmountKey.D5, LedgerAmountKey.DoubleZero))
        assertEquals(
            "5.00",
            type(LedgerAmountKey.D5, LedgerAmountKey.Dot, LedgerAmountKey.DoubleZero),
        )
        // 已有一位小数时 00 只补到两位
        assertEquals(
            "5.10",
            type(LedgerAmountKey.D5, LedgerAmountKey.Dot, LedgerAmountKey.D1, LedgerAmountKey.DoubleZero),
        )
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
}
