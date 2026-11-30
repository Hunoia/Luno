package hunoia.luno.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationTemplateTest {

    private val placeholders = mapOf("name" to "喝水", "count" to "2", "target" to "5")

    @Test
    fun `空模板用直给文案`() {
        assertEquals("原始标题", NotificationTemplate.render("", "原始标题", placeholders))
        assertEquals("原始标题", NotificationTemplate.render("  ", "原始标题", placeholders))
    }

    @Test
    fun `替换已知占位`() {
        assertEquals(
            "喝水 2/5",
            NotificationTemplate.render("{name} {count}/{target}", "ignored", placeholders),
        )
    }

    @Test
    fun `未提供的占位直接隐藏`() {
        assertEquals(
            "喝水",
            NotificationTemplate.render("{name} {unknown}", "ignored", placeholders),
        )
    }

    @Test
    fun `未提供占位去重列出用于日志`() {
        assertEquals(
            listOf("unknown", "nmae"),
            NotificationTemplate.unresolvedTokens("{name} {unknown} {unknown} {nmae}", placeholders),
        )
    }

    @Test
    fun `渲染后为空回退到直给文案`() {
        assertEquals("fallback", NotificationTemplate.render("{blank}", "fallback", mapOf("blank" to "")))
    }

    @Test
    fun `截断按字符数，0 表示不截断`() {
        assertEquals("abc", NotificationTemplate.truncate("abcdef", 3))
        assertEquals("abcdef", NotificationTemplate.truncate("abcdef", 0))
        assertEquals("abcdef", NotificationTemplate.truncate("abcdef", -1))
    }

    @Test
    fun `胶囊回退：模板 大于 直给胶囊 大于 正文截断`() {
        assertEquals(
            "喝水 2/5",
            NotificationTemplate.capsule("{name} {count}/{target}", "", "正文", 8, placeholders),
        )
        assertEquals(
            "已给的胶囊",
            NotificationTemplate.capsule("", "已给的胶囊", "正文", 8, placeholders),
        )
        assertEquals(
            "正文",
            NotificationTemplate.capsule("", "", "正文截断", 2, placeholders),
        )
    }
}
