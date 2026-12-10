package hunoia.luno.recognition

import android.content.Context
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.recognition.LedgerTapAction
import hunoia.luno.config.model.recognition.RecognitionLedgerSpec
import hunoia.luno.config.model.recognition.RecognitionNotifySpec
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.config.model.records.LedgerWritePorts
import hunoia.luno.config.model.records.LedgerWriteResult
import hunoia.luno.link.Links
import hunoia.luno.runtime.recognition.RecognitionExecutor
import hunoia.luno.runtime.recognition.RecognitionHost
import hunoia.luno.runtime.recognition.RecognizedItem
import hunoia.luno.runtime.recognition.toLedgerEntry
import hunoia.luno.runtime.recognition.toLedgerPrefill
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 识别器宿主的唯一实现（`:app`）：跳页、选应用、单链接分发都收敛在这里。
 *
 * 识屏浮层（`:service` 进程的 gesture 模块）与结果胶囊（floatball 模块）都用它，
 * 因此两边的「打开链接」行为不可能出现两种写法。
 */
class AppRecognitionHost(private val context: Context) : RecognitionHost {

    override fun pickLinks(urls: List<String>) = Links.pickLinks(urls)

    override fun pickApp(url: String) = Links.pickApp(context, url)

    override fun openInBrowser(url: String, preferredPackage: String) = Links.openInBrowser(context, url, preferredPackage)

    override fun share(text: String) = Links.share(context, text)

    override suspend fun dispatchLink(url: String, ruleId: String): Boolean {
        val settings = currentSettings()
        val rule = settings.rules.firstOrNull { it.id == ruleId } ?: return false
        return Links.dispatchMatched(context, url, rule, settings)
    }

    /** 每次都读最新快照：规则改了，长驻浮层不必重启服务也能生效。 */
    private suspend fun currentSettings(): RecognitionSettings = runCatching { ConfigProvider.getActionSettings().recognition }
        .getOrDefault(RecognitionSettings())

    /** 「通知」：通道 / 完成按钮都归 [RecognitionNotifier]。 */
    override suspend fun notifyRecognition(
        item: RecognizedItem,
        spec: RecognitionNotifySpec,
        idempotencyKey: String?,
    ): Boolean = RecognitionNotifier.post(context, item, spec, idempotencyKey)

    /** 记账：解析条目 → 经 [LedgerWritePorts] 写主进程 Room；失败发重试通知。 */
    override suspend fun recordLedger(
        item: RecognizedItem,
        spec: RecognitionLedgerSpec,
        idempotencyKey: String?,
    ): Boolean {
        val entry = item.toLedgerEntry(spec, idempotencyKey)
        if (entry == null) {
            LedgerNotifier.postFailure(context, null, context.getString(hunoia.luno.link.R.string.ledger_notify_amount_invalid))
            return false
        }
        return when (val result = LedgerWritePorts.current.record(entry, idempotencyKey)) {
            is LedgerWriteResult.Success -> {
                if (spec.notifyOnWrite) LedgerNotifier.postRecorded(context, entry, spec)
                true
            }

            is LedgerWriteResult.Failure -> {
                LedgerNotifier.postFailure(context, entry, ledgerFailureText(context, result.reason))
                false
            }
        }
    }

    /** 记账「通知确认」：只发确认通知，用户点确认后由主进程接收器写入；选打开录入时确认按钮改为拉起录入页。 */
    override suspend fun notifyLedgerConfirm(
        item: RecognizedItem,
        spec: RecognitionLedgerSpec,
        idempotencyKey: String?,
    ): Boolean {
        if (spec.tapAction == LedgerTapAction.OpenEntry) {
            return LedgerNotifier.postConfirmOpenEntry(context, item.toLedgerPrefill(spec), spec)
        }
        val entry = item.toLedgerEntry(spec, idempotencyKey)
        if (entry == null) {
            LedgerNotifier.postFailure(context, null, context.getString(hunoia.luno.link.R.string.ledger_notify_amount_invalid))
            return false
        }
        return LedgerNotifier.postConfirm(context, entry, spec)
    }

    /** 记账「打开记一笔」：胶囊点击后拉起主进程录入页，金额 / 分类 / 账户缺省也可。 */
    override suspend fun openLedgerEntry(
        item: RecognizedItem,
        spec: RecognitionLedgerSpec,
        idempotencyKey: String?,
    ): Boolean = LedgerNotifier.openEntry(context, item.toLedgerPrefill(spec))

    /** 进程级作用域：延迟清空剪贴板这类小事不该阻塞任何调用方。 */
    override fun scope(): CoroutineScope = processScope

    /** 执行口：与 [AppRecognitionHost] 配对的唯一实例入口。 */
    fun executor(): RecognitionExecutor = RecognitionExecutor(this)

    private companion object {
        /** 宿主生命周期与应用同长；只是「N 秒后清剪贴板」这种一次性任务的宿主。 */
        val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
