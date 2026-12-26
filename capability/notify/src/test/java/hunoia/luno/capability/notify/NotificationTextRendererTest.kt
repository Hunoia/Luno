package hunoia.luno.capability.notify

import hunoia.luno.core.domain.NotificationContent
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationTextRendererTest {

    private val content = NotificationContent(
        title = "标题",
        text = "正文",
        capsuleText = "胶囊",
        placeholders = mapOf("name" to "喝水"),
    )

    @Test
    fun `内置直给内容与业务占位一起渲染`() {
        val tokens = NotificationTextRenderer.tokens(content, capsuleMaxChars = 8)
        assertEquals("标题 / 正文", NotificationTextRenderer.render("{title} / {body}", tokens))
        assertEquals("给喝水的胶囊", NotificationTextRenderer.render("给{name}的{capsule}", tokens))
        assertEquals("喝水", NotificationTextRenderer.render("{name}", tokens))
    }

    @Test
    fun `调用方占位与内置 token 同名时调用方优先`() {
        val tokens = NotificationTextRenderer.tokens(
            content.copy(placeholders = mapOf("title" to "业务标题")),
            capsuleMaxChars = 8,
        )
        assertEquals("业务标题", NotificationTextRenderer.render("{title}", tokens))
    }

    @Test
    fun `空模板与空结果都不回退`() {
        val tokens = NotificationTextRenderer.tokens(content, capsuleMaxChars = 8)
        assertEquals("", NotificationTextRenderer.render("", tokens))
        assertEquals("", NotificationTextRenderer.render("{missing}", tokens))
    }

    @Test
    fun `胶囊严格取调用方胶囊并按上限截断`() {
        val noCapsule = NotificationTextRenderer.tokens(content.copy(capsuleText = ""), capsuleMaxChars = 8)
        assertEquals("", NotificationTextRenderer.render("{capsule}", noCapsule))
        val longCapsule = NotificationTextRenderer.tokens(content.copy(capsuleText = "123456789"), capsuleMaxChars = 4)
        assertEquals("1234", NotificationTextRenderer.render("{capsule}", longCapsule))
    }

    @Test
    fun `上下文 token 可参与渲染但被调用方同名占位覆盖`() {
        val tokens = NotificationTextRenderer.tokens(content, capsuleMaxChars = 8)
        assertEquals("喝水", NotificationTextRenderer.render("{actionTitle}", tokens, mapOf("actionTitle" to "喝水")))
        val overridden = NotificationTextRenderer.tokens(
            content.copy(placeholders = mapOf("actionTitle" to "业务动作")),
            capsuleMaxChars = 8,
        )
        assertEquals(
            "业务动作",
            NotificationTextRenderer.render("{actionTitle}", overridden, mapOf("actionTitle" to "默认动作")),
        )
        assertEquals("75%", NotificationTextRenderer.render("{percent}%", tokens, mapOf("percent" to "75")))
    }
}
