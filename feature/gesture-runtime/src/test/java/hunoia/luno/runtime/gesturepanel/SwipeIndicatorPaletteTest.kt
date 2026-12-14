package hunoia.luno.runtime.gesturepanel

import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 滑动指示的调色板解析：彩虹、空表、透明占位与库查找。 */
class SwipeIndicatorPaletteTest {
    @Test
    fun `rainbow palette resolves to the full ring`() {
        assertEquals(
            AlertLimits.MaxPaletteColors,
            BuiltinAlertPalettes.Rainbow.indicatorColorArgb().size,
        )
    }

    @Test
    fun `missing palette resolves empty so the snapshot can take over`() {
        assertTrue((null as AlertPalette?).indicatorColorArgb().isEmpty())
        assertTrue(AlertLibrary().indicatorPaletteArgb("missing").isEmpty())
    }

    @Test
    fun `transparent placeholders are dropped`() {
        val palette = AlertPalette(
            id = "custom_x",
            name = "x",
            colors = listOf(0, 0xFF112233.toInt(), 0),
        )
        assertEquals(listOf(0xFF112233.toInt()), palette.indicatorColorArgb())
    }

    @Test
    fun `library lookup sees built-in and custom palettes`() {
        val custom = AlertPalette(id = "custom_x", name = "x", colors = listOf(0xFF445566.toInt()))
        val library = AlertLibrary(palettes = listOf(custom))
        assertEquals(
            listOf(0xFF445566.toInt()),
            library.indicatorPaletteArgb("custom_x"),
        )
        assertTrue(library.indicatorPaletteArgb(BuiltinAlertPalettes.Rainbow.id).isNotEmpty())
    }
}
