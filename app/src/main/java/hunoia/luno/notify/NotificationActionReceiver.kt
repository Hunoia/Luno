package hunoia.luno.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.capability.notify.NotificationActionIntents

/**
 * 通知按钮的统一执行入口（`:capability:notify` 按 [NotificationActionIntents.RECEIVER_CLASS]
 * 显式投递，清单里不导出）。
 *
 * - `Dismiss`：撤掉这条通知（`LunoNotifier.cancel` 会顺手取消进度移除排程）；
 * - `Collapse`：空操作 —— SystemUI 按 `clickWithCollapse` 自己收岛，这里只提供一个合法
 *   PendingIntent 的落点。
 *
 * 业务动作（打卡 / 推迟）仍走调用方自己的接收器，不经过这里。
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationActionIntents.ACTION_DISMISS) return
        val notificationId = intent.getIntExtra(NotificationActionIntents.EXTRA_NOTIFICATION_ID, -1)
        if (notificationId >= 0) LunoNotifier.get(context).cancel(notificationId)
    }
}
