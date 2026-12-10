package hunoia.luno.runtime.pointer

import androidx.compose.ui.geometry.Offset
import hunoia.luno.config.model.GestureSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** 指针移动映射：采样率无关、加速曲线单调、死区与零间隔安全。 */
class PointerMathTest {
    private val settings = GestureSettings.Pointer(sensitivityX = 1f, sensitivityY = 1f, acceleration = 0.8f)

    @Test
    fun `same total movement at different sample rates maps equally`() {
        // 60Hz：一帧走 20px；120Hz：两帧各走 10px、间隔减半。
        val single = pointerDragDelta(Offset(20f, 0f), elapsedMs = 16L, settings = settings)
        val first = pointerDragDelta(Offset(10f, 0f), elapsedMs = 8L, settings = settings)
        val second = pointerDragDelta(Offset(10f, 0f), elapsedMs = 8L, settings = settings)
        val split = first + second
        assertEquals(single.x, split.x, 0.001f)
        assertEquals(single.y, split.y, 0.001f)
    }

    @Test
    fun `faster movement accelerates more than linear`() {
        // 相同间隔下，位移越大，单位位移的光标放大倍数越高（加速曲线单调）。
        val slow = pointerDragDelta(Offset(4f, 0f), elapsedMs = 16L, settings = settings)
        val fast = pointerDragDelta(Offset(40f, 0f), elapsedMs = 16L, settings = settings)
        val slowRatio = slow.x / 4f
        val fastRatio = fast.x / 40f
        assertTrue("fast=$fastRatio should exceed slow=$slowRatio", fastRatio > slowRatio)
    }

    @Test
    fun `tiny movement stays in the dead zone`() {
        val delta = pointerDragDelta(Offset(0.05f, 0.05f), elapsedMs = 16L, settings = settings)
        assertEquals(Offset.Zero, delta)
    }

    @Test
    fun `zero elapsed time does not produce NaN`() {
        val delta = pointerDragDelta(Offset(12f, 0f), elapsedMs = 0L, settings = settings)
        assertTrue(delta.x.isFinite() && delta.y.isFinite())
        assertTrue(hypot(delta.x, delta.y) > 0f)
    }
}
