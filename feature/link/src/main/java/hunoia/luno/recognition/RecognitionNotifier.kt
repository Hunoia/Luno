package hunoia.luno.recognition

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.RecognitionNotifySpec
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.IslandActionSpec
import hunoia.luno.core.domain.IslandIntentKind
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.link.R
import hunoia.luno.runtime.recognition.LinkUrls
import hunoia.luno.runtime.recognition.RecognizedItem
import hunoia.luno.runtime.recognition.resolveRecognitionTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 识别结果的「通知」输出。
 *
 * 呈现机制（模式、岛细节、通道、图标、回退链）统一走 `:capability:notify` 的 [LunoNotifier]；
 * 本类只保留识别语义：
 * - 每规则模板（`{value}` `{rule}` `{host}`）先解析成直给文案，per-kind 模板再在其上兜底；
 * - 每规则呈现档覆盖（[RecognitionNotifySpec.mode]）；
 * - 一次性凭证：通知栏可划掉，岛仍是 ongoing（否则 HyperOS 不给展开），带「完成」按钮。
 *
 * 通道归属识别模块（用户能单独静音），图标走类型设置（不跟规则走 —— 规则的图标只用于
 * 直执行提示）。
 */
internal object RecognitionNotifier {

    /** 识别器专用通道；与待办 / 习惯分开，用户能单独静音。 */
    const val CHANNEL_ID = "recognition"

    private const val CHANNEL_NAME = "识别提醒"

    /** 点「完成」的广播。 */
    const val ACTION_DISMISS = "hunoia.luno.action.RECOGNITION_NOTIFY_DISMISS"

    private val notifier: LunoNotifier by lazy { LunoNotifier.get(hunoia.luno.core.AppContext.get()) }

    /** 通知 id 由规则 id + 值的哈希派生：同一条规则抓到同一个值不会堆两条通知。 */
    private fun notificationId(item: RecognizedItem): Int = ("${item.ruleId}:${item.value}").hashCode() and 0x7FFFFFFF

    suspend fun post(
        context: Context,
        item: RecognizedItem,
        spec: RecognitionNotifySpec,
        idempotencyKey: String?,
    ): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val id = notificationId(item)
        val ruleName = item.ruleName.ifBlank { item.ruleId }
        val host = item.urls.firstOrNull()?.let(LinkUrls::hostOf).orEmpty()
        val title = resolveRecognitionTemplate(spec.title, item).ifBlank {
            item.ruleName.ifBlank { item.value }
        }
        val text = resolveRecognitionTemplate(spec.text, item).ifBlank { item.value }
        val capsule = resolveRecognitionTemplate(spec.capsuleText, item)
        val doneUri = dismissIntentUri(app, id)
        val notification =
            NotificationSpec(
                kind = NotificationKind.RECOGNITION,
                channel = NotificationChannelSpec(
                    id = CHANNEL_ID,
                    name = CHANNEL_NAME,
                    description = "识别器命中规则时发通知",
                ),
                notificationId = id,
                content = NotificationContent(
                    title = title,
                    text = text,
                    capsuleText = capsule,
                    placeholders = mapOf(
                        "value" to item.value,
                        "rule" to ruleName,
                        "host" to host,
                    ),
                ),
                ongoing = false,
                islandOngoing = true,
                autoCancel = true,
                modeOverride = spec.mode,
                category = NotificationCategory.STATUS,
                actions = if (doneUri != null) {
                    listOf(
                        IslandActionSpec(
                            key = "done",
                            title = app.getString(R.string.recognition_notify_done),
                            intentUri = doneUri,
                            intentKind = IslandIntentKind.BROADCAST,
                            collapseOnClick = true,
                        ),
                    )
                } else {
                    emptyList()
                },
            )
        val result = notifier.post(notification)
        LunoLog.i(LOG_TAG, "recognition notify: id=$id result=$result override=${spec.mode} key=$idempotencyKey")
        result.delivered
    }

    private fun dismissIntent(app: Context, id: Int): Intent = Intent(app, RecognitionNotifyReceiver::class.java).apply {
        action = ACTION_DISMISS
        putExtra(EXTRA_NOTIFICATION_ID, id)
    }

    private fun dismissIntentUri(app: Context, id: Int): String? = runCatching { dismissIntent(app, id).toUri(Intent.URI_INTENT_SCHEME) }.getOrNull()

    const val EXTRA_NOTIFICATION_ID = "hunoia.luno.extra.RECOGNITION_NOTIFICATION_ID"
}

/** 「完成」按钮的接收器：撤通知。 */
class RecognitionNotifyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RecognitionNotifier.ACTION_DISMISS) return
        val id = intent.getIntExtra(RecognitionNotifier.EXTRA_NOTIFICATION_ID, -1)
        if (id < 0) return
        runCatching {
            LunoNotifier.get(context.applicationContext).cancel(id)
        }
    }
}
