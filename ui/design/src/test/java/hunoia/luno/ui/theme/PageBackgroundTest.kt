package hunoia.luno.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBackgroundTest {

    private fun toneOf(argb: Int): Double = Hct.fromInt(argb).tone

    @Test
    fun `strength zero falls back to page tone with no chroma`() {
        val page = 0xFFFEF7FF.toInt()
        val result = adaptedPageBackgroundColors(
            sourceArgb = listOf(0xFFFF0000.toInt()),
            pageArgb = page,
            dark = false,
            strength = 0,
        ).single()
        val hct = Hct.fromInt(result.toArgb())
        assertEquals(toneOf(page), hct.tone, 1.0)
        // 页面 tone 接近纯白 / 纯黑时，ARGB 往返会产生极小色度残差；只验「基本无色」。
        assertTrue("chroma ${hct.chroma} should be near zero", hct.chroma < 3.0)
    }

    @Test
    fun `gradient stops stay near page tone`() {
        val page = 0xFFFEF7FF.toInt()
        val tones = adaptedPageBackgroundColors(
            sourceArgb = listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt()),
            pageArgb = page,
            dark = false,
            strength = 100,
        ).map { toneOf(it.toArgb()) }
        tones.forEach { tone ->
            assertTrue("tone $tone should stay near page tone", tone in 88.0..100.0)
        }
    }

    @Test
    fun `zero angle runs left to right through the center`() {
        val (start, end) = gradientEndpoints(0, width = 200f, height = 100f)
        assertTrue(start.x < end.x)
        assertEquals(50f, start.y, 0.001f)
        assertEquals(50f, end.y, 0.001f)
    }

    @Test
    fun `ninety degree angle runs top to bottom through the center`() {
        val (start, end) = gradientEndpoints(90, width = 200f, height = 100f)
        assertTrue(start.y < end.y)
        assertEquals(100f, start.x, 0.001f)
        assertEquals(100f, end.x, 0.001f)
    }
}
