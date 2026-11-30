package hunoia.luno.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBackgroundTest {

    private fun toneOf(argb: Int): Double = Hct.fromInt(argb).tone

    @Test
    fun `theme adapt 100 pulls tone to page tone`() {
        val page = 0xFFFEF7FF.toInt()
        val result = adaptedPageBackgroundColors(
            sourceArgb = listOf(0xFFFF0000.toInt()),
            pageArgb = page,
            dark = false,
            themeAdapt = 100,
        ).single()
        val hct = Hct.fromInt(result.toArgb())
        assertEquals(toneOf(page), hct.tone, 1.0)
    }

    @Test
    fun `theme adapt 0 keeps source tone and clamped chroma`() {
        val page = 0xFFFEF7FF.toInt()
        val source = 0xFFFF0000.toInt()
        val result = adaptedPageBackgroundColors(
            sourceArgb = listOf(source),
            pageArgb = page,
            dark = false,
            themeAdapt = 0,
        ).single()
        val hct = Hct.fromInt(result.toArgb())
        assertEquals(toneOf(source), hct.tone, 1.0)
        // 饱和度固定封顶 40，不再由任何滑杆缩放。
        assertEquals(40.0, hct.chroma, 1.5)
    }

    @Test
    fun `gradient stops stay near page tone at full adapt`() {
        val page = 0xFFFEF7FF.toInt()
        val tones = adaptedPageBackgroundColors(
            sourceArgb = listOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt()),
            pageArgb = page,
            dark = false,
            themeAdapt = 100,
        ).map { toneOf(it.toArgb()) }
        tones.forEach { tone ->
            assertTrue("tone $tone should stay near page tone", tone in 88.0..100.0)
        }
    }

    @Test
    fun `background scrim alpha inverts strength`() {
        assertEquals(1f, backgroundScrimAlpha(0), 0.001f)
        assertEquals(0.4f, backgroundScrimAlpha(60), 0.001f)
        assertEquals(0f, backgroundScrimAlpha(100), 0.001f)
        assertEquals(1f, backgroundScrimAlpha(-20), 0.001f)
        assertEquals(0f, backgroundScrimAlpha(200), 0.001f)
    }

    @Test
    fun `image tint caps at full theme adapt`() {
        assertEquals(0f, imageTintAlpha(0), 0.001f)
        assertEquals(MaxImageTintAlpha * 0.6f, imageTintAlpha(60), 0.001f)
        assertEquals(MaxImageTintAlpha, imageTintAlpha(100), 0.001f)
        assertEquals(MaxImageTintAlpha, imageTintAlpha(500), 0.001f)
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
