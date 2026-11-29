package hunoia.luno.gridpanel.reminder.trend

import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.TREND_REMINDER_CHANNEL_ID
import hunoia.luno.config.model.TrendMetric
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.core.domain.NotificationVisibility
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.TrendExtras

/**
 * 趋势提醒通知：默认轻量标准通知，不常驻、不推迟。
 *
 * 呈现方式跟随通用通知设置（[NotificationKind.TREND]），用户可以把它改成实时 / 岛；
 * 机制走 [LunoNotifier] 的统一门面。默认重要级 DEFAULT，避免打断当前操作。
 * 点击直接进该指标详情并弹出快速记录，减少一次点击。
 */
object TrendReminderNotifier {

    private const val CHANNEL_ID = TREND_REMINDER_CHANNEL_ID

    private val notifier: LunoNotifier by lazy { LunoNotifier.get(hunoia.luno.core.AppContext.get()) }

    suspend fun show(context: Context, metric: TrendMetric): Boolean {
        val app = context.applicationContext
        val title = app.getString(R.string.trend_reminder_title, metric.name)
        val body = app.getString(R.string.trend_reminder_text, metric.name)
        val spec =
            NotificationSpec(
                kind = NotificationKind.TREND,
                channel = NotificationChannelSpec(
                    id = CHANNEL_ID,
                    name = app.getString(R.string.trend_reminder_channel),
                    description = app.getString(R.string.trend_reminder_channel_desc),
                ),
                notificationId = TrendReminderScheduler.notificationId(metric.id),
                content = NotificationContent(
                    title = title,
                    text = body,
                    capsuleText = metric.name,
                    placeholders = mapOf("metric" to metric.name),
                ),
                ongoing = false,
                autoCancel = true,
                contentIntentUri = openDetailUri(app, metric.id),
                category = NotificationCategory.REMINDER,
                // 指标名属于个人记录，锁屏上不展示完整内容。
                visibility = NotificationVisibility.PRIVATE,
            )
        val result = notifier.post(spec)
        LunoLog.i(LOG_TAG, "trend reminder posted: metric=${metric.id} result=$result")
        return result.delivered
    }

    fun cancel(context: Context, metricId: String) {
        notifier.cancel(TrendReminderScheduler.notificationId(metricId))
    }

    private fun openDetailUri(app: Context, metricId: String): String? = runCatching {
        TrendExtras.openDetailIntent(app, metricId, openRecord = true).toUri(Intent.URI_INTENT_SCHEME)
    }.getOrNull()
}
