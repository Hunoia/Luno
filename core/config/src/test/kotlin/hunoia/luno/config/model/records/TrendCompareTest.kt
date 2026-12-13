package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendCompareTest {
    @Test
    fun `normalization produces zero mean and unit variance`() {
        val samples = listOf(
            TrendSample(1, 10.0),
            TrendSample(2, 20.0),
            TrendSample(3, 30.0),
        )
        val normalized = normalizeSamples(samples)
        assertEquals(0.0, normalized.map { it.value }.average(), 0.0001)
        val variance = normalized.sumOf { it.value * it.value } / normalized.size
        assertEquals(1.0, variance, 0.0001)
    }

    @Test
    fun `zero variance becomes a flat zero line`() {
        val normalized = normalizeSamples(listOf(TrendSample(1, 5.0), TrendSample(2, 5.0)))
        assertTrue(normalized.all { it.value == 0.0 })
    }

    @Test
    fun `pearson uses pairwise dates and counts`() {
        val a = mapOf(1L to 1.0, 2L to 2.0, 3L to 3.0, 4L to 4.0, 5L to 5.0)
        val b = mapOf(1L to 2.0, 2L to 4.0, 3L to 6.0, 4L to 8.0, 5L to 10.0)
        val (r, n) = pearsonCorrelation(a, b)
        assertEquals(5, n)
        assertEquals(1.0, r!!, 0.0001)
    }

    @Test
    fun `pearson ignores dates missing on either side`() {
        val a = mapOf(1L to 1.0, 2L to 2.0, 3L to 3.0, 4L to 4.0, 5L to 5.0)
        val b = mapOf(1L to 2.0, 3L to 6.0, 5L to 10.0)
        val (r, n) = pearsonCorrelation(a, b)
        assertEquals(3, n)
        assertNull(r)
    }

    @Test
    fun `pearson returns null for zero variance`() {
        val a = mapOf(1L to 1.0, 2L to 1.0, 3L to 1.0, 4L to 1.0, 5L to 1.0)
        val b = mapOf(1L to 2.0, 2L to 4.0, 3L to 6.0, 4L to 8.0, 5L to 10.0)
        val (r, n) = pearsonCorrelation(a, b)
        assertEquals(5, n)
        assertNull(r)
    }

    @Test
    fun `daily last value keeps the last sample of each day`() {
        val zone = java.time.ZoneId.of("UTC")
        val day = 86_400_000L
        val samples = listOf(
            TrendSample(day + 1_000, 1.0),
            TrendSample(day + 5_000, 2.0),
            TrendSample(day * 2 + 1_000, 3.0),
        )
        val daily = dailyLastValues(samples, zone)
        assertEquals(2.0, daily.getValue(1L), 0.0001)
        assertEquals(3.0, daily.getValue(2L), 0.0001)
    }
}
