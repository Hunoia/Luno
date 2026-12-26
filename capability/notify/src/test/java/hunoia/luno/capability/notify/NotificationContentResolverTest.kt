package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationShadeStyle
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationContentResolverTest {

    private fun spec(
        content: NotificationContent = NotificationContent(
            title = "标题",
            text = "正文",
            capsuleText = "胶囊",
            placeholders = mapOf("name" to "喝水"),
        ),
    ) = NotificationSpec(
        kind = NotificationKind.REMINDER,
        notificationId = 1,
        content = content,
        ongoing = true,
    )

    @Test
    fun `默认模板渲染直给内容`() {
        val resolved = NotificationContentResolver.resolve(spec(), NotificationStyle())
        assertEquals("标题", resolved.title)
        assertEquals("正文", resolved.text)
        assertEquals("胶囊", resolved.capsule)
        assertEquals("胶囊", resolved.liveCriticalText)
        assertEquals("正文", resolved.toastText)
        assertEquals("", resolved.subText)
    }

    @Test
    fun `各呈现面模板独立并支持业务占位与内置 token`() {
        val style = NotificationStyle(
            shade = NotificationShadeStyle(
                titleTemplate = "{title} · {name}",
                textTemplate = "给{name}的{body}",
                subTextTemplate = "摘要 {capsule}",
            ),
            toastTextTemplate = "{name}",
        )
        val resolved = NotificationContentResolver.resolve(spec(), style)
        assertEquals("标题 · 喝水", resolved.title)
        assertEquals("给喝水的正文", resolved.text)
        assertEquals("摘要 胶囊", resolved.subText)
        assertEquals("喝水", resolved.toastText)
    }

    @Test
    fun `空模板渲染为空且不回退`() {
        val style = NotificationStyle(
            shade = NotificationShadeStyle(titleTemplate = "", textTemplate = ""),
            toastTextTemplate = "",
        )
        val resolved = NotificationContentResolver.resolve(spec(), style)
        assertEquals("", resolved.title)
        assertEquals("", resolved.text)
        assertEquals("", resolved.toastText)
    }

    @Test
    fun `胶囊严格取调用方胶囊不回退正文`() {
        val content = NotificationContent(title = "标题", text = "正文", capsuleText = "")
        val resolved = NotificationContentResolver.resolve(spec(content), NotificationStyle())
        assertEquals("", resolved.capsule)
        assertEquals("", resolved.liveCriticalText)
    }

    @Test
    fun `调用方同名占位覆盖内置 token`() {
        val content = NotificationContent(
            title = "直给标题",
            text = "正文",
            capsuleText = "胶囊",
            placeholders = mapOf("title" to "业务标题"),
        )
        val resolved = NotificationContentResolver.resolve(spec(content), NotificationStyle())
        assertEquals("业务标题", resolved.title)
    }
}
