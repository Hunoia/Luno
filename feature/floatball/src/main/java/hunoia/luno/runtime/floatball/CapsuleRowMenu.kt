package hunoia.luno.runtime.floatball

import hunoia.luno.action.model.Action
import hunoia.luno.runtime.floatball.inbox.NotificationItem
import hunoia.luno.runtime.floatball.inbox.ResultItem
import hunoia.luno.runtime.floatball.inbox.ResultPrimaryAction
import hunoia.luno.runtime.floatball.notification.NotificationActionIntents
import hunoia.luno.runtime.recognition.RecognitionAction
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * 行菜单（通知行快捷动作 / 结果行动作）的纯逻辑。
 *
 * 从 `BallCapsuleWindow` 抽出：菜单内容是「条目 → 菜单项列表」的纯映射，与窗口 / Compose
 * 无关，抽出来就能在 JVM 上验证顺序、数量上限与「带 RemoteInput 的动作显示为回复」。资源
 * 文案由调用方注入，避免纯逻辑依赖 Android R。
 */

/** 通知行菜单最多列几个系统动作（与 `NotificationActionIntents` 缓存上限同源）。 */
internal const val NOTIFICATION_MENU_ACTION_LIMIT = NotificationActionIntents.MAX_ACTIONS_PER_NOTIFICATION

/** 通知行菜单项。 */
internal sealed interface RowMenuEntry {
    val icon: LunoIcon
    val label: String

    data class Open(override val label: String) : RowMenuEntry {
        override val icon: LunoIcon = LunoIcons.OpenInNew
    }

    data class NotifAction(
        val index: Int,
        override val label: String,
        val reply: Boolean,
    ) : RowMenuEntry {
        override val icon: LunoIcon = if (reply) LunoIcons.Message else LunoIcons.Notifications
    }

    data class Ignore(override val label: String) : RowMenuEntry {
        override val icon: LunoIcon = LunoIcons.Block
    }
}

/**
 * 构造通知行菜单：打开 → 系统动作（至多 [NOTIFICATION_MENU_ACTION_LIMIT] 个）→ 忽略。
 *
 * [openLabel] / [replyLabel] / [actionLabel] / [ignoreLabel] 由调用方从资源取；动作标题为空时
 * 按是否带 RemoteInput 用回复 / 普通动作文案兜底。
 */
internal fun buildNotificationMenuEntries(
    item: NotificationItem,
    openLabel: String,
    replyLabel: String,
    actionLabel: String,
    ignoreLabel: String,
): List<RowMenuEntry> {
    val entries = mutableListOf<RowMenuEntry>(RowMenuEntry.Open(openLabel))
    item.actions.take(NOTIFICATION_MENU_ACTION_LIMIT).forEachIndexed { index, action ->
        entries += RowMenuEntry.NotifAction(
            index = index,
            label = action.title.ifBlank { if (action.hasRemoteInput) replyLabel else actionLabel },
            reply = action.hasRemoteInput,
        )
    }
    entries += RowMenuEntry.Ignore(ignoreLabel)
    return entries
}

/**
 * 结果行菜单：只翻译识别器给出的 [RecognitionAction]，不再自己判输出类型。
 *
 * 顺序固定（主张作在前 → 复制 → 分享 → 打开 → 忽略 → 关闭），与识屏工具条的建议槽同源。
 */
internal fun resultMenuActions(item: ResultItem): List<ResultAction> {
    // 场景胶囊：点整行就是执行配置动作（或收起），菜单只留「忽略 / 关闭」，不派生识别动作。
    if (item.ruleId == Action.ShowResultCapsule.TYPE_ID) {
        return listOf(ResultAction.IGNORE, ResultAction.CLOSE)
    }
    val derived = item.recognized?.actions.orEmpty()
    val actions = mutableListOf<ResultAction>()
    // 主张作（点卡片正面执行的那个）永远排第一，用户已经习惯了它的位置。
    val primary = item.primaryAction().takeIf { it != ResultAction.IGNORE }
    when (primary) {
        ResultAction.OPEN -> if (item.urls.isNotEmpty()) actions += ResultAction.OPEN
        ResultAction.SHARE -> actions += ResultAction.SHARE
        ResultAction.RECORD -> actions += ResultAction.RECORD
        ResultAction.INSERT -> actions += ResultAction.INSERT
        else -> Unit
    }
    if (RecognitionAction.Record in derived && ResultAction.RECORD !in actions) {
        actions += ResultAction.RECORD
    }
    if (RecognitionAction.Insert in derived && ResultAction.INSERT !in actions) {
        actions += ResultAction.INSERT
    }
    if (RecognitionAction.Copy in derived && ResultAction.COPY !in actions) {
        actions += ResultAction.COPY
    }
    if (RecognitionAction.Share in derived && ResultAction.SHARE !in actions) {
        actions += ResultAction.SHARE
    }
    if (RecognitionAction.Open in derived && ResultAction.OPEN !in actions) {
        actions += ResultAction.OPEN
    }
    if (ResultAction.COPY !in actions) actions += ResultAction.COPY
    actions += ResultAction.IGNORE
    actions += ResultAction.CLOSE
    return actions
}

/** 结果胶囊的动作。 */
internal enum class ResultAction {
    OPEN,
    COPY,
    SHARE,
    RECORD,
    INSERT,
    IGNORE,
    CLOSE,
}

/** 结果项的主动作：由规则动作决定；创建阶段已把无链接的 OPEN 降级为 COPY。 */
internal fun ResultItem.primaryAction(): ResultAction = when (action) {
    ResultPrimaryAction.COPY -> ResultAction.COPY

    ResultPrimaryAction.OPEN -> ResultAction.OPEN

    ResultPrimaryAction.SHARE -> ResultAction.SHARE

    // 动作输出复用 OPEN 的点击通路：具体跑哪个动作由执行口按 ruleId 取规则决定。
    ResultPrimaryAction.RUN_ACTION -> ResultAction.OPEN

    ResultPrimaryAction.RECORD -> ResultAction.RECORD

    ResultPrimaryAction.INSERT -> ResultAction.INSERT
}
