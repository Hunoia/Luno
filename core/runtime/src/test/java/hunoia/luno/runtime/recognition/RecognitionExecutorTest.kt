package hunoia.luno.runtime.recognition

import hunoia.luno.config.model.recognition.LedgerDelivery
import hunoia.luno.config.model.recognition.LedgerTapAction
import hunoia.luno.config.model.recognition.RecognitionLedgerSpec
import hunoia.luno.config.model.recognition.RecognitionNotifySpec
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.core.domain.StoredAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/** 记账执行分派：胶囊 / 通知确认的「打开记一笔」必须走录入页入口，不能写库。 */
class RecognitionExecutorTest {

    private class RecordingHost : RecognitionHost {
        var call: String? = null

        override fun pickLinks(urls: List<String>) = Unit

        override fun pickApp(url: String) = Unit

        override fun openInBrowser(url: String, preferredPackage: String) = Unit

        override fun share(text: String) = Unit

        override suspend fun dispatchLink(url: String, ruleId: String): Boolean = false

        override suspend fun notifyRecognition(
            item: RecognizedItem,
            spec: RecognitionNotifySpec,
            idempotencyKey: String?,
        ): Boolean = false

        override suspend fun recordLedger(
            item: RecognizedItem,
            spec: RecognitionLedgerSpec,
            idempotencyKey: String?,
        ): Boolean {
            call = "record"
            return true
        }

        override suspend fun notifyLedgerConfirm(
            item: RecognizedItem,
            spec: RecognitionLedgerSpec,
            idempotencyKey: String?,
        ): Boolean {
            call = "confirm"
            return true
        }

        override suspend fun openLedgerEntry(
            item: RecognizedItem,
            spec: RecognitionLedgerSpec,
            idempotencyKey: String?,
        ): Boolean {
            call = "open"
            return true
        }

        override fun scope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    }

    private fun item(
        delivery: LedgerDelivery,
        tapAction: LedgerTapAction,
    ) = RecognizedItem(
        ruleId = "rule",
        ruleName = "rule",
        value = "12.50",
        urls = emptyList(),
        output = RecognitionOutput.Ledger(
            RecognitionLedgerSpec(
                delivery = delivery,
                tapAction = tapAction,
                categoryId = "food",
                accountId = "cash",
            ),
        ),
    )

    private fun execute(item: RecognizedItem): String? {
        val host = RecordingHost()
        runBlocking {
            RecognitionExecutor(host).execute(item, RecognitionSettings(), label = null)
        }
        return host.call
    }

    @Test
    fun `capsule open entry goes to the entry page`() {
        assertEquals("open", execute(item(LedgerDelivery.Capsule, LedgerTapAction.OpenEntry)))
    }

    @Test
    fun `capsule write still records directly`() {
        assertEquals("record", execute(item(LedgerDelivery.Capsule, LedgerTapAction.Write)))
    }

    @Test
    fun `notification open entry stays a confirm notification`() {
        assertEquals("confirm", execute(item(LedgerDelivery.NotifyConfirm, LedgerTapAction.OpenEntry)))
    }

    @Test
    fun `direct always records`() {
        assertEquals("record", execute(item(LedgerDelivery.Direct, LedgerTapAction.OpenEntry)))
    }

    @Test
    fun `action params replace capture group placeholders`() {
        val recognized = RecognizedItem(
            ruleId = "rule",
            ruleName = "取件码",
            value = "98911448",
            urls = emptyList(),
            output = RecognitionOutput.Builtin(hunoia.luno.config.model.recognition.RecognitionBuiltin.Copy),
            groups = listOf("98911448", "2"),
        )
        val filled = StoredAction.of(
            "noop",
            "text" to "取件码 {1} / {2}号柜 / {value} / {3}",
        ).fillRecognition(recognized)

        assertEquals(
            "取件码 98911448 / 2号柜 / 98911448 / {3}",
            filled.params["text"]!!.jsonPrimitive.content,
        )
    }
}
