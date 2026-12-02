package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 边缘继续滑打开页面：按页存规则、去重、自指清空、缺键为空。 */
class OverscrollPageSettingsTest {
    @Test
    fun `缺省全部不接管`() {
        assertTrue(AdvancedSettings().overscrollPage.rules.isEmpty())
    }

    @Test
    fun `旧备份缺键回落空规则`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertTrue(decoded.overscrollPage.rules.isEmpty())
    }

    @Test
    fun `未配置的页两个方向都不接管`() {
        val settings = OverscrollPageSettings(
            rules = listOf(OverscrollPageRule(page = HomeTab.Home, top = HomeTab.Records)),
        )
        val rule = settings.ruleFor(HomeTab.Habits)
        assertEquals(HomeTab.Habits, rule.page)
        assertNull(rule.top)
        assertNull(rule.bottom)
    }

    @Test
    fun `每页可以配不同目标`() {
        val settings = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(page = HomeTab.Home, top = HomeTab.Records, bottom = HomeTab.Settings),
                OverscrollPageRule(page = HomeTab.Habits, top = HomeTab.Todos),
            ),
        )
        assertEquals(HomeTab.Records, settings.ruleFor(HomeTab.Home).top)
        assertEquals(HomeTab.Settings, settings.ruleFor(HomeTab.Home).bottom)
        assertEquals(HomeTab.Todos, settings.ruleFor(HomeTab.Habits).top)
        assertNull(settings.ruleFor(HomeTab.Habits).bottom)
    }

    @Test
    fun `同页重复只保留先出现的`() {
        val cleaned = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(page = HomeTab.Home, top = HomeTab.Records),
                OverscrollPageRule(page = HomeTab.Home, top = HomeTab.Habits),
            ),
        ).sanitized()
        assertEquals(1, cleaned.rules.size)
        assertEquals(HomeTab.Records, cleaned.rules.first().top)
    }

    @Test
    fun `自指目标被清空 全空规则被丢弃`() {
        val cleaned = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(page = HomeTab.Home, top = HomeTab.Home, bottom = HomeTab.Records),
                OverscrollPageRule(page = HomeTab.Habits, top = HomeTab.Habits),
            ),
        ).sanitized()
        assertEquals(1, cleaned.rules.size)
        assertNull(cleaned.rules.first().top)
        assertEquals(HomeTab.Records, cleaned.rules.first().bottom)
    }

    @Test
    fun `配置往返保留`() {
        val settings = AdvancedSettings(
            overscrollPage = OverscrollPageSettings(
                rules = listOf(
                    OverscrollPageRule(
                        page = HomeTab.Todos,
                        top = HomeTab.Records,
                        bottom = HomeTab.ActionLibrary,
                    ),
                ),
            ),
        )
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>(
            JsonSerializer.encodeToString(settings),
        )
        assertEquals(settings.overscrollPage, decoded.overscrollPage)
    }
}
