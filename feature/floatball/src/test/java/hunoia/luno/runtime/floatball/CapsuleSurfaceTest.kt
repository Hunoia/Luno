package hunoia.luno.runtime.floatball

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [CapsuleSurface]：胶囊底色不透明度的换算。
 *
 * 规则（ui-guidelines §4.6 胶囊）：底色不透明度**只调底色**，文字 / 图标不跟着变淡；
 * 收起圆 / 行底色 / 形变面三处共用同一系数——否则同一颗胶囊里会出现「圆是实的、行是半透的」。
 */
class CapsuleSurfaceTest {

    @Test
    fun `opacity factor maps percent to zero and one`() {
        assertEquals(0f, CapsuleSurface.opacityFactor(0), 0.0001f)
        assertEquals(0.88f, CapsuleSurface.opacityFactor(88), 0.0001f)
        assertEquals(1f, CapsuleSurface.opacityFactor(100), 0.0001f)
    }

    @Test
    fun `opacity factor clamps out of range percent`() {
        // 手改数据 / 旧备份都走这里：越界夹取，不能产生负 alpha 或 > 1 的 alpha。
        assertEquals(0f, CapsuleSurface.opacityFactor(-10), 0.0001f)
        assertEquals(1f, CapsuleSurface.opacityFactor(180), 0.0001f)
    }

    @Test
    fun `surface alpha scales the accent alpha by the factor`() {
        assertEquals(0.88f, CapsuleSurface.surfaceAlpha(1f, 88), 0.0001f)
        assertEquals(0.44f, CapsuleSurface.surfaceAlpha(0.5f, 88), 0.0001f)
        assertEquals(0f, CapsuleSurface.surfaceAlpha(1f, 0), 0.0001f)
        assertEquals(1f, CapsuleSurface.surfaceAlpha(1f, 100), 0.0001f)
    }

    @Test
    fun `surface alpha never leaves the valid range`() {
        // 强调色自带 alpha 时按比例缩放，不覆盖（用户选的半透明色不被拉成不透明）。
        assertEquals(0.25f, CapsuleSurface.surfaceAlpha(0.5f, 50), 0.0001f)
        // 夹取：系数 × alpha 不会溢出 1。
        assertEquals(1f, CapsuleSurface.surfaceAlpha(1f, 100), 0.0001f)
    }
}
