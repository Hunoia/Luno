package hunoia.luno.config.model.recognition

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 记账规则有效性：写入路径要求金额 / 分类 / 账户齐备，打开录入路径可以留空。 */
class RecognitionLedgerSpecTest {

    private fun spec(
        delivery: LedgerDelivery = LedgerDelivery.Capsule,
        tapAction: LedgerTapAction = LedgerTapAction.Write,
        categoryId: String = "",
        accountId: String = "",
        amountFromCapture: Boolean = true,
        fixedAmountMinor: Long = 0,
    ) = RecognitionLedgerSpec(
        delivery = delivery,
        tapAction = tapAction,
        categoryId = categoryId,
        accountId = accountId,
        amountFromCapture = amountFromCapture,
        fixedAmountMinor = fixedAmountMinor,
    )

    @Test
    fun `write paths require amount category and account`() {
        assertFalse(spec(delivery = LedgerDelivery.Direct).isValid)
        assertFalse(spec(delivery = LedgerDelivery.Capsule).isValid)
        assertFalse(spec(delivery = LedgerDelivery.NotifyConfirm).isValid)

        assertTrue(
            spec(
                delivery = LedgerDelivery.Direct,
                categoryId = "food",
                accountId = "cash",
            ).isValid,
        )
        assertTrue(
            spec(
                delivery = LedgerDelivery.Direct,
                categoryId = "food",
                accountId = "cash",
                amountFromCapture = false,
                fixedAmountMinor = 100,
            ).isValid,
        )
    }

    @Test
    fun `open entry paths need no amount category or account`() {
        val capsule = spec(delivery = LedgerDelivery.Capsule, tapAction = LedgerTapAction.OpenEntry)
        val confirm = spec(delivery = LedgerDelivery.NotifyConfirm, tapAction = LedgerTapAction.OpenEntry)

        assertTrue(capsule.isValid)
        assertTrue(confirm.isValid)
        assertFalse(capsule.writesEntry)
        assertFalse(confirm.writesEntry)
    }

    @Test
    fun `direct ignores tap action and always writes`() {
        val direct = spec(
            delivery = LedgerDelivery.Direct,
            tapAction = LedgerTapAction.OpenEntry,
            categoryId = "food",
            accountId = "cash",
        )
        assertTrue(direct.writesEntry)
        assertTrue(direct.isValid)
    }
}
