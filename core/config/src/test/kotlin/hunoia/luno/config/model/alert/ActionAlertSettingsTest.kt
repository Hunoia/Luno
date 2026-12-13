package hunoia.luno.config.model.alert

import hunoia.luno.config.defaults.GestureSettingsDefaults
import hunoia.luno.config.model.CometIndicator
import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.GlowIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.SwipeIndicator
import hunoia.luno.config.model.blankIndicatorPreset
import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 动作动效绑定：key 口径、条目不回退类型、清理，以及旧配置的默认值。 */
class ActionAlertSettingsTest {
    @Test
    fun `type and library bindings resolve independently`() {
        val settings =
            ActionAlertSettings(enabled = true)
                .withBinding(typeId = "system.back", entryId = null, presetId = "p1")
                .withBinding(typeId = null, entryId = "entry-1", presetId = "p2")

        assertEquals("p1", settings.presetFor("system.back", null))
        assertEquals("p2", settings.presetFor(null, "entry-1"))
        // 动作库引用只查条目；同类型的类型绑定不参与（互不回退）。
        assertEquals("p2", settings.presetFor("system.back", "entry-1"))
        assertNull(settings.presetFor(null, "missing"))
        assertNull(settings.presetFor("system.home", null))
    }

    @Test
    fun `null preset clears the binding`() {
        val settings =
            ActionAlertSettings()
                .withBinding(typeId = "system.back", entryId = null, presetId = "p1")
                .withBinding(typeId = "system.back", entryId = null, presetId = null)

        assertTrue(settings.bindings.isEmpty())
    }

    @Test
    fun `deleting a preset or entry removes the related bindings`() {
        val settings =
            ActionAlertSettings()
                .withBinding(typeId = "system.back", entryId = null, presetId = "p1")
                .withBinding(typeId = "system.home", entryId = null, presetId = "p1")
                .withBinding(typeId = null, entryId = "entry-1", presetId = "p2")

        val noP1 = settings.withoutPreset("p1")
        assertNull(noP1.presetFor("system.back", null))
        assertNull(noP1.presetFor("system.home", null))
        assertEquals("p2", noP1.presetFor(null, "entry-1"))

        val noEntry = settings.withoutEntry("entry-1")
        assertNull(noEntry.presetFor(null, "entry-1"))
        assertEquals("p1", noEntry.presetFor("system.back", null))
    }

    @Test
    fun `scales clamp to the shared ui ranges`() {
        assertEquals(0.5f, ActionAlertSettings(intensityPercent = 0).intensityScale)
        assertEquals(2f, ActionAlertSettings(intensityPercent = 999).intensityScale)
        assertEquals(0.25f, ActionAlertSettings(speedPercent = 0).speedScale)
        assertEquals(4f, ActionAlertSettings(speedPercent = 999).speedScale)
    }

    @Test
    fun `legacy config decodes to disabled and preset defaults to skip`() {
        val decoded = JsonSerializer.decodeFromString<FloatBallSettings>("{}")
        assertFalse(decoded.actionAlert.enabled)
        assertEquals(100, decoded.actionAlert.intensityPercent)
        assertTrue(decoded.actionAlert.bindings.isEmpty())

        val preset = JsonSerializer.decodeFromString<AlertPreset>("""{"id":"p","name":"n"}""")
        assertEquals(AlertPlaybackPolicy.Skip, preset.playbackPolicy)
    }

    @Test
    fun `lock and touch button moments default off and clean by preset`() {
        val decoded = JsonSerializer.decodeFromString<FloatBallSettings>("{}")
        assertFalse(decoded.lockAlert.enabled)
        assertFalse(decoded.buttonAlert.enabled)
        assertTrue(decoded.buttonAlert.bindings.isEmpty())

        val touch =
            TouchButtonAlertSettings(enabled = true)
                .withBinding("b1", "p1")
                .withBinding("b2", "p1")
                .withBinding("b1", null)
        assertEquals(null, touch.presetFor("b1"))
        assertEquals("p1", touch.presetFor("b2"))
        assertTrue(touch.withoutPreset("p1").bindings.isEmpty())
        assertTrue(touch.retainButtons(setOf("b2")).bindings.keys == setOf("b2"))
    }

    @Test
    fun `swipe indicator defaults are off and clamped`() {
        val settings = GestureSettings()
        assertFalse(settings.swipeIndicator.enabled)
        assertTrue(settings.swipeIndicator.presets.isEmpty())
        assertNull(settings.swipeIndicator.selectedPreset())

        val preset = blankIndicatorPreset(IndicatorFamily.Fluid, "P", "p")
        assertEquals(
            GestureSettingsDefaults.SwipeIndicatorSizePercent,
            preset.effectiveSizePercent,
        )
        assertEquals(75, preset.copy(sizePercent = 0).effectiveSizePercent)
        assertEquals(150, preset.copy(sizePercent = 999).effectiveSizePercent)
        assertEquals(0, preset.effectiveStrokeWidthDp)
        assertEquals(6, preset.copy(strokeWidthDp = 999).effectiveStrokeWidthDp)
        assertEquals(
            GestureSettingsDefaults.SwipeIndicatorMaxDragDp,
            preset.effectiveMaxDragDp,
        )
        assertEquals(24, preset.copy(maxDragDp = 0).effectiveMaxDragDp)
        assertEquals(120, preset.copy(maxDragDp = 999).effectiveMaxDragDp)
        assertEquals(20, preset.copy(opacityPercent = 0).effectiveOpacityPercent)
        assertEquals(100, preset.copy(opacityPercent = 999).effectiveOpacityPercent)
        assertEquals(1f, FluidIndicator().bouncePercent, 0.001f)
        assertEquals(0f, GlowIndicator().beamPercent, 0.001f)
        assertEquals(1f, CometIndicator().tailHeightPercent, 0.001f)

        val indicator = SwipeIndicator(
            enabled = true,
            presetId = "p",
            presets = listOf(preset),
        )
        assertTrue(indicator.playable)
        assertEquals("p", indicator.selectedPreset()?.id)
    }

    @Test
    fun `swipe indicator palette ref defaults empty and clears by id`() {
        val preset = blankIndicatorPreset(IndicatorFamily.Wave, "W", "w")
            .copy(paletteId = "custom_x")
        assertNull(blankIndicatorPreset(IndicatorFamily.Wave, "W", "w").paletteId)

        val indicator = SwipeIndicator(enabled = true, presets = listOf(preset))
        assertEquals("custom_x", indicator.presets.single().paletteId)
        assertNull(indicator.withoutPalette("custom_x").presets.single().paletteId)
        assertEquals("custom_x", indicator.withoutPalette("other").presets.single().paletteId)
    }

    @Test
    fun `swipe indicator random resolves saved presets and deletion falls back`() {
        val a = blankIndicatorPreset(IndicatorFamily.Fluid, "A", "a")
        val b = blankIndicatorPreset(IndicatorFamily.Wave, "B", "b")
        val random = SwipeIndicator(
            enabled = true,
            randomize = true,
            presets = listOf(a, b),
        )
        val picks = (0 until 20).map { seed -> random.resolvePreset(seed)?.id }.toSet()
        assertEquals(setOf("a", "b"), picks)

        val selected = SwipeIndicator(enabled = true, presetId = "b", presets = listOf(a, b))
        assertEquals("b", selected.selectedPreset()?.id)
        assertEquals("a", selected.withoutPreset("b").presetId)
        assertNull(SwipeIndicator(enabled = true).resolvePreset(seed = 1))
    }

    @Test
    fun `playback policy roundtrips`() {
        val preset =
            AlertPreset(
                id = "p",
                name = "n",
                playbackPolicy = AlertPlaybackPolicy.Queue,
            )
        val json = JsonSerializer.globalJson.encodeToString(preset)
        val decoded = JsonSerializer.decodeFromString<AlertPreset>(json)
        assertEquals(AlertPlaybackPolicy.Queue, decoded.playbackPolicy)
    }
}
