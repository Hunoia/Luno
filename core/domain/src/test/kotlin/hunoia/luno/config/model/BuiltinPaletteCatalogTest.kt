package hunoia.luno.config.model

import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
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
    fun `builtin palettes keep varied color counts and both sampling modes`() {
        val solid = BuiltinAlertPalettes.all.filterNot { it.rainbow }
        assertTrue(
            "色数至少要出现 3 种不同值，避免退回全部 5 色",
            solid.map { it.colors.size }.distinct().size >= 3,
        )
        assertTrue("至少要有一套硬分段色卡", solid.any { it.hardBands })
        assertTrue("至少要有一套渐变色卡", solid.any { !it.hardBands })
    }

    @Test
    fun `gradient and hard palettes stay in usable color ranges`() {
        BuiltinAlertPalettes.all.filterNot { it.rainbow }.forEach { palette ->
            val range = if (palette.hardBands) 3..6 else 3..8
            assertTrue("${palette.id} 色数 ${palette.colors.size}", palette.colors.size in range)
            assertEquals(
                "${palette.id} 存在重复色",
                palette.colors.size,
                palette.colors.toSet().size,
            )
            palette.colors.forEach { color ->
                assertEquals("${palette.id} 颜色必须不透明", 0xFF, (color ushr 24) and 0xFF)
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
