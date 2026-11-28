package hunoia.luno.gridpanel.internal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerChartModelTest {

    private fun p(at: Long, charging: Boolean) = PowerTimelinePoint(
        atMillis = at,
        levelPct = 50,
        charging = charging,
    )

    @Test
    fun `a charging stretch becomes its own run and never bleeds into unplugging`() {
        // 放电 → 充电 → 拔电放电：拔电后的第一段（p3→p4）必须仍是放电色。
        val runs = segmentRuns(
            listOf(
                p(0, charging = false),
                p(1, charging = false),
                p(2, charging = true),
                p(3, charging = true),
                p(4, charging = false),
            ),
        )
        assertEquals(listOf(0..2, 2..3, 3..4), runs)
    }

    @Test
    fun `adjacent runs share the boundary point so the line stays connected`() {
        val points = listOf(
            p(0, charging = false),
            p(1, charging = false),
            p(2, charging = true),
            p(3, charging = true),
        )
        val runs = segmentRuns(points)
        runs.zipWithNext().forEach { (left, right) ->
            assertEquals(left.last, right.first)
        }
    }

    @Test
    fun `a single charging sample between discharges does not recolor anything`() {
        val runs = segmentRuns(
            listOf(
                p(0, charging = false),
                p(1, charging = true),
                p(2, charging = false),
            ),
        )
        // 两段都不满足「两端都在充电」，所以只有一段连续的放电线。
        assertEquals(listOf(0..2), runs)
    }

    @Test
    fun `segment runs cover the whole curve`() {
        val points = List(9) { index -> p(index.toLong(), charging = index in 3..5) }
        val runs = segmentRuns(points)
        assertEquals(0, runs.first().first)
        assertEquals(points.lastIndex, runs.last().last)
        // 段与段之间不留空隙。
        runs.zipWithNext().forEach { (left, right) ->
            assertEquals(left.last, right.first)
        }
    }

    @Test
    fun `charging spans mark the shaded band only while charging`() {
        val spans = chargingSpans(
            listOf(
                p(0, charging = false),
                p(1, charging = true),
                p(2, charging = true),
                p(3, charging = false),
                p(4, charging = true),
            ),
        )
        assertEquals(listOf(1..2, 4..4), spans)
    }

    @Test
    fun `degenerate inputs produce nothing`() {
        assertTrue(segmentRuns(emptyList()).isEmpty())
        assertTrue(segmentRuns(listOf(p(0, charging = false))).isEmpty())
        assertTrue(chargingSpans(emptyList()).isEmpty())
    }

    @Test
    fun `two points are one run`() {
        val runs = segmentRuns(listOf(p(0, charging = false), p(1, charging = false)))
        assertEquals(listOf(0..1), runs)
    }
}
