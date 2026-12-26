package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 功能区编排：默认两项、去重、截断、全空保持为空、缺键回落。
 */
class HomeFeatureBarTest {
    @Test
    fun `缺省为调色板与到达提示`() {
        assertEquals(
            listOf("alert.palette", "alert.effect"),
            AdvancedSettings().homeFeatureBar.items,
        )
    }

    @Test
    fun `去重保留先出现的`() {
        val cleaned = HomeFeatureBar(
            items = listOf(
                "alert.palette",
                "search.engine",
                "alert.palette",
            ),
        ).sanitized()
        assertEquals(
            listOf("alert.palette", "search.engine"),
            cleaned.items,
        )
    }

    @Test
    fun `最多八个`() {
        val cleaned = HomeFeatureBar(items = (1..12).map { "card.$it" }).sanitized()
        assertEquals(8, cleaned.items.size)
    }

    @Test
    fun `全空保持为空即隐藏`() {
        assertEquals(HomeFeatureBar(emptyList()), HomeFeatureBar(emptyList()).sanitized())
    }

    @Test
    fun `编排往返保留`() {
        val settings = AdvancedSettings(
            homeFeatureBar = HomeFeatureBar(
                items = listOf("home.appearance", "recognition.dispatch"),
            ),
        )
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>(
            JsonSerializer.encodeToString(settings),
        )
        assertEquals(settings.homeFeatureBar, decoded.homeFeatureBar)
    }

    @Test
    fun `缺键回落默认`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertEquals(HomeFeatureBar(), decoded.homeFeatureBar)
    }

    @Test
    fun `未知 id 保留以免降级安装丢编排`() {
        val decoded = HomeFeatureBar(items = listOf("future.card", "alert.palette"))
        assertEquals(listOf("future.card", "alert.palette"), decoded.sanitized().items)
    }
}
