package hunoia.luno.ui.theme

import hunoia.luno.config.model.alert.GradientGrainContrastMax
import hunoia.luno.config.model.alert.GradientGrainSizeMax
import hunoia.luno.config.model.alert.GradientGrainSizeMin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 颗粒强度 / 大小 / 对比度映射与防色带参数（纯数值，不触发 Bitmap 生成）。 */
class GrainNoiseTest {

    @Test
    fun `grain alpha is zero at zero and reaches max at full`() {
        assertEquals(0f, GrainNoise.grainAlpha(0), 1e-6f)
        assertEquals(GrainNoise.MaxGrainAlpha, GrainNoise.grainAlpha(100), 1e-6f)
        assertEquals(GrainNoise.MaxGrainAlpha / 2f, GrainNoise.grainAlpha(50), 1e-6f)
    }

    @Test
    fun `grain alpha clamps out of range input`() {
        assertEquals(0f, GrainNoise.grainAlpha(-20), 1e-6f)
        assertEquals(GrainNoise.MaxGrainAlpha, GrainNoise.grainAlpha(999), 1e-6f)
    }

    @Test
    fun `grain stays visible at full strength without veiling color`() {
        // Overlay 灰度颗粒：满强度需在深/浅底都清晰可见（alpha ≥ 0.30），又不至于像二值 SrcOver 那样发脏。
        assertTrue(GrainNoise.MaxGrainAlpha in 0.30f..0.50f)
        assertTrue(GrainNoise.DitherAlpha in 0.005f..0.03f)
    }

    @Test
    fun `grain size clamps and scales tile size`() {
        assertEquals(GradientGrainSizeMin, GrainNoise.grainCellPx(-1))
        assertEquals(GradientGrainSizeMax, GrainNoise.grainCellPx(99))
        assertEquals(2, GrainNoise.grainCellPx(2))
        assertTrue(GrainNoise.grainTileSize(2) > GrainNoise.grainTileSize(1))
        assertEquals(0, GrainNoise.grainTileSize(3) % GrainNoise.grainCellPx(3))
    }

    @Test
    fun `grain contrast matrix scales noise around mid gray`() {
        val full = GrainNoise.grainContrastMatrix(GradientGrainContrastMax)
        assertEquals(1f, full[0], 1e-6f)
        assertEquals(0f, full[4], 1e-6f)

        val zero = GrainNoise.grainContrastMatrix(0)
        assertEquals(0f, zero[0], 1e-6f)
        assertEquals(128f, zero[4], 1e-6f)

        val half = GrainNoise.grainContrastMatrix(50)
        assertEquals(0.5f, half[0], 1e-6f)
        assertEquals(64f, half[4], 1e-6f)
    }
}
