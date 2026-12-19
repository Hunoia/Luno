package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendFieldsTest {
    private val entry = Entry(
        id = "m1",
        name = "胸围",
        unit = "cm",
        form = EntryForm.NUMBER,
        target = EntryTarget.LOG_ONLY,
        fields = listOf(
            EntryField(id = "f1", name = "上胸围"),
            EntryField(id = "f2", name = "下胸围"),
            EntryField(id = "d1", name = "差值", kind = EntryFieldKind.DERIVED, formula = "{f1}-{f2}"),
        ),
    )

    private fun event(
        ts: Long,
        values: Map<String, Double>,
        recordedAt: Long = ts,
    ) = EntryEvent.of(entryId = entry.id, ts = ts, values = values, recordedAt = recordedAt)

    @Test
    fun `derived field is evaluated from measured values`() {
        val event = event(ts = 1L, values = mapOf("f1" to 92.0, "f2" to 78.0))
        assertEquals(14.0, entry.eventValueFor(event, entry.fields[2])!!, 0.0001)
    }

    @Test
    fun `derived field is null when a component is missing`() {
        val event = event(ts = 1L, values = mapOf("f1" to 92.0))
        assertNull(entry.eventValueFor(event, entry.fields[2]))
    }

    @Test
    fun `samples skip missing values instead of filling zero`() {
        val events = listOf(
            event(ts = 1L, values = mapOf("f1" to 90.0, "f2" to 80.0)),
            event(ts = 2L, values = mapOf("f1" to 91.0)),
        )
        val lower = entry.samplesFor(events, entry.fields[1])
        assertEquals(1, lower.size)
        assertEquals(80.0, lower.single().value, 0.0001)
    }

    @Test
    fun `backfilled flag follows recorded time`() {
        val now = 10L * 60 * 60 * 1000
        val event = event(
            ts = now - 2 * EntryBackfillThresholdMillis,
            values = mapOf("f1" to 90.0),
            recordedAt = now,
        )
        assertEquals(true, event.isBackfill)
    }
}
