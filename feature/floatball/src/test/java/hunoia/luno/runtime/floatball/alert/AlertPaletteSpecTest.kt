package hunoia.luno.runtime.floatball.alert.host

import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.GradientMode
import hunoia.luno.runtime.floatball.alert.lerpArgb
import hunoia.luno.runtime.floatball.alert.sampleArgb
import hunoia.luno.runtime.floatball.alert.toSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多色取色的口径：默认**硬分段**（每段一个纯色）；其余模式按 [GradientMode] 在对应色彩空间插值
 * （相邻两色过渡、末色接回首色）。
 */
class AlertPaletteSpecTest {

    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()

    @Test
    fun `single color palette always returns the only color`() {
        assertEquals(red, sampleArgb(intArrayOf(red), 0f))
        assertEquals(red, sampleArgb(intArrayOf(red), 0.31f))
        assertEquals(red, sampleArgb(intArrayOf(red), 0.99f))
    }

    @Test
    fun `empty palette falls back to transparent`() {
        assertEquals(0, sampleArgb(intArrayOf(), 0.5f))
    }

    @Test
    fun `srgb sampling interpolates between adjacent colors`() {
        val colors = intArrayOf(red, green)
        // 2 色环：t = 0 / 0.5 正好落在两个色的顶点上；t = 0.25 是两色中点。
        assertEquals(red, sampleArgb(colors, 0f, GradientMode.Srgb))
        assertEquals(green, sampleArgb(colors, 0.5f, GradientMode.Srgb))
        assertEquals(0xFF808000.toInt(), sampleArgb(colors, 0.25f, GradientMode.Srgb))
        assertEquals(red, sampleArgb(colors, 1f, GradientMode.Srgb))
    }

    @Test
    fun `sampling wraps from the last color back to the first`() {
        val colors = intArrayOf(red, green, blue)
        // t = 0.75 → x = 2.25 → 蓝 75% / 红 25% 的过渡（环形，不是停在蓝）。
        assertEquals(0xFF4000BF.toInt(), sampleArgb(colors, 0.75f, GradientMode.Srgb))
    }

    @Test
    fun `sampling normalizes negative and out of range positions`() {
        val colors = intArrayOf(red, green)
        assertEquals(
            sampleArgb(colors, 0.25f, GradientMode.Srgb),
            sampleArgb(colors, -0.75f, GradientMode.Srgb),
        )
        assertEquals(
            sampleArgb(colors, 0.25f, GradientMode.Srgb),
            sampleArgb(colors, 5.25f, GradientMode.Srgb),
        )
    }

    @Test
    fun `hard bands pick one color per segment`() {
        val colors = intArrayOf(red, green, blue)
        // 3 段：0..0.333 红 / 0.333..0.666 绿 / 0.666..1 蓝。
        assertEquals(red, sampleArgb(colors, 0.1f))
        assertEquals(green, sampleArgb(colors, 0.5f))
        assertEquals(blue, sampleArgb(colors, 0.9f))
        assertEquals(red, sampleArgb(colors, 1f))
    }

    @Test
    fun `hard bands is the default and rides through to spec`() {
        val spec = AlertPalette(
            id = "t",
            name = "t",
            colors = listOf(red, green),
        ).toSpec()
        assertEquals(GradientMode.HardBands, spec.gradientMode)
    }

    @Test
    fun `linear light midpoint is brighter than srgb`() {
        val colors = intArrayOf(red, green)
        val srgb = sampleArgb(colors, 0.25f, GradientMode.Srgb)
        val linear = sampleArgb(colors, 0.25f, GradientMode.LinearLight)
        val srgbMid = (srgb ushr 8) and 0xFF
        val linearMid = (linear ushr 8) and 0xFF
        assertTrue("linear should be brighter: $srgbMid vs $linearMid", linearMid > srgbMid)
        assertEquals(0xFF, (linear ushr 24) and 0xFF)
    }

    @Test
    fun `oklab midpoint stays opaque and differs from srgb`() {
        val colors = intArrayOf(red, green)
        val mid = sampleArgb(colors, 0.25f, GradientMode.Oklab)
        assertEquals(0xFF, (mid ushr 24) and 0xFF)
        // Oklab 与 sRGB 是不同色彩空间：同一位置应得到不同的中间色（证明模式确实生效）。
        val srgb = sampleArgb(colors, 0.25f, GradientMode.Srgb)
        assertTrue("oklab should differ from srgb", mid != srgb)
    }

    @Test
    fun `hue ring walks through yellow between red and green`() {
        val colors = intArrayOf(red, green)
        // 红(0°) → 绿(120°) 的色相中点 = 黄(60°)：红绿高、蓝低。
        val mid = sampleArgb(colors, 0.25f, GradientMode.HueRing)
        val r = (mid ushr 16) and 0xFF
        val g = (mid ushr 8) and 0xFF
        val b = mid and 0xFF
        assertTrue("expected high red/green: r=$r g=$g", r > 180 && g > 180)
        assertTrue("expected low blue: $b", b < 80)
    }

    @Test
    fun `lerp walks each argb channel linearly`() {
        assertEquals(red, lerpArgb(red, green, 0f))
        assertEquals(green, lerpArgb(red, green, 1f))
        // 越界比例夹回 0..1，不产生溢出色。
        assertEquals(red, lerpArgb(red, green, -2f))
        assertEquals(green, lerpArgb(red, green, 3f))
    }

    @Test
    fun `spec truncates to palette max`() {
        val colors = List(AlertLimits.MaxPaletteColors + 2) { red }
        val spec = AlertPalette(
            id = "t",
            name = "t",
            colors = colors,
        ).toSpec()
        assertEquals(AlertLimits.MaxPaletteColors, spec.colors.size)
    }
}
