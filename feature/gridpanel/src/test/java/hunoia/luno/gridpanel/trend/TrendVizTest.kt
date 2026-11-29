package hunoia.luno.gridpanel.trend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendVizTest {
    @Test
    fun `band maps min average latest to 0 to 1`() {
        val geometry = trendBandGeometry(
            min = 10.0,
            max = 20.0,
            average = 15.0,
            latest = 18.0,
            target = null,
        )
        assertEquals(0f, geometry.average - 0.5f, 0.0001f)
        assertEquals(0.8f, geometry.latest, 0.0001f)
        assertNull(geometry.target)
    }

    @Test
    fun `flat series collapses to the center`() {
        val geometry = trendBandGeometry(
            min = 7.0,
            max = 7.0,
            average = 7.0,
            latest = 7.0,
            target = 8.0,
        )
        assertEquals(0.5f, geometry.average, 0.0001f)
        assertEquals(0.5f, geometry.latest, 0.0001f)
        assertEquals(0.5f, geometry.target!!, 0.0001f)
    }

    @Test
    fun `target outside the range is clamped`() {
        val geometry = trendBandGeometry(
            min = 10.0,
            max = 20.0,
            average = 15.0,
            latest = 12.0,
            target = 30.0,
        )
        assertEquals(1f, geometry.target!!, 0.0001f)
    }

    @Test
    fun `correlation fraction spans minus one to one`() {
        assertEquals(0f, trendCorrelationFraction(-1.0)!!, 0.0001f)
        assertEquals(0.5f, trendCorrelationFraction(0.0)!!, 0.0001f)
        assertEquals(1f, trendCorrelationFraction(1.0)!!, 0.0001f)
        assertEquals(0.85f, trendCorrelationFraction(0.7)!!, 0.0001f)
        assertNull(trendCorrelationFraction(null))
        assertNull(trendCorrelationFraction(Double.NaN))
    }

    @Test
    fun `gauge progress clamps and handles zero total`() {
        assertEquals(0.5f, trendGaugeProgress(3, 6), 0.0001f)
        assertEquals(1f, trendGaugeProgress(8, 6), 0.0001f)
        assertEquals(0f, trendGaugeProgress(1, 0), 0.0001f)
        assertEquals(0f, trendGaugeProgress(-1, 5), 0.0001f)
    }
}
