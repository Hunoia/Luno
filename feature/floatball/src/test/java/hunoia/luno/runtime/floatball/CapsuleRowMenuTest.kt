package hunoia.luno.runtime.floatball

import hunoia.luno.action.model.Action
import hunoia.luno.core.domain.NotificationActionInfo
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.runtime.floatball.inbox.NotificationItem
import hunoia.luno.runtime.floatball.inbox.ResultItem
import hunoia.luno.runtime.floatball.inbox.ResultPrimaryAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 行菜单纯逻辑：通知行「打开 → 系统动作(≤3) → 忽略」与回复标记；结果行动作顺序。 */
class CapsuleRowMenuTest {

    private fun notif(vararg actions: NotificationActionInfo) = NotificationItem(
        notificationKey = "k",
        packageName = "p",
        title = "t",
        text = "b",
        receivedAtElapsedMs = 0L,
        actions = actions.toList(),
    )

    @Test
    fun notificationMenuHasOpenActionsIgnoreWithReplyFlag() {
        val entries = buildNotificationMenuEntries(
            item = notif(
                NotificationActionInfo("Reply", hasRemoteInput = true),
                NotificationActionInfo("", hasRemoteInput = false),
            ),
            openLabel = "Open",
            replyLabel = "Reply",
            actionLabel = "Action",
            ignoreLabel = "Ignore",
        )
        assertEquals(4, entries.size)
        assertTrue(entries[0] is RowMenuEntry.Open)

        val first = entries[1] as RowMenuEntry.NotifAction
        assertEquals(0, first.index)
        assertTrue(first.reply)
        assertEquals("Reply", first.label)

        val second = entries[2] as RowMenuEntry.NotifAction
        assertEquals(1, second.index)
        assertFalse(second.reply)
        // 空标题按「是否带 RemoteInput」兜底：普通动作落到 actionLabel。
        assertEquals("Action", second.label)

        assertTrue(entries[3] is RowMenuEntry.Ignore)
    }

    @Test
    fun notificationMenuLimitsSystemActions() {
        val many = (1..5).map { NotificationActionInfo("A$it") }
        val entries = buildNotificationMenuEntries(
            item = notif(*many.toTypedArray()),
            openLabel = "O",
            replyLabel = "R",
            actionLabel = "A",
            ignoreLabel = "I",
        )
        // 打开 + 最多 3 个系统动作 + 忽略
        assertEquals(1 + NOTIFICATION_MENU_ACTION_LIMIT + 1, entries.size)
    }

    @Test
    fun resultCopyActionOrder() {
        val item = ResultItem(
            sourceKey = "s",
            title = "t",
            text = "b",
            receivedAtElapsedMs = 0L,
            action = ResultPrimaryAction.COPY,
        )
        assertEquals(
            listOf(ResultAction.COPY, ResultAction.IGNORE, ResultAction.CLOSE),
            resultMenuActions(item),
        )
    }

    @Test
    fun popupItemMenuOnlyIgnoreAndClose() {
        val item = ResultItem(
            sourceKey = "popup",
            title = "t",
            text = "b",
            receivedAtElapsedMs = 0L,
            ruleId = Action.ShowResultCapsule.TYPE_ID,
            action = ResultPrimaryAction.RUN_ACTION,
            clickAction = StoredAction.of("accessibility.back"),
        )
        assertEquals(
            listOf(ResultAction.IGNORE, ResultAction.CLOSE),
            resultMenuActions(item),
        )
        // 没有点击动作的展示型胶囊也只给忽略 / 关闭。
        assertEquals(
            listOf(ResultAction.IGNORE, ResultAction.CLOSE),
            resultMenuActions(item.copy(clickAction = null)),
        )
    }

    @Test
    fun resultOpenPrimaryComesFirst() {
        val item = ResultItem(
            sourceKey = "s",
            title = "t",
            text = "b",
            receivedAtElapsedMs = 0L,
            action = ResultPrimaryAction.OPEN,
            urls = listOf("https://example.com"),
        )
        assertEquals(
            listOf(ResultAction.OPEN, ResultAction.COPY, ResultAction.IGNORE, ResultAction.CLOSE),
            resultMenuActions(item),
        )
    }

    @Test
    fun resultInsertPrimaryComesFirst() {
        val item = ResultItem(
            sourceKey = "s",
            title = "验证码",
            text = "123456",
            receivedAtElapsedMs = 0L,
            action = ResultPrimaryAction.INSERT,
        )
        assertEquals(
            listOf(ResultAction.INSERT, ResultAction.COPY, ResultAction.IGNORE, ResultAction.CLOSE),
            resultMenuActions(item),
        )
    }
}
