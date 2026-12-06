package hunoia.luno.runtime.floatball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CapsuleGeometry] 的数值行为：顶边夹安全区、贴边外移、拖动夹取、过中线换边。
 *
 * 用固定屏尺寸与安全区做断言，把「收起圆是行高正圆、不越状态栏 / 导航栏」这条 UI 硬约束
 * 从注释变成可跑的测试。
 */
class CapsuleGeometryTest {

    private val bounds = BallBounds(minX = 0f, maxX = 900f, minY = 50f, maxY = 1850f)

    @Test
    fun topClampsToSafeArea() {
        assertEquals(100, CapsuleGeometry.collapsedTopPx(100f, 0f, bounds))
        // 键盘抬升：100 − 30 = 70
        assertEquals(70, CapsuleGeometry.collapsedTopPx(100f, 30f, bounds))
        // 抬到越过上界：夹到安全区顶 50
        assertEquals(50, CapsuleGeometry.collapsedTopPx(0f, 100f, bounds))
        // 落点超过下界：夹到底 1850
        assertEquals(1850, CapsuleGeometry.collapsedTopPx(3000f, 0f, bounds))
    }

    @Test
    fun leftRespectsSideAndEdgeOffset() {
        assertEquals(900, CapsuleGeometry.collapsedLeftPx(1000, 100, sideRight = true, edgeOffsetPx = 0f))
        assertEquals(880, CapsuleGeometry.collapsedLeftPx(1000, 100, sideRight = true, edgeOffsetPx = 20f))
        assertEquals(20, CapsuleGeometry.collapsedLeftPx(1000, 100, sideRight = false, edgeOffsetPx = 20f))
    }

    @Test
    fun dragClampsToBounds() {
        assertEquals(450, CapsuleGeometry.dragLeftPx(500f, 100, bounds))
        assertEquals(900, CapsuleGeometry.dragLeftPx(5000f, 100, bounds))
        assertEquals(0, CapsuleGeometry.dragLeftPx(-50f, 100, bounds))
        assertEquals(50, CapsuleGeometry.dragTopPx(0f, 100, bounds))
    }

    @Test
    fun sideFlipsAtScreenCenter() {
        assertTrue(CapsuleGeometry.sideRightForCenter(600f, 1000))
        assertFalse(CapsuleGeometry.sideRightForCenter(400f, 1000))
    }
}
