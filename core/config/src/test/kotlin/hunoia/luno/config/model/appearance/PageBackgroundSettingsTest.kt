package hunoia.luno.config.model.appearance

import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.GradientEasing
import hunoia.luno.config.model.alert.GradientGrainContrastDefault
import hunoia.luno.config.model.alert.GradientGrainContrastMax
import hunoia.luno.config.model.alert.GradientGrainSizeDefault
import hunoia.luno.config.model.alert.GradientGrainSizeMax
import hunoia.luno.config.model.alert.GradientGrainSizeMin
import hunoia.luno.config.model.alert.GradientShape
import hunoia.luno.config.model.alert.gradientAngleOf
import hunoia.luno.config.model.alert.gradientDitherOf
import hunoia.luno.config.model.alert.gradientEasingOf
import hunoia.luno.config.model.alert.gradientGrainContrastOf
import hunoia.luno.config.model.alert.gradientGrainOf
import hunoia.luno.config.model.alert.gradientGrainSizeOf
import hunoia.luno.config.model.alert.gradientShapeOf
import hunoia.luno.config.model.alert.withGradientAngle
import hunoia.luno.config.model.alert.withGradientDither
import hunoia.luno.config.model.alert.withGradientEasing
import hunoia.luno.config.model.alert.withGradientGrain
import hunoia.luno.config.model.alert.withGradientGrainContrast
import hunoia.luno.config.model.alert.withGradientGrainSize
import hunoia.luno.config.model.alert.withGradientShape
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBackgroundSettingsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `defaults are solid follow theme`() {
        val settings = PageBackgroundSettings()
        assertEquals(PageBackgroundMode.Solid, settings.mode)
        assertEquals(null, settings.paletteId)
        assertEquals(0, settings.colorIndex)
        assertEquals(60, settings.strength)
        assertEquals(100, settings.themeAdapt)
        assertEquals(0, settings.blurDp)
        assertEquals(100, settings.listOpacity)
    }

    @Test
    fun `old appearance payload keeps default background`() {
        val decoded = json.decodeFromString<UiAppearanceSettings>("{}")
        assertEquals(PageBackgroundSettings(), decoded.background)
    }

    @Test
    fun `background round-trips`() {
        val source = UiAppearanceSettings(
            background = PageBackgroundSettings(
                mode = PageBackgroundMode.Gradient,
                paletteId = "builtin_nord",
                colorIndex = 2,
                strength = 80,
                themeAdapt = 40,
                imagePath = "/tmp/bg.img",
                blurDp = 12,
                listOpacity = 70,
            ),
        )
        val decoded = json.decodeFromString<UiAppearanceSettings>(json.encodeToString(source))
        assertEquals(source.background, decoded.background)
    }

    @Test
    fun `strength theme adapt blur and list opacity clamp`() {
        val settings = PageBackgroundSettings()
        assertEquals(PageBackgroundMinStrength, settings.withStrength(-5).strength)
        assertEquals(PageBackgroundMaxStrength, settings.withStrength(200).strength)
        assertEquals(PageBackgroundMinThemeAdapt, settings.withThemeAdapt(-1).themeAdapt)
        assertEquals(PageBackgroundMaxThemeAdapt, settings.withThemeAdapt(150).themeAdapt)
        assertEquals(PageBackgroundMinBlurDp, settings.withBlurDp(-1).blurDp)
        assertEquals(PageBackgroundMaxBlurDp, settings.withBlurDp(99).blurDp)
        assertEquals(PageBackgroundMinListOpacity, settings.withListOpacity(-1).listOpacity)
        assertEquals(PageBackgroundMaxListOpacity, settings.withListOpacity(200).listOpacity)
    }

    @Test
    fun `gradient angle normalizes to one turn`() {
        assertEquals(0, normalizeGradientAngle(0))
        assertEquals(359, normalizeGradientAngle(-1))
        assertEquals(0, normalizeGradientAngle(360))
        assertEquals(45, normalizeGradientAngle(765))
    }

    @Test
    fun `library gradient angle falls back to default and clamps overrides`() {
        val library = AlertLibrary()
        assertEquals(PageBackgroundDefaultGradientAngle, library.gradientAngleOf("builtin_nord"))

        val updated = library.withGradientAngle("builtin_nord", -10)
        assertEquals(350, updated.gradientAngleOf("builtin_nord"))
        assertTrue(updated.gradientAngles.containsKey("builtin_nord"))
    }

    @Test
    fun `library gradient shape falls back to linear and stores overrides`() {
        val library = AlertLibrary()
        assertEquals(GradientShape.Linear, library.gradientShapeOf("builtin_nord"))

        val updated = library.withGradientShape("builtin_nord", GradientShape.Radial)
        assertEquals(GradientShape.Radial, updated.gradientShapeOf("builtin_nord"))
        assertTrue(updated.gradientShapes.containsKey("builtin_nord"))
    }

    @Test
    fun `library gradient easing dither and grain fall back to defaults and clamp`() {
        val library = AlertLibrary()
        assertEquals(GradientEasing.Linear, library.gradientEasingOf("builtin_nord"))
        assertEquals(false, library.gradientDitherOf("builtin_nord"))
        assertEquals(0, library.gradientGrainOf("builtin_nord"))
        assertEquals(GradientGrainSizeDefault, library.gradientGrainSizeOf("builtin_nord"))
        assertEquals(GradientGrainContrastDefault, library.gradientGrainContrastOf("builtin_nord"))

        val updated = library
            .withGradientEasing("builtin_nord", GradientEasing.Smooth)
            .withGradientDither("builtin_nord", true)
            .withGradientGrain("builtin_nord", 150)
            .withGradientGrainSize("builtin_nord", 99)
            .withGradientGrainContrast("builtin_nord", -5)
        assertEquals(GradientEasing.Smooth, updated.gradientEasingOf("builtin_nord"))
        assertTrue(updated.gradientDitherOf("builtin_nord"))
        assertEquals(100, updated.gradientGrainOf("builtin_nord"))
        assertEquals(GradientGrainSizeMax, updated.gradientGrainSizeOf("builtin_nord"))
        assertEquals(0, updated.gradientGrainContrastOf("builtin_nord"))

        val clampedLow = library
            .withGradientGrainSize("builtin_nord", 0)
            .withGradientGrainContrast("builtin_nord", 150)
        assertEquals(GradientGrainSizeMin, clampedLow.gradientGrainSizeOf("builtin_nord"))
        assertEquals(GradientGrainContrastMax, clampedLow.gradientGrainContrastOf("builtin_nord"))
    }
}
