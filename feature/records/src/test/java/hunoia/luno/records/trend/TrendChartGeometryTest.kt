package hunoia.luno.records.trend

import hunoia.luno.config.model.records.TrendSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TrendChartGeometryTest {
    private val zone: ZoneId = ZoneId.of("UTC")
    private val day = 86_400_000L

    private fun at(day: Int, hour: Int = 9): Long = LocalDate.of(2026, 1, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun sample(day: Int, value: Double, hour: Int = 9) = TrendSample(atMillis = at(day, hour), value = value)

    @Test
    fun `fixed range ends at now`() {
        val now = at(20, hour = 12)
        val window = trendWindow(listOf(sample(10, 70.0)), TrendRange.DAYS_7, now)
        assertEquals(now, window.last)
        assertEquals(now - 7 * day, window.first)
    }

    @Test
    fun `fixed range follows a record in the future`() {
        val now = at(20, hour = 12)
        val future = now + 2 * day
        val window = trendWindow(listOf(sample(10, 70.0).copy(atMillis = future)), TrendRange.DAYS_7, now)
        assertEquals(future, window.last)
    }

    @Test
    fun `all range spans first to last`() {
        val samples = listOf(sample(1, 70.0), sample(20, 68.0))
        val window = trendWindow(samples, TrendRange.ALL, at(25))
        assertEquals(at(1), window.first)
        assertEquals(at(20), window.last)
    }

    @Test
    fun `single sample all range is widened`() {
        val only = sample(10, 70.0)
        val window = trendWindow(listOf(only), TrendRange.ALL, at(25))
        assertTrue(window.first < only.atMillis)
        assertTrue(window.last > only.atMillis)
    }

    @Test
    fun `downsample keeps peaks and endpoints`() {
        val samples = (0 until 100).map { i ->
            TrendSample(atMillis = i * 1000L, value = if (i == 50) 999.0 else i.toDouble())
        }
        val sampled = downsampleForWidth(
            samples = samples,
            window = 0L..99_000L,
            widthPx = 4f,
            maxPoints = 8,
        )
        assertTrue(sampled.size < samples.size)
        assertEquals(0L, sampled.first().atMillis)
        assertEquals(99_000L, sampled.last().atMillis)
        assertTrue(sampled.any { it.value == 999.0 })
        assertEquals(sampled.map { it.atMillis }.sorted(), sampled.map { it.atMillis })
    }

    @Test
    fun `layout maps latest value into y range`() {
        val samples = listOf(sample(10, 70.0), sample(12, 72.0))
        val layout = buildTrendChartLayout(
            seriesSamples = listOf(samples),
            range = TrendRange.ALL,
            now = at(20),
            widthPx = 400f,
            zone = zone,
        )
        val series = layout.series.single()
        assertEquals(2, series.visibleCount)
        assertTrue(layout.valueMin < 70.0)
        assertTrue(layout.valueMax > 72.0)
        val last = series.points.last()
        assertEquals(1f, last.fractionX, 0.0001f)
        assertTrue(last.fractionY in 0f..1f)
    }

    @Test
    fun `layout includes target in y range`() {
        val samples = listOf(sample(10, 70.0), sample(12, 72.0))
        val layout = buildTrendChartLayout(
            seriesSamples = listOf(samples),
            range = TrendRange.ALL,
            now = at(20),
            targets = listOf(90.0),
            widthPx = 400f,
            zone = zone,
        )
        assertTrue(layout.valueMax > 90.0)
        assertEquals(90.0, layout.series.single().targetValue!!, 0.0001)
        assertTrue(layout.targetFractionY(90.0) in 0f..1f)
    }

    @Test
    fun `all negative values keep a negative y ceiling`() {
        val samples = listOf(sample(10, -10.0), sample(12, -5.0))
        val layout = buildTrendChartLayout(
            seriesSamples = listOf(samples),
            range = TrendRange.ALL,
            now = at(20),
            widthPx = 400f,
            zone = zone,
        )
        assertTrue(layout.valueMax < 0.0)
        assertTrue(layout.valueMin < -10.0)
    }

    @Test
    fun `single point keeps a finite position`() {
        val layout = buildTrendChartLayout(
            seriesSamples = listOf(listOf(sample(10, 70.0))),
            range = TrendRange.DAYS_30,
            now = at(20),
            widthPx = 400f,
            zone = zone,
        )
        val series = layout.series.single()
        assertEquals(1, series.visibleCount)
        assertEquals(1, series.points.size)
        assertTrue(series.points.single().fractionX in 0f..1f)
    }

    @Test
    fun `empty window has no points`() {
        val layout = buildTrendChartLayout(
            seriesSamples = listOf(listOf(sample(1, 70.0))),
            range = TrendRange.DAYS_7,
            now = at(20),
            targets = listOf(60.0),
            widthPx = 400f,
            zone = zone,
        )
        assertFalse(layout.hasData)
        assertEquals(0, layout.series.single().visibleCount)
        assertTrue(layout.series.single().points.isEmpty())
    }

    @Test
    fun `format helpers keep sign and clamp digits`() {
        assertEquals("+1.2", formatTrendDelta(1.24, 1, java.util.Locale.US))
        assertEquals("-1.2", formatTrendDelta(-1.24, 1, java.util.Locale.US))
        assertEquals("0.0", formatTrendDelta(-0.01, 1, java.util.Locale.US))
        assertEquals("70.0", formatTrendValue(70.0, 1, java.util.Locale.US))
        assertEquals(70.0, roundTrendValue(70.04, 1), 0.0001)
    }
}
