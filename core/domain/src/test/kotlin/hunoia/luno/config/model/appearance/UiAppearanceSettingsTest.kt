package hunoia.luno.config.model.appearance

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class UiAppearanceSettingsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `old payload without theme falls back to system dynamic`() {
        val decoded = json.decodeFromString<UiAppearanceSettings>("{}")
        assertEquals(ThemeMode.System, decoded.theme.mode)
        assertEquals(null, decoded.theme.paletteId)
        assertEquals(0, decoded.theme.seedIndex)
        assertEquals(ThemeVariant.TonalSpot, decoded.theme.variant)
        assertEquals(ThemeContrast.Standard, decoded.theme.contrast)
    }

    @Test
    fun `theme palette selection round-trips`() {
        val source =
            UiAppearanceSettings(
                theme =
                ThemePaletteSetting(
                    mode = ThemeMode.Palette,
                    paletteId = "builtin_catppuccin_mocha",
                ),
            )
        val decoded = json.decodeFromString<UiAppearanceSettings>(json.encodeToString(source))
        assertEquals(source.theme, decoded.theme)
    }

    @Test
    fun `theme seed style and contrast round-trip`() {
        val source =
            UiAppearanceSettings(
                theme =
                ThemePaletteSetting(
                    mode = ThemeMode.Palette,
                    paletteId = "custom_demo",
                    seedIndex = 3,
                    variant = ThemeVariant.Cmf,
                    contrast = ThemeContrast.High,
                ),
            )
        val decoded = json.decodeFromString<UiAppearanceSettings>(json.encodeToString(source))
        assertEquals(source.theme, decoded.theme)
    }

    @Test
    fun `layer colors split by mode round-trip`() {
        val source =
            UiAppearanceSettings(
                layerColors = LayerColorsSetting(page = LayerColorSetting(toneOffset = 4)),
                layerColorsDark = LayerColorsSetting(card = LayerColorSetting(toneOffset = -3)),
            )
        val decoded = json.decodeFromString<UiAppearanceSettings>(json.encodeToString(source))
        assertEquals(source.layerColors, decoded.layerColors)
        assertEquals(source.layerColorsDark, decoded.layerColorsDark)
    }

    @Test
    fun `old payload without dark layer colors keeps light config`() {
        val payload = """{"layerColors":{"page":{"toneOffset":5}}}"""
        val decoded = json.decodeFromString<UiAppearanceSettings>(payload)
        assertEquals(5, decoded.layerColors.page.toneOffset)
        assertEquals(LayerColorsSetting(), decoded.layerColorsDark)
    }

    @Test
    fun `old payload without new theme fields keeps defaults`() {
        val payload = """{"theme":{"mode":"Palette","paletteId":"builtin_nord"}}"""
        val decoded = json.decodeFromString<UiAppearanceSettings>(payload)
        assertEquals(ThemeMode.Palette, decoded.theme.mode)
        assertEquals("builtin_nord", decoded.theme.paletteId)
        assertEquals(0, decoded.theme.seedIndex)
        assertEquals(ThemeVariant.TonalSpot, decoded.theme.variant)
        assertEquals(ThemeContrast.Standard, decoded.theme.contrast)
    }
}
