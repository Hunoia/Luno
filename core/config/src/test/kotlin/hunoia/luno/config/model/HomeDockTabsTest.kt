package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

/** 底栏编排：默认分组、去重、截断、全空回默认、旧备份缺键回落。 */
class HomeDockTabsTest {
    @Test
    fun `缺省沿用原固定分组`() {
        val tabs = AdvancedSettings().homeDockTabs
        assertEquals(
            listOf(HomeTab.Home, HomeTab.ActionLibrary, HomeTab.Settings),
            tabs.left,
        )
        assertEquals(
            listOf(HomeTab.Ledger, HomeTab.Todos, HomeTab.Records),
            tabs.right,
        )
    }

    @Test
    fun `跨组去重保留先出现的`() {
        val cleaned = HomeDockTabs(
            left = listOf(HomeTab.Home, HomeTab.Ledger),
            right = listOf(HomeTab.Ledger, HomeTab.Todos),
        ).sanitized()
        assertEquals(listOf(HomeTab.Home, HomeTab.Ledger), cleaned.left)
        assertEquals(listOf(HomeTab.Todos), cleaned.right)
    }

    @Test
    fun `每组最多三个`() {
        val cleaned = HomeDockTabs(
            left = listOf(
                HomeTab.Home,
                HomeTab.Ledger,
                HomeTab.Todos,
                HomeTab.Records,
            ),
            right = listOf(
                HomeTab.ActionLibrary,
                HomeTab.Settings,
            ),
        ).sanitized()
        assertEquals(3, cleaned.left.size)
        assertEquals(listOf(HomeTab.ActionLibrary, HomeTab.Settings), cleaned.right)
    }

    @Test
    fun `两组都空回默认`() {
        assertEquals(HomeDockTabs(), HomeDockTabs(emptyList(), emptyList()).sanitized())
    }

    @Test
    fun `编排往返保留`() {
        val settings = AdvancedSettings(
            homeDockTabs = HomeDockTabs(
                left = listOf(HomeTab.Ledger),
                right = listOf(HomeTab.Todos, HomeTab.Records),
            ),
        )
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>(
            JsonSerializer.encodeToString(settings),
        )
        assertEquals(settings.homeDockTabs, decoded.homeDockTabs)
    }

    @Test
    fun `旧备份缺键回落默认`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertEquals(HomeDockTabs(), decoded.homeDockTabs)
    }
}
