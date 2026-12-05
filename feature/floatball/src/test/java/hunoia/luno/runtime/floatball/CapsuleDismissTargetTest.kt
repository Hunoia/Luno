package hunoia.luno.runtime.floatball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收起球「拖到底部删除」目标的纯几何：命中 = 圆心距离 ≤ 半径 × [CapsuleDismissTarget.HIT_SLOP]。
 * 只测坐标口径，不依赖窗口 / 屏幕。
 */
class CapsuleDismissTargetTest {

    private val density = 3f
    private val screenW = 1080
    private val screenH = 2400

    private val cx = CapsuleDismissTarget.centerX(screenW)
    private val cy = CapsuleDismissTarget.centerY(screenH, density)
    private val radius = CapsuleDismissTarget.radiusPx(density)

    @Test
    fun `target circle center hits`() {
        assertTrue(CapsuleDismissTarget.contains(cx, cy, screenW, screenH, density))
    }

    @Test
    fun `hit tolerates the visual edge plus slop`() {
        val inside = radius * (CapsuleDismissTarget.HIT_SLOP - 0.05f)
        assertTrue(CapsuleDismissTarget.contains(cx + inside, cy, screenW, screenH, density))
    }

    @Test
    fun `beyond slop misses`() {
        val outside = radius * (CapsuleDismissTarget.HIT_SLOP + 0.05f)
        assertFalse(CapsuleDismissTarget.contains(cx + outside, cy, screenW, screenH, density))
    }

    @Test
    fun `nan coordinates never hit`() {
        assertFalse(CapsuleDismissTarget.contains(Float.NaN, cy, screenW, screenH, density))
        assertFalse(CapsuleDismissTarget.contains(cx, Float.NaN, screenW, screenH, density))
    }

    @Test
    fun `target sits above the bottom margin`() {
        // 圆心 + 半径 = 屏幕底边 - 底部避让：视觉圆与手势条之间留出间距。
        val margin = CapsuleDismissTarget.BOTTOM_MARGIN_DP * density
        assertEquals(screenH - margin, cy + radius, 0.5f)
    }

    @Test
    fun `target is horizontally centered`() {
        assertEquals(screenW / 2f, cx, 0.001f)
    }
}
