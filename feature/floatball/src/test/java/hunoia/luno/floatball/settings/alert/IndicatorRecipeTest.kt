package hunoia.luno.floatball.settings.alert

import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.blankIndicatorPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 快速配方只写参数：必须保持目标族可播，Aurora 必须真的进光帘分支。 */
class IndicatorRecipeTest {
    @Test
    fun `every recipe keeps its target family playable`() {
        IndicatorRecipe.entries.forEach { recipe ->
            val base = blankIndicatorPreset(recipe.family, recipe.name, recipe.name)
            val applied = recipe.apply(base)
            assertTrue("${recipe.name} family", applied.family == recipe.family)
            assertTrue("${recipe.name} params", applied.paramsMatchFamily())
        }
    }

    @Test
    fun `aurora recipe enables the curtain branch`() {
        val base = blankIndicatorPreset(IndicatorFamily.Wave, "A", "a")
        val applied = IndicatorRecipe.Aurora.apply(base)
        assertTrue(applied.wave!!.verticalDrift > 0.25f)
    }

    @Test
    fun `only jelly keeps the fluid spring`() {
        fun fluid(recipe: IndicatorRecipe) = recipe.apply(blankIndicatorPreset(recipe.family, recipe.name, recipe.name)).fluid!!
        listOf(IndicatorRecipe.Pill, IndicatorRecipe.Droplet, IndicatorRecipe.Ribbon, IndicatorRecipe.Quiver)
            .forEach { recipe -> assertEquals("${recipe.name} bounce", 0f, fluid(recipe).bouncePercent, 0.001f) }
        assertEquals(1f, fluid(IndicatorRecipe.Jelly).bouncePercent, 0.001f)
    }

    @Test
    fun `laser is a beam and meteor has a thin tail`() {
        val laser = IndicatorRecipe.Laser
            .apply(blankIndicatorPreset(IndicatorFamily.Glow, "L", "l")).glow!!
        assertTrue("laser must use the beam branch", laser.beamPercent > 0.05f)

        val comet = IndicatorRecipe.Comet
            .apply(blankIndicatorPreset(IndicatorFamily.Comet, "C", "c")).comet!!
        val meteor = IndicatorRecipe.Meteor
            .apply(blankIndicatorPreset(IndicatorFamily.Comet, "M", "m")).comet!!
        assertTrue("meteor tail must be thinner than comet", meteor.tailHeightPercent < comet.tailHeightPercent)
        assertTrue("comet keeps a full-height tail", comet.tailHeightPercent > 0.9f)
    }

    @Test
    fun `glow has a core while halo stays pure`() {
        val glow = IndicatorRecipe.Glow
            .apply(blankIndicatorPreset(IndicatorFamily.Glow, "G", "g")).glow!!
        val halo = IndicatorRecipe.Halo
            .apply(blankIndicatorPreset(IndicatorFamily.Glow, "H", "h")).glow!!
        assertTrue("glow should show a core edge", glow.coreWidthPercent > 0f)
        assertEquals(0f, halo.coreWidthPercent, 0.001f)
    }
}
