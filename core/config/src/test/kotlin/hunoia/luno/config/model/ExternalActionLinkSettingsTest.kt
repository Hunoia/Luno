package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 外部动作入口的许可判定（architecture §1.5）：默认全关，内联动作需要单独放行。 */
class ExternalActionLinkSettingsTest {
    @Test
    fun `默认关闭`() {
        assertFalse(ExternalActionLinkSettings().allows(inline = false))
        assertFalse(ExternalActionLinkSettings().allows(inline = true))
    }

    @Test
    fun `只开总开关时放行条目但不放行内联`() {
        val settings = ExternalActionLinkSettings(enabled = true)
        assertTrue(settings.allows(inline = false))
        assertFalse(settings.allows(inline = true))
    }

    @Test
    fun `内联开关依赖总开关`() {
        val settings = ExternalActionLinkSettings(enabled = false, inlineEnabled = true)
        assertFalse(settings.allows(inline = false))
        assertFalse(settings.allows(inline = true))
        assertTrue(settings.copy(enabled = true).allows(inline = true))
    }

    @Test
    fun `旧数据缺键回落默认关闭`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertEquals(ExternalActionLinkSettings(), decoded.externalActionLink)
    }
}
