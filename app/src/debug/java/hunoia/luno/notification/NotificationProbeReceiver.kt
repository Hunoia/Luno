package hunoia.luno.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.DefaultNotificationPresenter
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.ToastPresentation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * debug-only：adb 直接触发通知探针，免去每次点屏。
 *
 * ```
 * adb shell am broadcast -n hunoia.luno.debug/hunoia.luno.notification.NotificationProbeReceiver \
 *     -a hunoia.luno.debug.NOTIFICATION_PROBE --es variant island_left_icon_text
 * ```
 *
 * 岛 / 胶囊需要应用在后台才会建，广播前先按 Home。支持的值：
 * - `variant`：`NotificationProbeSender.variants` 里的 id（`default` / `left_icon_text` …）
 * - `standard` / `live`：标准 / 实时门面路径
 * - `clear`：清理所有 `luno_probe_*` 通道并撤掉探针岛
 *
 * 岛动作按钮的点击也回到这里（只记日志；不重投，避免探针进程替业务做决定）。
 */
class NotificationProbeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CLICK) {
            val index = intent.getIntExtra(EXTRA_ACTION_INDEX, -1)
            NotificationProbeLog.add("岛动作点击 #$index")
            return
        }

        val variant = intent.getStringExtra(EXTRA_VARIANT)?.trim().orEmpty()
        val rawJson = intent.getStringExtra(EXTRA_RAW)
        if (variant.isEmpty()) {
            NotificationProbeLog.add("探针广播缺少 variant；可用：${NotificationProbeSender.variants.joinToString { it.id }}")
            return
        }

        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (variant) {
                    "clear" -> NotificationProbeSender.clearChannels(app)

                    "standard" -> NotificationProbeSender.sendStandard(
                        app,
                        NotificationProbeSender.StandardOptions(
                            mode = NotificationMode.STANDARD,
                            importance = NotificationChannelImportance.HIGH,
                        ),
                        LunoNotifier.get(app),
                    )

                    "live" -> NotificationProbeSender.sendStandard(
                        app,
                        NotificationProbeSender.StandardOptions(
                            mode = NotificationMode.LIVE,
                            importance = NotificationChannelImportance.HIGH,
                        ),
                        LunoNotifier.get(app),
                    )

                    "standard_full" -> NotificationProbeSender.sendStandard(
                        app,
                        NotificationProbeSender.StandardOptions(
                            mode = NotificationMode.STANDARD,
                            importance = NotificationChannelImportance.HIGH,
                            longText = true,
                            progress = true,
                            actions = 2,
                        ),
                        LunoNotifier.get(app),
                    )

                    "live_full" -> NotificationProbeSender.sendStandard(
                        app,
                        NotificationProbeSender.StandardOptions(
                            mode = NotificationMode.LIVE,
                            importance = NotificationChannelImportance.HIGH,
                            longText = true,
                            progress = true,
                            actions = 2,
                        ),
                        LunoNotifier.get(app),
                    )

                    "toast_toast" -> NotificationProbeSender.sendToast(app, ToastPresentation.TOAST)

                    "toast_standard" -> NotificationProbeSender.sendToast(app, ToastPresentation.STANDARD)

                    "toast_live" -> NotificationProbeSender.sendToast(app, ToastPresentation.LIVE)

                    "toast_island" -> NotificationProbeSender.sendToast(app, ToastPresentation.ISLAND)

                    "toast_capsule" -> NotificationProbeSender.sendToast(app, ToastPresentation.CAPSULE)

                    "toast_island_expanded" -> NotificationProbeSender.sendToastIslandExpanded(
                        app,
                        LunoNotifier.get(app),
                    )

                    "raw" -> NotificationProbeSender.sendRawIsland(
                        app,
                        rawJson ?: NotificationProbeSender.rawSample,
                    )

                    "raw_official" -> NotificationProbeSender.sendRawIsland(
                        app,
                        NotificationProbeSender.rawOfficialSample,
                    )

                    else -> {
                        val probe = NotificationProbeSender.findVariant(variant)
                        if (probe == null) {
                            NotificationProbeLog.add(
                                "未知 variant=$variant；可用：${NotificationProbeSender.variants.joinToString { it.id }}",
                            )
                        } else {
                            NotificationProbeSender.sendIsland(
                                app,
                                probe.options,
                                DefaultNotificationPresenter(app),
                            )
                        }
                    }
                }
            } catch (error: Throwable) {
                NotificationProbeLog.add("探针广播失败：${error.message ?: error.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PROBE = "hunoia.luno.debug.NOTIFICATION_PROBE"
        const val ACTION_CLICK = "hunoia.luno.debug.NOTIFICATION_PROBE_CLICK"
        const val EXTRA_VARIANT = "variant"
        const val EXTRA_ACTION_INDEX = "action_index"
        const val EXTRA_RAW = "raw"
    }
}
