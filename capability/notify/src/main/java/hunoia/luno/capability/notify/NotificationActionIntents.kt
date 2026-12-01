package hunoia.luno.capability.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget

/**
 * 通知按钮的统一 Intent 编码：调用方只声明 [NotificationActionTarget]，PendingIntent
 * 一律在这里构建（岛与通知栏共用）。
 *
 * `Broadcast` / `Activity` 直接用调用方的 intent URI；`Dismiss` / `Collapse` 编码成显式
 * 广播，投给 `:app` 的 `NotificationActionReceiver`（类名即 [RECEIVER_CLASS]，接收器在
 * `:app` 清单里注册且不导出）。预设动作只做通知本地动作，不携带动作库 / extras，所以发出
 * 的通知不会被后续编辑改变。
 */
object NotificationActionIntents {
    /** 接收器全限定名；`:app` 必须在该类名下注册一个不导出的 receiver。 */
    const val RECEIVER_CLASS = "hunoia.luno.notify.NotificationActionReceiver"

    /** 只关闭通知。 */
    const val ACTION_DISMISS = "hunoia.luno.notify.action.DISMISS"

    /**
     * 只收起岛（空操作）：实际收岛由 SystemUI 按 `clickWithCollapse` 完成，这里只提供一个
     * 合法、可点的 PendingIntent。
     */
    const val ACTION_COLLAPSE = "hunoia.luno.notify.action.COLLAPSE"

    const val EXTRA_NOTIFICATION_ID = "hunoia.luno.extra.notification_id"

    /**
     * 构建按钮的 PendingIntent；URI 解析失败返回 null（该按钮不投递，不拖垮整条通知）。
     *
     * requestCode 用 `notificationId * 10 + index`：两个按钮不能共用同一个 requestCode，
     * 否则 `FLAG_UPDATE_CURRENT` 会让后建的把前一个的 extras 覆盖掉。通知 id 是调用方的
     * hashCode 派生值，这里溢出会绕回，理论上可能与另一条通知撞码；撞码只影响该按钮的
     * extras（`Intent.filterEquals` 不比 extras），概率极低且没有更好的编码空间。
     */
    fun pendingIntent(
        context: Context,
        notificationId: Int,
        index: Int,
        action: NotificationActionSpec,
    ): PendingIntent? = runCatching {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val requestCode = notificationId * 10 + index
        when (val target = action.target) {
            is NotificationActionTarget.Broadcast ->
                PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    Intent.parseUri(target.intentUri, Intent.URI_INTENT_SCHEME),
                    flags,
                )

            is NotificationActionTarget.Activity ->
                PendingIntent.getActivity(
                    context,
                    requestCode,
                    Intent.parseUri(target.intentUri, Intent.URI_INTENT_SCHEME),
                    flags,
                )

            NotificationActionTarget.Dismiss ->
                PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    receiverIntent(context, ACTION_DISMISS, notificationId),
                    flags,
                )

            NotificationActionTarget.Collapse ->
                PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    receiverIntent(context, ACTION_COLLAPSE, notificationId),
                    flags,
                )
        }
    }.getOrNull()

    private fun receiverIntent(
        context: Context,
        action: String,
        notificationId: Int,
    ): Intent = Intent(action)
        .setClassName(context, RECEIVER_CLASS)
        .putExtra(EXTRA_NOTIFICATION_ID, notificationId)
}
