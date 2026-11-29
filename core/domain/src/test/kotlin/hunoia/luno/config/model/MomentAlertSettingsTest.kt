package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 锁屏自包含 Cover：默认值、旧绑定重置、时序夹取与试播颜色注入。 */
class MomentAlertSettingsTest {

    @Test
    fun `defaults are a single cover effect`() {
        val lock = MomentAlertSettings()

        assertFalse(lock.enabled)
        assertFalse(lock.playable)
        assertEquals(CoverMask.Circle, lock.cover.mask)
        assertEquals(MomentAlertSettings.BaseMillisDefault, lock.baseMillis)
        assertEquals(MomentAlertSettings.CyclesDefault, lock.cycles)
        assertEquals(100, lock.intensityPercent)
        assertEquals(100, lock.speedPercent)
        assertTrue(lock.color.colors.isEmpty())

        val preset = lock.toAlertPreset()
        val layer = preset.layers.single()
        assertEquals(AlertFamily.Cover, layer.family)
        assertEquals(lock.cover, layer.cover)
        assertEquals(lock.effectiveBaseMillis, layer.timing.baseMillis)
        assertEquals(lock.effectiveCycles, layer.timing.cycles)
    }

    @Test
    fun `legacy preset and random bindings are discarded on reset`() {
        val decoded = JsonSerializer.decodeFromString<MomentAlertSettings>(
            """{"enabled":true,"presetId":"p1","randomize":true}""",
        )

        assertTrue(decoded.enabled)
        assertEquals("p1", decoded.legacyPresetId)
        assertTrue(decoded.legacyRandomize)
        assertTrue(decoded.hasLegacyBinding)
        assertFalse(decoded.playable)

        val reset = decoded.withoutLegacy()
        assertFalse(reset.enabled)
        assertNull(reset.legacyPresetId)
        assertFalse(reset.legacyRandomize)
        assertFalse(reset.playable)
    }

    @Test
    fun `timing reads clamp to the ui ranges`() {
        assertEquals(
            MomentAlertSettings.BaseMillisMin,
            MomentAlertSettings(baseMillis = 0).effectiveBaseMillis,
        )
        assertEquals(
            MomentAlertSettings.BaseMillisMax,
            MomentAlertSettings(baseMillis = 99_999).effectiveBaseMillis,
        )
        assertEquals(
            MomentAlertSettings.CyclesMin,
            MomentAlertSettings(cycles = 0).effectiveCycles,
        )
        assertEquals(
            MomentAlertSettings.CyclesMax,
            MomentAlertSettings(cycles = 99).effectiveCycles,
        )

        val layer = MomentAlertSettings(baseMillis = 0, cycles = 99).toAlertPreset().layers.single()
        assertEquals(MomentAlertSettings.BaseMillisMin, layer.timing.baseMillis)
        assertEquals(MomentAlertSettings.CyclesMax, layer.timing.cycles)
    }

    @Test
    fun `preview fallback color only fills an empty color reference`() {
        val fallback = 0xFF00FF00.toInt()
        val plain = MomentAlertSettings().toAlertPreset(fallbackColor = fallback)
        assertEquals(listOf(fallback), plain.layers.single().color.colors)

        val withPalette = MomentAlertSettings(
            color = AlertColorRef(paletteId = "p"),
        ).toAlertPreset(fallbackColor = fallback)
        assertEquals("p", withPalette.layers.single().color.paletteId)
        assertTrue(withPalette.layers.single().color.colors.isEmpty())
    }
}
