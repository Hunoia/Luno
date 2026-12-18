package hunoia.luno.config.model.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 共享渐变数学：缓动、首尾跨度 vs 环形采样、色标生成。 */
class GradientMathTest {
    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test
    fun `easing endpoints stay pinned`() {
        GradientEasing.entries.forEach { easing ->
            assertEquals(0f, applyGradientEasing(easing, 0f), 1e-6f)
            assertEquals(1f, applyGradientEasing(easing, 1f), 1e-6f)
        }
    }

    @Test
    fun `smooth and ease curves bend midpoint`() {
        assertEquals(0.5f, applyGradientEasing(GradientEasing.Smooth, 0.5f), 1e-6f)
        assertEquals(0.25f, applyGradientEasing(GradientEasing.EaseIn, 0.5f), 1e-6f)
        assertEquals(0.75f, applyGradientEasing(GradientEasing.EaseOut, 0.5f), 1e-6f)
    }

    @Test
    fun `span sampling keeps first and last colors without wrap`() {
        val colors = intArrayOf(red, green, blue)
        assertEquals(red, sampleGradientSpanArgb(colors, 0f, GradientMode.Srgb))
        assertEquals(blue, sampleGradientSpanArgb(colors, 1f, GradientMode.Srgb))
        assertEquals(green, sampleGradientSpanArgb(colors, 0.5f, GradientMode.Srgb))
    }

    @Test
    fun `ring sampling wraps back to first color`() {
        val colors = intArrayOf(red, green, blue)
        assertEquals(red, sampleGradientArgb(colors, 1f, GradientMode.Srgb))
    }

    @Test
    fun `gradient stops sample by mode and ring flag`() {
        val colors = listOf(red, green, blue)
        val span = gradientStops(colors, GradientMode.Srgb, samples = 3)
        assertEquals(listOf(red, green, blue), span)
        val hard = gradientStops(colors, GradientMode.HardBands, samples = 64)
        assertEquals(colors, hard)
    }

    @Test
    fun `easing changes local interpolation`() {
        val colors = intArrayOf(red, green)
        val linear = sampleGradientArgb(colors, 0.125f, GradientMode.Srgb, GradientEasing.Linear)
        val easeIn = sampleGradientArgb(colors, 0.125f, GradientMode.Srgb, GradientEasing.EaseIn)
        assertNotEquals(linear, easeIn)
    }
}
