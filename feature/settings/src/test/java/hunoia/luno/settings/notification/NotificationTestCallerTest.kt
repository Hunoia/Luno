package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.NotificationActionTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 试发调用方：参数原样进入 NotificationSpec，不再使用固定测试模板。 */
class NotificationTestCallerTest {

    @Test
    fun `试发参数组装为真实调用方 spec`() {
        val style = NotificationStyle(mode = NotificationMode.ISLAND)
        val payload = NotificationTestPayload(
            kind = NotificationKind.RECOGNITION,
            title = "取餐码 {value}",
            text = "来源 {rule}",
            capsule = "{value}",
            placeholders = listOf(
                TestPlaceholder("value", "A-1234"),
                TestPlaceholder("rule", "取餐码"),
            ),
            ongoing = false,
            progressEnabled = true,
            progressCount = 2,
            progressTarget = 5,
            actions = listOf(
                TestAction("已完成", TestActionBehavior.Dismiss),
                TestAction("收起", TestActionBehavior.Collapse),
                TestAction("忽略", TestActionBehavior.Dismiss),
            ),
            timeoutSeconds = 90,
            silent = true,
            shareEnabled = true,
            shareTitle = "分享标题",
            shareContent = "分享预览",
            shareText = "分享文本",
        )
        val spec = NotificationTestCaller.buildSpec(style, payload)
        assertEquals(NotificationKind.RECOGNITION, spec.kind)
        assertEquals("取餐码 {value}", spec.content.title)
        assertEquals(mapOf("value" to "A-1234", "rule" to "取餐码"), spec.content.placeholders)
        assertEquals(false, spec.ongoing)
        assertEquals(true, spec.autoCancel)
        assertEquals(90, spec.timeoutSeconds)
        assertEquals(true, spec.silent)
        assertEquals(style, spec.style)
        assertEquals(2, spec.actions.size)
        assertEquals("已完成", spec.actions[0].title)
        assertEquals(NotificationActionTarget.Dismiss, spec.actions[0].target)
        assertEquals(NotificationActionTarget.Collapse, spec.actions[1].target)
        assertEquals(2, spec.progress?.count)
        assertEquals(5, spec.progress?.target)
        assertNotNull(spec.share)
        assertEquals("分享文本", spec.share?.shareContent)
    }

    @Test
    fun `空白动作与关闭的进度不会写入 spec`() {
        val payload = NotificationTestPayload(
            actions = listOf(TestAction(""), TestAction("  ")),
            progressEnabled = false,
            shareEnabled = false,
            timeoutSeconds = 0,
        )
        val spec = NotificationTestCaller.buildSpec(NotificationStyle(), payload)
        assertTrue(spec.actions.isEmpty())
        assertNull(spec.progress)
        assertNull(spec.share)
        assertNull(spec.timeoutSeconds)
    }
}
