package hunoia.luno.records.reminder

import android.content.Context
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.capability.notify.ProgressNotificationDismisser
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.IslandCapability
import hunoia.luno.core.domain.NotificationPostResult
import hunoia.luno.core.domain.NotificationSpec

/**
 * 记录提醒（Entry / Todo）共用通知口。
 *
 * 各域 Notifier 只保留业务语义（文案 / 动作 / 点击目标 / 分享 / 占位），LunoNotifier 的
 * 取用、旧「点击后自动移除」计时清理与投递都收口在这里，避免两份实现分叉。
 */
internal object ReminderNotifications {

    val notifier: LunoNotifier by lazy { LunoNotifier.get(AppContext.get()) }

    /**
     * 发布一条提醒：先撤掉上一次「点击后自动移除」计时，否则旧计时到点会把刚发的新提醒误删。
     */
    suspend fun post(context: Context, notificationId: Int, spec: NotificationSpec): NotificationPostResult {
        ProgressNotificationDismisser.cancel(context, notificationId)
        return notifier.post(spec)
    }

    fun isActive(notificationId: Int): Boolean = notifier.isActive(notificationId)

    fun cancel(context: Context, notificationId: Int) {
        ProgressNotificationDismisser.cancel(context, notificationId)
        notifier.cancel(notificationId)
    }

    suspend fun ensureReminderChannel() = notifier.ensureChannel(NotificationKind.REMINDER)

    suspend fun probeIslandCapability(): IslandCapability = notifier.probeIslandCapability()

    suspend fun warmupReminderIsland() {
        notifier.warmupIsland(notifier.channelId(NotificationKind.REMINDER))
    }

    suspend fun resyncGroups() = notifier.resyncGroups()
}
