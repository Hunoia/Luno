package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

/** 特色功能区编排：默认两项、去重、截断、全空回默认、旧备份缺键回落。 */
class HomeFeatureBarTest {
    @Test
    fun `缺省为调色板与到达提示`() {
        assertEquals(
            listOf(HomeFeature.Palette, HomeFeature.AlertEffect),
            AdvancedSettings().homeFeatureBar.items,
        )
    }

    @Test
    fun `去重保留先出现的`() {
        val cleaned = HomeFeatureBar(
            items = listOf(
                HomeFeature.Palette,
                HomeFeature.SearchEngine,
                HomeFeature.Palette,
            ),
        ).sanitized()
        assertEquals(
            listOf(HomeFeature.Palette, HomeFeature.SearchEngine),
            cleaned.items,
        )
    }

    @Test
    fun `最多八个`() {
        val cleaned = HomeFeatureBar(
            items = HomeFeature.entries + HomeFeature.entries,
        ).sanitized()
        assertEquals(HomeFeature.entries.size.coerceAtMost(8), cleaned.items.size)
    }

    @Test
    fun `全空保持为空即隐藏`() {
        assertEquals(HomeFeatureBar(emptyList()), HomeFeatureBar(emptyList()).sanitized())
    }

    @Test
    fun `编排往返保留`() {
        val settings = AdvancedSettings(
            homeFeatureBar = HomeFeatureBar(
                items = listOf(HomeFeature.Appearance, HomeFeature.DispatchRules),
            ),
        )
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>(
            JsonSerializer.encodeToString(settings),
        )
        assertEquals(settings.homeFeatureBar, decoded.homeFeatureBar)
    }

    @Test
    fun `旧备份缺键回落默认`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertEquals(HomeFeatureBar(), decoded.homeFeatureBar)
    }
}
