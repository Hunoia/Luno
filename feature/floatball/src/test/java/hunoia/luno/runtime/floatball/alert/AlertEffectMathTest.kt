package hunoia.luno.runtime.floatball.alert.host

import hunoia.luno.runtime.floatball.alert.envelopeAt
import hunoia.luno.runtime.floatball.alert.perimeterDist
import org.junit.Assert.assertEquals
import org.junit.Test

/** 到达动效纯计算的契约：包络首尾为 0、中段为 1；周长距离按环取最短。 */
class AlertEffectMathTest {
    @Test
    fun `envelope rises then falls to zero`() {
        assertEquals(0f, envelopeAt(now = 0f, totalMillis = 1000, share = 0.2f), 0.0001f)
        assertEquals(1f, envelopeAt(now = 500f, totalMillis = 1000, share = 0.2f), 0.0001f)
        assertEquals(0f, envelopeAt(now = 1000f, totalMillis = 1000, share = 0.2f), 0.0001f)
    }

    @Test
    fun `envelope clamps outside the window`() {
        assertEquals(0f, envelopeAt(now = -50f, totalMillis = 1000, share = 0.2f), 0.0001f)
        assertEquals(0f, envelopeAt(now = 1200f, totalMillis = 1000, share = 0.2f), 0.0001f)
    }

    @Test
    fun `perimeter distance wraps around zero`() {
        assertEquals(0.1f, perimeterDist(0.05f, 0.95f), 0.0001f)
        assertEquals(0.1f, perimeterDist(0.95f, 0.05f), 0.0001f)
        assertEquals(0f, perimeterDist(0.3f, 0.3f), 0.0001f)
    }
}
