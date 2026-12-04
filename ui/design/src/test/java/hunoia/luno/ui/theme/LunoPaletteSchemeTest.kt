package hunoia.luno.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.appearance.ThemeContrast
import hunoia.luno.config.model.appearance.ThemeMode
import hunoia.luno.config.model.appearance.ThemePaletteSetting
import hunoia.luno.config.model.appearance.ThemeVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LunoPaletteSchemeTest {

    private val palette = AlertPalette(
        id = "custom_test",
        name = "Test",
        colors = listOf(0xFF3366CC.toInt(), 0xFFCC3366.toInt(), 0xFF33CC66.toInt()),
    )

    @Test
    fun `seed uses first color and forces opaque alpha`() {
        assertEquals(0xFF3366CC.toInt(), LunoPaletteScheme.seedOf(palette))
        assertEquals(
            0xFF3366CC.toInt(),
            LunoPaletteScheme.seedOf(palette.copy(colors = listOf(0x003366CC))),
        )
    }

    @Test
    fun `seed index picks that color`() {
        val second = LunoPaletteScheme.schemeFor(palette, dark = false, seedIndex = 1)
        val expected = LunoPaletteScheme.schemeForSeed(
            seedArgb = 0xFFCC3366.toInt(),
            dark = false,
            secondarySeedArgb = 0xFF33CC66.toInt(),
        )
        assertEquals(expected.primary, second.primary)
        assertEquals(expected.tertiary, second.tertiary)
    }

    @Test
    fun `seed index out of range clamps to last color`() {
        val clamped = LunoPaletteScheme.schemeFor(palette, dark = false, seedIndex = 99)
        val last = LunoPaletteScheme.schemeFor(palette, dark = false, seedIndex = 2)
        assertEquals(last.primary, clamped.primary)
    }

    @Test
    fun `same inputs are deterministic`() {
        ThemeVariant.entries.forEach { variant ->
            val a = LunoPaletteScheme.schemeFor(palette, dark = false, variant = variant)
            val b = LunoPaletteScheme.schemeFor(palette, dark = false, variant = variant)
            assertEquals(a.primary, b.primary)
            assertEquals(a.surfaceContainer, b.surfaceContainer)
        }
    }

    @Test
    fun `light and dark schemes differ`() {
        val light = LunoPaletteScheme.schemeFor(palette, dark = false)
        val dark = LunoPaletteScheme.schemeFor(palette, dark = true)
        assertNotEquals(light.primary, dark.primary)
        assertNotEquals(light.surface, dark.surface)
    }

    @Test
    fun `every variant builds a readable scheme`() {
        ThemeVariant.entries.forEach { variant ->
            listOf(false, true).forEach { dark ->
                ThemeContrast.entries.forEach { contrast ->
                    val scheme = LunoPaletteScheme.schemeFor(
                        palette = palette,
                        dark = dark,
                        variant = variant,
                        contrast = contrast,
                    )
                    val label = "$variant dark=$dark contrast=$contrast"
                    assertTrue(
                        "$label primary/onPrimary contrast too low",
                        contrastRatio(scheme.primary, scheme.onPrimary) >= 3f,
                    )
                    assertTrue(
                        "$label surface/onSurface contrast too low",
                        contrastRatio(scheme.surface, scheme.onSurface) >= 4.5f,
                    )
                }
            }
        }
    }

    @Test
    fun `variants differ for the same seed`() {
        val classic = LunoPaletteScheme.schemeFor(palette, dark = false, variant = ThemeVariant.TonalSpot)
        val vibrant = LunoPaletteScheme.schemeFor(palette, dark = false, variant = ThemeVariant.Vibrant)
        val monochrome = LunoPaletteScheme.schemeFor(palette, dark = false, variant = ThemeVariant.Monochrome)
        assertNotEquals(classic.primary, vibrant.primary)
        assertNotEquals(classic.primary, monochrome.primary)
    }

    @Test
    fun `cmf uses the next palette color as the second source`() {
        val multi = LunoPaletteScheme.schemeFor(palette, dark = false, variant = ThemeVariant.Cmf, seedIndex = 0)
        val single = LunoPaletteScheme.schemeFor(
            palette = palette.copy(colors = listOf(palette.colors[0])),
            dark = false,
            variant = ThemeVariant.Cmf,
        )
        assertNotEquals(single.tertiary, multi.tertiary)
    }

    @Test
    fun `cmf seed index wraps to the next color`() {
        // 最后一色作主色时，副源回绕到第 1 色（环上下一色）。
        val last = LunoPaletteScheme.schemeFor(
            palette = palette,
            dark = false,
            variant = ThemeVariant.Cmf,
            seedIndex = palette.colors.lastIndex,
        )
        val explicit = LunoPaletteScheme.schemeForSeed(
            seedArgb = palette.colors.last(),
            dark = false,
            variant = ThemeVariant.Cmf,
            secondarySeedArgb = palette.colors.first(),
        )
        assertEquals(explicit.primary, last.primary)
        assertEquals(explicit.tertiary, last.tertiary)
    }

    @Test
    fun `contrast level changes the scheme`() {
        val standard = LunoPaletteScheme.schemeFor(palette, dark = false, contrast = ThemeContrast.Standard)
        val high = LunoPaletteScheme.schemeFor(palette, dark = false, contrast = ThemeContrast.High)
        assertNotEquals(standard.primary, high.primary)
    }

    @Test
    fun `resolve returns null for system and missing id`() {
        assertNull(LunoPaletteScheme.resolve(ThemePaletteSetting(), emptyList()))
        assertNull(
            LunoPaletteScheme.resolve(
                ThemePaletteSetting(mode = ThemeMode.Palette, paletteId = "missing"),
                emptyList(),
            ),
        )
        assertEquals(
            palette,
            LunoPaletteScheme.resolve(
                ThemePaletteSetting(mode = ThemeMode.Palette, paletteId = palette.id),
                listOf(palette),
            ),
        )
    }

    @Test
    fun `resolve keeps seed and style alongside the palette`() {
        val settings = ThemePaletteSetting(
            mode = ThemeMode.Palette,
            paletteId = palette.id,
            seedIndex = 2,
            variant = ThemeVariant.Expressive,
            contrast = ThemeContrast.High,
        )
        assertEquals(palette, LunoPaletteScheme.resolve(settings, listOf(palette)))
    }

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05f) / (lo + 0.05f)
    }
}
