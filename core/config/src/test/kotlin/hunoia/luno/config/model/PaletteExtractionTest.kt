package hunoia.luno.config.model

import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.hsvToArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 自动取色排序：面积降序 → 去近色 → 滤近黑 / 近白 → 截上限。 */
class PaletteExtractionTest {

    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun `orders by population descending`() {
        val result = rankExtractedSwatches(
            listOf(
                ExtractedSwatch(blue, 10),
                ExtractedSwatch(red, 100),
                ExtractedSwatch(green, 50),
            ),
        )
        assertEquals(listOf(red, green, blue), result)
    }

    @Test
    fun `drops near duplicate colors keeping the larger`() {
        val result = rankExtractedSwatches(
            listOf(
                ExtractedSwatch(red, 100),
                ExtractedSwatch(0xFFFE0101.toInt(), 99),
                ExtractedSwatch(green, 50),
            ),
        )
        assertEquals(listOf(red, green), result)
    }

    @Test
    fun `filters near black and white when enough colors remain`() {
        val result = rankExtractedSwatches(
            listOf(
                ExtractedSwatch(black, 100),
                ExtractedSwatch(white, 90),
                ExtractedSwatch(red, 80),
                ExtractedSwatch(green, 70),
            ),
        )
        assertEquals(listOf(red, green), result)
    }

    @Test
    fun `keeps extremes when the image is only black and white`() {
        val result = rankExtractedSwatches(
            listOf(
                ExtractedSwatch(black, 100),
                ExtractedSwatch(white, 90),
            ),
        )
        assertTrue(result.contains(black))
        assertTrue(result.contains(white))
    }

    @Test
    fun `caps at palette max`() {
        val swatches = (0 until 14).map { index ->
            ExtractedSwatch(hsvToArgb(index * 25f, 1f, 1f), 100 - index)
        }
        val result = rankExtractedSwatches(swatches)
        assertEquals(AlertLimits.MaxPaletteColors, result.size)
    }

    @Test
    fun `empty candidates return empty`() {
        assertTrue(rankExtractedSwatches(emptyList()).isEmpty())
    }

    @Test
    fun `transparent candidates are ignored`() {
        val result = rankExtractedSwatches(
            listOf(
                ExtractedSwatch(0x00FF0000, 100),
                ExtractedSwatch(red, 10),
            ),
        )
        assertEquals(listOf(red), result)
        assertFalse(result.contains(0x00FF0000))
    }
}
