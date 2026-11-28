package hunoia.luno.gridpanel.internal

import hunoia.luno.bridge.system.UsageActivityKind
import hunoia.luno.bridge.system.UsageInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerTimelineModelTest {

    private fun row(pkg: String, power: Float) = PowerRow(
        uid = 0,
        stableKey = "pkg:$pkg",
        userId = 0,
        label = pkg,
        packageName = pkg,
        isSystem = false,
        powerMah = power,
        sharePct = power,
    )

    private fun interval(pkg: String, start: Long, end: Long, fgs: Boolean = false) = UsageInterval(
        packageName = pkg,
        startMillis = start,
        endMillis = end,
        kind = if (fgs) UsageActivityKind.FOREGROUND_SERVICE else UsageActivityKind.FOREGROUND,
    )

    private val minute = 60_000L
    private val hour = 60 * minute

    /** 均匀切 [count] 格，覆盖 `[0, spanMs)`。 */
    private fun windows(count: Int, spanMs: Long = 60 * minute) = powerBucketWindows(0L, spanMs, spanMs / count)

    @Test
    fun `each bucket only carries candidates active inside it`() {
        val buckets = buildPowerTimelineBuckets(
            windows = windows(3),
            candidates = listOf(row("a", 100f), row("b", 50f), row("c", 10f)),
            intervals = listOf(
                interval("a", 0L, 10 * minute),
                interval("b", 30 * minute, 40 * minute),
                interval("c", 50 * minute, 60 * minute),
            ),
            maxAppsPerBucket = 2,
        )
        assertEquals(3, buckets.size)
        assertEquals(listOf("a"), buckets[0].apps.map { it.packageName })
        assertEquals(listOf("b"), buckets[1].apps.map { it.packageName })
        assertEquals(listOf("c"), buckets[2].apps.map { it.packageName })
    }

    @Test
    fun `an interval spanning buckets appears in every overlapped bucket`() {
        val buckets = buildPowerTimelineBuckets(
            windows = windows(3),
            candidates = listOf(row("a", 100f)),
            intervals = listOf(interval("a", 0L, 50 * minute)),
            maxAppsPerBucket = 1,
        )
        assertEquals(listOf("a", "a", "a"), buckets.map { it.apps.single().packageName })
    }

    @Test
    fun `apps are ordered by total power not by activity time`() {
        val buckets = buildPowerTimelineBuckets(
            windows = windows(1),
            candidates = listOf(row("heavy", 200f), row("light", 10f)),
            intervals = listOf(
                interval("light", 0L, 50 * minute),
                interval("heavy", 0L, 5 * minute),
            ),
            maxAppsPerBucket = 2,
        )
        assertEquals(listOf("heavy", "light"), buckets.single().apps.map { it.packageName })
    }

    @Test
    fun `foreground service intervals count as active`() {
        val buckets = buildPowerTimelineBuckets(
            windows = windows(1),
            candidates = listOf(row("music", 80f)),
            intervals = listOf(interval("music", 10 * minute, 20 * minute, fgs = true)),
            maxAppsPerBucket = 1,
        )
        assertEquals("music", buckets.single().apps.single().packageName)
    }

    @Test
    fun `inactive and unknown packages never appear`() {
        val buckets = buildPowerTimelineBuckets(
            windows = windows(1),
            candidates = listOf(row("a", 100f)),
            intervals = listOf(interval("b", 0L, 30 * minute)),
            maxAppsPerBucket = 1,
        )
        assertTrue(buckets.single().apps.isEmpty())
    }

    @Test
    fun `empty inputs produce no buckets`() {
        assertTrue(
            buildPowerTimelineBuckets(
                windows = windows(3),
                candidates = listOf(row("a", 1f)),
                intervals = emptyList(),
                maxAppsPerBucket = 2,
            ).isEmpty(),
        )
        assertTrue(
            buildPowerTimelineBuckets(
                windows = emptyList(),
                candidates = listOf(row("a", 1f)),
                intervals = listOf(interval("a", 0L, 10 * minute)),
                maxAppsPerBucket = 2,
            ).isEmpty(),
        )
        assertTrue(
            buildPowerTimelineBuckets(
                windows = windows(1),
                candidates = listOf(row("a", 1f)),
                intervals = listOf(interval("a", 0L, 10 * minute)),
                maxAppsPerBucket = 0,
            ).isEmpty(),
        )
    }

    @Test
    fun `max apps per bucket caps the column`() {
        val buckets = buildPowerTimelineBuckets(
            windows = windows(1),
            candidates = listOf(row("a", 100f), row("b", 50f), row("c", 10f)),
            intervals = listOf(
                interval("a", 0L, 10 * minute),
                interval("b", 0L, 10 * minute),
                interval("c", 0L, 10 * minute),
            ),
            maxAppsPerBucket = 2,
        )
        assertEquals(listOf("a", "b"), buckets.single().apps.map { it.packageName })
    }

    // ---- 时段阶梯 ----

    @Test
    fun `bucket duration comes from a round ladder`() {
        assertEquals(2 * hour, powerBucketDuration(24 * hour, 12))
        assertEquals(3 * hour, powerBucketDuration(24 * hour, 8))
        assertEquals(4 * hour, powerBucketDuration(24 * hour, 6))
        assertEquals(hour, powerBucketDuration(9 * hour, 12))
        assertEquals(3 * hour, powerBucketDuration(30 * hour, 12))
        assertEquals(15 * minute, powerBucketDuration(2 * hour, 12))
        assertEquals(24 * hour, powerBucketDuration(24 * hour, 1))
        assertEquals(0L, powerBucketDuration(0L, 12))
    }

    @Test
    fun `windows are right aligned and the oldest one is clipped`() {
        val windows = powerBucketWindows(
            rangeStart = 5 * minute,
            rangeEnd = 60 * minute,
            bucketMs = 20 * minute,
        )
        assertEquals(3, windows.size)
        assertEquals(5 * minute, windows.first().startMillis)
        assertEquals(60 * minute, windows.last().endMillis)
        // 首格不足一档：5..20 分钟。
        assertEquals(15 * minute, windows.first().endMillis - windows.first().startMillis)
        windows.zipWithNext().forEach { (left, right) ->
            assertEquals(left.endMillis, right.startMillis)
            assertEquals(20 * minute, right.endMillis - right.startMillis)
        }
    }

    @Test
    fun `windows never exceed the column budget`() {
        val windows = powerBucketWindows(
            rangeStart = 0L,
            rangeEnd = 100 * hour,
            bucketMs = minute,
        )
        assertEquals(MaxTimelineBuckets, windows.size)
        assertEquals(100 * hour, windows.last().endMillis)
    }

    @Test
    fun `degenerate windows produce nothing`() {
        assertTrue(powerBucketWindows(0L, 60 * minute, 0L).isEmpty())
        assertTrue(powerBucketWindows(60 * minute, 60 * minute, 10 * minute).isEmpty())
        assertTrue(powerBucketWindows(60 * minute, 0L, 10 * minute).isEmpty())
    }
}
