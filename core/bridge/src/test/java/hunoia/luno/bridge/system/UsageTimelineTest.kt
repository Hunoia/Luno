package hunoia.luno.bridge.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTimelineTest {

    private fun event(at: Long, pkg: String, kind: UsageEventKind) = UsageEventPoint(atMillis = at, packageName = pkg, kind = kind)

    @Test
    fun `resume and pause fold into one clipped interval`() {
        val intervals = foldUsageEvents(
            events = listOf(
                event(1_000L, "a", UsageEventKind.ACTIVITY_RESUMED),
                event(3_000L, "a", UsageEventKind.ACTIVITY_PAUSED),
            ),
            sinceMillis = 2_000L,
            untilMillis = 10_000L,
        )
        assertEquals(
            listOf(UsageInterval("a", 2_000L, 3_000L, UsageActivityKind.FOREGROUND)),
            intervals,
        )
    }

    @Test
    fun `a second resume closes the previous foreground interval`() {
        val intervals = foldUsageEvents(
            events = listOf(
                event(1_000L, "a", UsageEventKind.ACTIVITY_RESUMED),
                event(4_000L, "a", UsageEventKind.ACTIVITY_RESUMED),
                event(6_000L, "a", UsageEventKind.ACTIVITY_PAUSED),
            ),
            sinceMillis = 0L,
            untilMillis = 10_000L,
        )
        assertEquals(
            listOf(
                UsageInterval("a", 1_000L, 4_000L, UsageActivityKind.FOREGROUND),
                UsageInterval("a", 4_000L, 6_000L, UsageActivityKind.FOREGROUND),
            ),
            intervals,
        )
    }

    @Test
    fun `foreground services are counted and closed by the last stop`() {
        val intervals = foldUsageEvents(
            events = listOf(
                event(1_000L, "music", UsageEventKind.FOREGROUND_SERVICE_START),
                event(2_000L, "music", UsageEventKind.FOREGROUND_SERVICE_START),
                event(5_000L, "music", UsageEventKind.FOREGROUND_SERVICE_STOP),
                event(9_000L, "music", UsageEventKind.FOREGROUND_SERVICE_STOP),
            ),
            sinceMillis = 0L,
            untilMillis = 10_000L,
        )
        assertEquals(
            listOf(
                UsageInterval("music", 1_000L, 9_000L, UsageActivityKind.FOREGROUND_SERVICE),
            ),
            intervals,
        )
    }

    @Test
    fun `open intervals close at the window end`() {
        val intervals = foldUsageEvents(
            events = listOf(
                event(1_000L, "a", UsageEventKind.ACTIVITY_RESUMED),
                event(1_500L, "b", UsageEventKind.FOREGROUND_SERVICE_START),
            ),
            sinceMillis = 0L,
            untilMillis = 8_000L,
        )
        assertEquals(2, intervals.size)
        assertTrue(intervals.all { it.endMillis == 8_000L })
    }

    @Test
    fun `invalid windows and blank packages are ignored`() {
        assertTrue(
            foldUsageEvents(
                events = listOf(event(1_000L, "a", UsageEventKind.ACTIVITY_RESUMED)),
                sinceMillis = 5_000L,
                untilMillis = 5_000L,
            ).isEmpty(),
        )
        assertTrue(
            foldUsageEvents(
                events = listOf(event(1_000L, "", UsageEventKind.ACTIVITY_RESUMED)),
                sinceMillis = 0L,
                untilMillis = 5_000L,
            ).isEmpty(),
        )
    }

    @Test
    fun `pause without resume does not invent an interval`() {
        assertTrue(
            foldUsageEvents(
                events = listOf(event(1_000L, "a", UsageEventKind.ACTIVITY_PAUSED)),
                sinceMillis = 0L,
                untilMillis = 5_000L,
            ).isEmpty(),
        )
    }
}
