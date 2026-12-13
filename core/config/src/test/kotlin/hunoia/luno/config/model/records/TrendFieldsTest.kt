package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendFieldsTest {
    private val metric = TrendMetric(
        id = "m1",
        name = "胸围",
        unit = "cm",
        fields = listOf(
            TrendField(id = "f1", name = "上胸围"),
            TrendField(id = "f2", name = "下胸围"),
            TrendField(id = "d1", name = "差值", kind = TrendFieldKind.DERIVED, formula = "{f1}-{f2}"),
        ),
    )

    @Test
    fun `derived field is evaluated from measured values`() {
        val entry = TrendEntry(atMillis = 1L, fieldValues = mapOf("f1" to 92.0, "f2" to 78.0))
        assertEquals(14.0, metric.valueFor(entry, metric.fields[2])!!, 0.0001)
    }

    @Test
    fun `derived field is null when a component is missing`() {
        val entry = TrendEntry(atMillis = 1L, fieldValues = mapOf("f1" to 92.0))
        assertNull(metric.valueFor(entry, metric.fields[2]))
    }

    @Test
    fun `samples skip missing values instead of filling zero`() {
        val entries = listOf(
            TrendEntry(atMillis = 1L, fieldValues = mapOf("f1" to 90.0, "f2" to 80.0)),
            TrendEntry(atMillis = 2L, fieldValues = mapOf("f1" to 91.0)),
        )
        val lower = metric.samplesFor(entries, metric.fields[1])
        assertEquals(1, lower.size)
        assertEquals(80.0, lower.single().value, 0.0001)
    }

    @Test
    fun `backfilled flag follows recorded time`() {
        val now = 10L * 60 * 60 * 1000
        val entry = TrendEntry(
            atMillis = now - 2 * TrendBackfillThresholdMillis,
            fieldValues = mapOf("f1" to 90.0),
            recordedAt = now,
        )
        assertEquals(true, entry.isBackfilled)
        assertEquals(false, entry.copy(recordedAt = 0L).isBackfilled)
    }

    @Test
    fun `external field update prunes removed values`() {
        val cfg = TrendConfig(
            metrics = listOf(metric),
            entries = mapOf(
                "m1" to listOf(TrendEntry(atMillis = 1L, fieldValues = mapOf("f1" to 1.0, "f2" to 2.0))),
            ),
        )
        val after = cfg.updateMetric(metric.copy(fields = metric.fields.filter { it.id != "f2" }))
        val values = after.entriesOf("m1").single().fieldValues
        assertEquals(mapOf("f1" to 1.0), values)
    }
}
