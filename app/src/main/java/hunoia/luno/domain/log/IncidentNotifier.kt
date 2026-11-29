package hunoia.luno.domain.log

import android.content.Context
import android.content.Intent
import hunoia.luno.R
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.core.Incident
import hunoia.luno.core.IncidentLog
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.core.domain.NotificationVisibility
import hunoia.luno.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 故障通知：把 [IncidentLog] 记录到的崩溃 / ANR / ERROR 汇总成一条系统通知。
 *
 * 只保留一个通知 ID：新故障更新同一条通知，避免错误循环把通知栏刷爆；
 * 去重与限频在 [IncidentLog] 内完成。呈现机制走 [LunoNotifier] 的统一门面
 * （[NotificationKind.INCIDENT]），文案模板不对用户开放 —— 诊断通知不该被改写。
 * 通知开关关闭或无权限时静默降级，记录照常。
 */
object IncidentNotifier {
    /** 点击通知打开运行日志页并展开故障记录。 */
    const val EXTRA_OPEN_INCIDENTS = "hunoia.luno.extra.OPEN_INCIDENTS"

    private const val CHANNEL_ID = "runtime_incidents"
    private const val NOTIFICATION_ID = 0x4C554E4F

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun install(context: Context) {
        val app = context.applicationContext
        IncidentLog.notifier = { incident -> post(app, incident) }
    }

    private fun post(
        context: Context,
        incident: Incident,
    ) {
        scope.launch {
            runCatching {
                val title = context.getString(R.string.incident_notification_title)
                val summary =
                    context.getString(
                        R.string.incident_notification_text,
                        incident.tag.ifBlank { incident.kind.name },
                        incident.message
                            .lineSequence()
                            .firstOrNull()
                            .orEmpty()
                            .take(160),
                    )
                val bigText =
                    buildString {
                        appendLine(summary)
                        appendLine()
                        appendLine("kind=${incident.kind.name} process=${incident.process} thread=${incident.thread}")
                        if (incident.stackTrace.isNotBlank()) {
                            appendLine(
                                incident.stackTrace
                                    .lineSequence()
                                    .take(20)
                                    .joinToString("\n"),
                            )
                        }
                        append(context.getString(R.string.incident_notification_tap_hint))
                    }
                val intent =
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(EXTRA_OPEN_INCIDENTS, true)
                    }
                val spec =
                    NotificationSpec(
                        kind = NotificationKind.INCIDENT,
                        channel = NotificationChannelSpec(
                            id = CHANNEL_ID,
                            name = context.getString(R.string.incident_notification_channel),
                            description = context.getString(R.string.incident_notification_channel_desc),
                            showBadge = true,
                        ),
                        notificationId = NOTIFICATION_ID,
                        content = NotificationContent(
                            title = title,
                            text = summary,
                            bigText = bigText,
                            capsuleText = title,
                        ),
                        ongoing = false,
                        autoCancel = true,
                        contentIntentUri = runCatching {
                            intent.toUri(Intent.URI_INTENT_SCHEME)
                        }.getOrNull(),
                        category = NotificationCategory.ERROR,
                        // 堆栈属于敏感信息：锁屏上不给看细节。
                        visibility = NotificationVisibility.PRIVATE,
                    )
                LunoNotifier.get(context).post(spec)
            }
        }
    }
}
