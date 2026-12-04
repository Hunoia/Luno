package hunoia.luno.config.model.alert

import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 锁屏自包含 Cover 预设库：默认值、选择 / 随机、删除回落、参数族自洽。 */
class MomentAlertSettingsTest {

    private fun radial(id: String, name: String = id): CoverPreset = blankCoverPreset(CoverFamily.Radial, name, id)

    @Test
    fun `defaults are an empty disabled library`() {
        val lock = MomentAlertSettings()

        assertFalse(lock.enabled)
        assertFalse(lock.playable)
        assertTrue(lock.presets.isEmpty())
        assertNull(lock.selectedPreset())
        assertNull(lock.resolvePreset(seed = 1))
    }

    @Test
    fun `selected preset plays and random picks from the saved library`() {
        val a = radial("a")
        val b = radial("b")
        val lock = MomentAlertSettings(
            enabled = true,
            presetId = "a",
            presets = listOf(a, b),
        )

        assertTrue(lock.playable)
        assertEquals("a", lock.selectedPreset()?.id)
        assertEquals("a", lock.resolvePreset(seed = 1)?.id)

        val randomized = lock.copy(randomize = true)
        val picks = (0 until 20).map { seed -> randomized.resolvePreset(seed)?.id }.toSet()
        assertEquals(setOf("a", "b"), picks)
    }

    @Test
    fun `missing selected id falls back to the first playable preset`() {
        val lock = MomentAlertSettings(
            enabled = true,
            presetId = "missing",
            presets = listOf(radial("a"), radial("b")),
        )

        assertEquals("a", lock.selectedPreset()?.id)
        assertEquals("a", lock.resolvePreset(seed = 1)?.id)
    }

    @Test
    fun `deleting the selected preset selects the next one`() {
        val lock = MomentAlertSettings(
            enabled = true,
            presetId = "b",
            presets = listOf(radial("a"), radial("b"), radial("c")),
        )

        val next = lock.withoutPreset("b")
        assertEquals(listOf("a", "c"), next.presets.map { it.id })
        assertEquals("a", next.presetId)
        assertNull(next.withoutPreset("a").withoutPreset("c").presetId)
    }

    @Test
    fun `dirty presets are filtered and blank presets carry one family block`() {
        val dirty = radial("dirty").copy(family = CoverFamily.Wipe)
        val lock = MomentAlertSettings(enabled = true, presets = listOf(dirty))

        assertFalse(dirty.paramsMatchFamily())
        assertTrue(lock.playablePresets.isEmpty())
        assertFalse(lock.playable)

        CoverFamily.entries.forEach { family ->
            val preset = blankCoverPreset(family, family.name, family.name)
            assertTrue(family.name, preset.paramsMatchFamily())
            assertEquals(
                1,
                preset.let {
                    listOfNotNull(it.radial, it.wipe, it.bands, it.tiles, it.shards).size
                },
            )
        }
    }

    @Test
    fun `timing and strength read clamp to the ui ranges`() {
        val preset = radial("p").copy(baseMillis = 0, cycles = 99, intensityPercent = 999, speedPercent = 1)

        assertEquals(CoverPreset.BaseMillisMin, preset.effectiveBaseMillis)
        assertEquals(CoverPreset.CyclesMax, preset.effectiveCycles)
        assertEquals(2f, preset.intensityScale, 0.001f)
        assertEquals(0.25f, preset.speedScale, 0.001f)
    }

    @Test
    fun `library survives a json round trip`() {
        val lock = MomentAlertSettings(
            enabled = true,
            presetId = "p",
            randomize = true,
            presets = listOf(
                radial("p").copy(
                    wipe = null,
                    radial = RadialCover(innerRadius = 0.4f, spiralTurns = 2f),
                ),
            ),
        )

        val decoded = JsonSerializer.decodeFromString<MomentAlertSettings>(
            JsonSerializer.encodeToString(lock),
        )

        assertEquals(lock, decoded)
    }
}
