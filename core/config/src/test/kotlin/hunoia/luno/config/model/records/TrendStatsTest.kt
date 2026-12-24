package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TrendStatsTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun at(day: Int, hour: Int = 9): Long = LocalDate.of(2026, 1, day)
        .atTime(hour, 0)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    private fun sample(day: Int, value: Double, hour: Int = 9) = EntrySample(atMillis = at(day, hour), value = value)

    private val today = LocalDate.of(2026, 1, 20).toEpochDay()

    @Test
    fun `empty samples has no data`() {
        val stats = entryFieldStats(emptyList(), target = 60.0, direction = EntryGoalDirection.LOWER_IS_BETTER, todayEpochDay = today, zone = zone)
        assertFalse(stats.hasData)
        assertNull(stats.latest)
        assertNull(stats.deltaFromPrevious)
        assertNull(stats.deltaFromSevenDays)
        assertNull(stats.distanceToTarget)
        assertNull(stats.goalReached)
    }

    @Test
    fun `single sample has no baseline`() {
        val stats = entryFieldStats(
            listOf(sample(20, 70.0)),
            target = 65.0,
            direction = EntryGoalDirection.LOWER_IS_BETTER,
            todayEpochDay = today,
            zone = zone,
        )
        assertTrue(stats.hasData)
        assertEquals(70.0, stats.latest!!, 0.0001)
        assertNull(stats.previous)
        assertNull(stats.deltaFromPrevious)
        assertNull(stats.deltaFromSevenDays)
        assertEquals(5.0, stats.distanceToTarget!!, 0.0001)
        assertFalse(stats.goalReached!!)
    }

    @Test
    fun `delta from previous uses the immediately preceding sample`() {
        val stats = entryFieldStats(
            listOf(sample(1, 72.0), sample(20, 70.5)),
            target = null,
            direction = EntryGoalDirection.NEUTRAL,
            todayEpochDay = today,
            zone = zone,
        )
        assertEquals(72.0, stats.previous!!, 0.0001)
        assertEquals(-1.5, stats.deltaFromPrevious!!, 0.0001)
    }

    @Test
    fun `seven day baseline is relative to today`() {
        // 今天 1/20；基线取 7 天前（1/13）及之前最后一条 = 1/13。
        val stats = entryFieldStats(
            listOf(
                sample(1, 80.0),
                sample(12, 75.0),
                sample(13, 74.0),
                sample(20, 72.0),
            ),
            target = null,
            direction = EntryGoalDirection.NEUTRAL,
            todayEpochDay = today,
            zone = zone,
        )
        assertEquals(74.0, stats.sevenDayBaseline!!, 0.0001)
        assertEquals(-2.0, stats.deltaFromSevenDays!!, 0.0001)
    }

    @Test
    fun `stale latest has no seven day baseline`() {
        // 最新记录已经是 10 天前；不能拿它自己当「7 天前」基线。
        val stats = entryFieldStats(
            listOf(sample(1, 80.0), sample(10, 75.0)),
            target = null,
            direction = EntryGoalDirection.NEUTRAL,
            todayEpochDay = today,
            zone = zone,
        )
        assertNull(stats.sevenDayBaseline)
        assertNull(stats.deltaFromSevenDays)
    }

    @Test
    fun `averages medians range and slope`() {
        val stats = entryFieldStats(
            listOf(sample(10, 1.0), sample(11, 2.0), sample(12, 3.0), sample(13, 4.0)),
            target = null,
            direction = EntryGoalDirection.NEUTRAL,
            todayEpochDay = today,
            zone = zone,
        )
        assertEquals(2.5, stats.average!!, 0.0001)
        assertEquals(2.5, stats.median!!, 0.0001)
        assertEquals(1.0, stats.min!!, 0.0001)
        assertEquals(4.0, stats.max!!, 0.0001)
        assertEquals(1.0, stats.slopePerDay!!, 0.0001)
        assertEquals(4, stats.sampleCount)
    }

    @Test
    fun `goal hit rate counts reached samples`() {
        val stats = entryFieldStats(
            listOf(sample(1, 70.0), sample(2, 60.0), sample(3, 65.0)),
            target = 65.0,
            direction = EntryGoalDirection.LOWER_IS_BETTER,
            todayEpochDay = today,
            zone = zone,
        )
        assertEquals(2.0 / 3.0, stats.goalHitRate!!, 0.0001)
        assertTrue(stats.goalReached!!)
    }

    @Test
    fun `epoch day helper follows zone`() {
        val utc = epochDayOf(at(20), ZoneId.of("UTC"))
        assertEquals(today, utc)
        assertTrue(hasEventOn(listOf(EntryEvent.of("e", ts = at(20), value = 1.0, day = utc)), utc, ZoneId.of("UTC")))
    }
}
