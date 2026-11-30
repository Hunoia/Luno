package hunoia.luno.config.model

/**
 * 应用内通知 id 收口：跨模块（提醒 / 固定通知隐藏 / 保活 / 聚合摘要）都要引用，
 * 避免字符串 / 数字漂移。
 *
 * **通道 id 不在这里**：通道由 `:capability:notify` 的注册表按 [NotificationKind] 决定，
 * 调用方不再自持通道字符串。
 */
object NotificationIds {
    /** 保活守护的前台服务通知 id（手势待命 / 无障碍保活）。 */
    const val DAEMON = 2001

    /** 悬浮球的前台服务通知 id。 */
    const val FLOATBALL = 2002

    /** 自动备份失败通知。 */
    const val AUTO_BACKUP = 2101

    /** 故障通知（固定一条，新故障覆盖旧故障）。 */
    const val INCIDENT = 0x4C554E4F

    /** 动作提示（Toast 模式 / 动作反馈）。 */
    const val PROMPT = 3001

    /** 聚合摘要 id 段：4000 + [NotificationKind.ordinal]。 */
    const val SUMMARY_BASE = 4000

    /** 某个类型的聚合摘要 id。 */
    fun summary(kind: NotificationKind): Int = SUMMARY_BASE + kind.ordinal

    /** 固定通知隐藏只该收走这两个「运行保活」的前台服务通知。 */
    val keepAlive: Set<Int> = setOf(DAEMON, FLOATBALL)
}

/** 兼容既有引用：保活通知 id。 */
const val DAEMON_NOTIFICATION_ID: Int = NotificationIds.DAEMON

/** 兼容既有引用：悬浮球通知 id。 */
const val FLOATBALL_NOTIFICATION_ID: Int = NotificationIds.FLOATBALL

/** 兼容既有引用：动作提示通知 id。 */
const val TOAST_NOTIFICATION_ID: Int = NotificationIds.PROMPT

/**
 * 固定通知隐藏只该收走这两个「运行保活」的前台服务通知（daemon / float ball），
 * 其余 Luno 通知（习惯 / 待办 / 趋势 / 识别提醒）都是用户显式开启、面向用户的，
 * 不得因「隐藏 Luno 通知」被收走。精确按 id 匹配，不靠通道豁免——
 * 将来新增任何通知都不会被误伤。
 */
val KeepAliveNotificationIds: Set<Int> = NotificationIds.keepAlive
