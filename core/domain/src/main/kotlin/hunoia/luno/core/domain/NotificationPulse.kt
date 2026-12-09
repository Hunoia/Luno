package hunoia.luno.core.domain

/**
 * 通知动作的纯数据描述（对应 `Notification.Action` 的可展示部分）。
 *
 * `PendingIntent` / `RemoteInput` 不进契约层：通知胶囊按「通知 key + 动作下标」
 * 从 runtime 侧取，和 contentIntent 的取法一致。
 */
data class NotificationActionInfo(
    val title: String,
    /** 该动作带 `RemoteInput`：胶囊可以提供「直接回复」入口。 */
    val hasRemoteInput: Boolean = false,
    /** `Notification.Action.semanticAction`；0 = 未声明。 */
    val semanticAction: Int = 0,
)

/**
 * 通知脉冲：包名+标题+正文。
 * `PendingIntent` 不进契约层；通知胶囊点击时按 [key] 从 runtime 侧取。
 */
data class NotificationPulse(
    val packageName: String,
    /** 通知来源用户 id（工作资料 / 分身）；0 = 主用户。回退启动应用时要带上它。 */
    val userId: Int = 0,
    val title: String,
    val text: String,
    /** 展开后的长文本；验证码经常只出现在这里。 */
    val bigText: String? = null,
    /** 原始 android.app.Notification.flags。 */
    val flags: Int = 0,
    val ongoing: Boolean = false,
    val clearable: Boolean = true,
    /** 默认 NotificationManager.IMPORTANCE_DEFAULT = 3（契约层不依赖 Android）。 */
    val importance: Int = DEFAULT_IMPORTANCE,
    val key: String? = null,
    val channelId: String? = null,
    val category: String? = null,
    /** 通知自带的快捷动作（最多取前若干个展示）。 */
    val actions: List<NotificationActionInfo> = emptyList(),
) {
    companion object {
        const val DEFAULT_IMPORTANCE = 3
    }
}
