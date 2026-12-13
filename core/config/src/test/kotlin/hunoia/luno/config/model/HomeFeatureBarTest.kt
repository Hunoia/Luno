package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 功能区编排：默认两项、去重、截断、全空保持为空、旧备份缺键回落。
 *
 * 1.8 起存模块声明的卡片 id（`HomeCard.id`），旧备份里的 `HomeFeature` 枚举名必须照样能读：
 * 解码用 `ignoreUnknownKeys` 但不设 `coerceInputValues`（见 `JsonSerializer`），
 * 旧枚举名解成字符串不会失败，归一由 [sanitized] 负责。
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
    fun `旧备份缺键回落默认`() {
        val decoded = JsonSerializer.decodeFromString<AdvancedSettings>("{}")
        assertEquals(HomeFeatureBar(), decoded.homeFeatureBar)
    }

    @Test
    fun `旧备份的枚举名归一成卡片 id`() {
        val decoded = JsonSerializer.decodeFromString<HomeFeatureBar>(
            """{"items":["Palette","AlertEffect","Appearance","SearchEngine","DispatchRules","Clipboard","AppFreeze"]}""",
        )
        assertEquals(
            listOf(
                "alert.palette",
                "alert.effect",
                "home.appearance",
                "search.engine",
                "recognition.dispatch",
                "clipboard",
                "appcontrol",
            ),
            decoded.sanitized().items,
        )
    }

    @Test
    fun `归一后与新旧混写的重复项只留一个`() {
        val decoded = HomeFeatureBar(items = listOf("Palette", "alert.palette", "alert.effect"))
        assertEquals(listOf("alert.palette", "alert.effect"), decoded.sanitized().items)
    }

    @Test
    fun `未知 id 保留以免降级安装丢编排`() {
        val decoded = HomeFeatureBar(items = listOf("future.card", "alert.palette"))
        assertEquals(listOf("future.card", "alert.palette"), decoded.sanitized().items)
    }
}
