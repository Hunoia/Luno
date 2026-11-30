package hunoia.luno.capability.notify

import android.content.Context
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.IslandCapability
import hunoia.luno.core.domain.IslandNotificationSpec
import hunoia.luno.core.domain.IslandPublishResult

/**
 * debug-only：直接投递任意 `param_v2` JSON，用来验证 HyperOS 的焦点通知组件
 * （`baseInfo` / `iconTextInfo` / `bigIslandArea.textInfo` / `imageTextInfoLeft/Right` /
 * `progressTextInfo` / `fixedWidthDigitInfo` / `coverInfo` …）哪些真的渲染。
 *
 * 复用生产发布器的 XMSF 绕过 + 校验窗口，不复制事务；channel 由调用方先建好。
 * `miui.focus.pics` 只提供 [IslandPublisher.KEY_LOGO]，原始 JSON 里引用图片请用这个 key。
 *
 * ```
 * val result = IslandRawProbe.publish(context, rawParamV2Json)
 * ```
 */
object IslandRawProbe {

    private const val LOG_TAG = "IslandRawProbe"
    private const val VALIDATION_WINDOW_MS = 220L

    suspend fun publish(
        context: Context,
        rawParamV2: String,
        title: String = "Raw 探针",
        text: String = "Raw 探针正文",
        ticker: String = "Raw",
        autoExpand: Boolean = true,
        showInShade: Boolean = true,
        ongoing: Boolean = true,
    ): IslandPublishResult {
        val app = context.applicationContext
        val probe = IslandProbe(app)
        if (probe.capability != IslandCapability.READY) {
            return IslandPublishResult.Unsupported("island capability=${probe.capability}")
        }
        val spec = IslandNotificationSpec(
            channelId = CHANNEL_ID,
            notificationId = NOTIFICATION_ID,
            title = title,
            text = text,
            capsuleText = ticker,
            autoExpand = autoExpand,
            expandedSeconds = 5,
            showInShade = showInShade,
            ongoing = ongoing,
        )
        return try {
            val publisher = IslandPublisher(app, XmsfGate(probe), VALIDATION_WINDOW_MS)
            when (publisher.postWithValidationRaw(spec, rawParamV2)) {
                IslandPublisher.Result.Posted -> {
                    LunoLog.i(LOG_TAG, "raw island posted")
                    IslandPublishResult.Posted
                }

                IslandPublisher.Result.Rejected -> {
                    LunoLog.w(LOG_TAG, "raw island rejected")
                    IslandPublishResult.Rejected
                }

                IslandPublisher.Result.BypassUnavailable -> {
                    LunoLog.w(LOG_TAG, "raw island bypass unavailable")
                    IslandPublishResult.Unsupported("xmsf bypass unavailable")
                }
            }
        } catch (error: Throwable) {
            LunoLog.e(LOG_TAG, "raw island failed", error)
            IslandPublishResult.Failed(error.message ?: error.javaClass.simpleName)
        }
    }

    /** 原始 JSON 里的图片 key（与发布器 `miui.focus.pics` 保持一致）。 */
    const val PIC_KEY = IslandPublisher.KEY_LOGO

    /** 保留给调用方建通道 / 撤通知用。 */
    const val CHANNEL_ID = "luno_probe_raw"
    const val NOTIFICATION_ID = 8804
}
