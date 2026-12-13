package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

/** 主页 tab：默认主页、往返与旧备份缺键回落。 */
class HomeTabSettingsTest {
    @Test
    fun `缺省主页为主页`() {
        assertEquals(HomeTab.Home, AdvancedSettings().homeTab)
    }

    @Test
    fun `主页往返保留选择`() {
        val settings = AdvancedSettings(homeTab = HomeTab.Records)
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>(
            JsonSerializer.encodeToString(settings),
        )
        assertEquals(HomeTab.Records, decoded.homeTab)
    }

    @Test
    fun `旧备份缺键回落主页`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertEquals(HomeTab.Home, decoded.homeTab)
    }
}
