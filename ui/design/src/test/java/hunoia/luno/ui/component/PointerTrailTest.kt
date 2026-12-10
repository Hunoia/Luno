package hunoia.luno.ui.component

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拖尾纯逻辑：按可见长度裁剪路径、速度缩放、停住后缓出收短。 */
class PointerTrailTest {
    private val history =
        mutableListOf(
            Offset(0f, 0f),
            Offset(10f, 0f),
            Offset(20f, 0f),
            Offset(30f, 0f),
        )

    @Test
    fun `visible points stop at the requested length`() {
        val points = visibleTrailPoints(history, 15f)
        assertEquals(Offset(0f, 0f), points.first())
        assertEquals(15f, points.last().x, 0.001f)
        assertEquals(15f, trailPathLength(points), 0.001f)
    }

    @Test
    fun `visible length longer than the path keeps all points`() {
        val points = visibleTrailPoints(history, 100f)
        assertEquals(history.size, points.size)
        assertEquals(30f, trailPathLength(points), 0.001f)
    }

    @Test
    fun `zero visible length draws nothing`() {
        assertTrue(visibleTrailPoints(history, 0f).isEmpty())
    }

    @Test
    fun `history trims from the tail only`() {
        trimTrailHistory(history, 15f)
        assertEquals(Offset(0f, 0f), history.first())
        assertTrue(trailPathLength(history) <= 15f)
        assertTrue(history.size >= 2)
    }

    @Test
    fun `target length grows with speed`() {
        val slow = trailTargetLength(80f, 50f)
        val fast = trailTargetLength(900f, 50f)
        assertTrue(slow < fast)
        assertEquals(50f, fast, 0.001f)
    }

    @Test
    fun `stop decay is monotonic and reaches zero`() {
        var length = 50f
        var previous = length
        repeat(80) {
            length = decayTrailLength(length, 5f)
            assertTrue(length <= previous)
            previous = length
        }
        assertEquals(0f, length, 0.001f)
    }

    @Test
    fun `zero dt does not shorten the trail`() {
        assertEquals(40f, decayTrailLength(40f, 0f), 0.001f)
    }

    @Test
    fun `smoothing keeps endpoints and removes the hard corner`() {
        val corner = listOf(Offset(0f, 0f), Offset(0f, 10f), Offset(10f, 10f))
        val smoothed = smoothTrailPoints(corner)
        assertEquals(corner.first(), smoothed.first())
        assertEquals(corner.last(), smoothed.last())
        assertTrue(smoothed.size > corner.size)
        assertTrue(Offset(0f, 10f) !in smoothed)
    }

    @Test
    fun `resampling produces even spacing and keeps the head`() {
        val points = listOf(Offset(0f, 0f), Offset(30f, 0f))
        val sampled = resampleTrailPoints(points, spacingPx = 10f, maxPoints = 10)
        assertEquals(4, sampled.size)
        assertEquals(0f, sampled[0].x, 0.001f)
        assertEquals(10f, sampled[1].x, 0.001f)
        assertEquals(20f, sampled[2].x, 0.001f)
        assertEquals(30f, sampled[3].x, 0.001f)
    }

    @Test
    fun `resampling respects the point cap`() {
        val points = listOf(Offset(0f, 0f), Offset(100f, 0f))
        val sampled = resampleTrailPoints(points, spacingPx = 10f, maxPoints = 5)
        assertEquals(5, sampled.size)
    }

    @Test
    fun `width and alpha taper toward the tail`() {
        assertEquals(1f, trailWidthAt(0f), 0.001f)
        assertTrue(trailWidthAt(0.5f) < trailWidthAt(0f))
        assertEquals(0f, trailWidthAt(1f), 0.001f)
        assertEquals(1f, trailAlphaAt(0f), 0.001f)
        assertEquals(0f, trailAlphaAt(1f), 0.001f)
    }

    @Test
    fun `user length scale is clamped to the supported range`() {
        assertEquals(50f, scaledTrailLength(50f, 1f), 0.001f)
        assertEquals(125f, scaledTrailLength(50f, 2.5f), 0.001f)
        assertEquals(25f, scaledTrailLength(50f, 0.1f), 0.001f)
    }
}
