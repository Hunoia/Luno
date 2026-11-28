package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 内置灵感库：id 唯一、色数合法、分类齐全、不混入自定义。 */
class BuiltinPaletteCatalogTest {

    @Test
    fun `all builtin ids are unique`() {
        val ids = BuiltinAlertPalettes.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `extra catalog adds thirty palettes`() {
        assertEquals(30, builtinExtraPalettes().size)
        assertEquals(16 + 30 + 1, BuiltinAlertPalettes.all.size)
    }

    @Test
    fun `every builtin palette has 1 to max colors`() {
        BuiltinAlertPalettes.all.forEach { palette ->
            assertTrue(palette.id, palette.name.isNotBlank())
            if (!palette.rainbow) {
                assertTrue(palette.id, palette.colors.isNotEmpty())
                assertTrue(palette.id, palette.colors.size <= AlertLimits.MaxPaletteColors)
            }
        }
    }

    @Test
    fun `extra palettes are categorized`() {
        builtinExtraPalettes().forEach { palette ->
            val category = categoryOf(palette)
            assertNotEquals(palette.id, PaletteCategory.Custom, category)
            assertNotEquals(palette.id, PaletteCategory.Terminal, category)
        }
    }

    @Test
    fun `custom and rainbow categories are derived`() {
        assertEquals(PaletteCategory.Rainbow, categoryOf(BuiltinAlertPalettes.Rainbow))
        assertEquals(
            PaletteCategory.Custom,
            categoryOf(AlertPalette(id = "custom_x", name = "x", colors = listOf(1))),
        )
        assertEquals(
            PaletteCategory.Terminal,
            categoryOf(BuiltinAlertPalettes.CatppuccinMocha),
        )
    }
}
