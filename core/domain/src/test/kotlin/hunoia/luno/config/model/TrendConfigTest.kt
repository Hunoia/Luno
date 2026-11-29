package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendConfigTest {
    private fun field(id: String, name: String = "", kind: TrendFieldKind = TrendFieldKind.MEASURED) = TrendField(id = id, name = name, kind = kind)

    private fun metric(
        id: String = "m1",
        name: String = "体重",
        fields: List<TrendField> = listOf(field("f1")),
    ) = TrendMetric(id = id, name = name, fields = fields)

    private fun entry(
        id: String,
        at: Long,
        values: Map<String, Double>,
        note: String = "",
    ) = trendEntry(atMillis = at, values = values, note = note, recordedAt = at, id = id)

    // ---------- 指标 CRUD ----------

    @Test
    fun `add metric appends`() {
        val cfg = TrendConfig().addMetric(metric())
        assertEquals(1, cfg.metrics.size)
        assertEquals("体重", cfg.metricById("m1")?.name)
        assertTrue(cfg.hasMetrics)
    }

    @Test
    fun `update metric replaces in place and keeps order`() {
        val cfg = TrendConfig(metrics = listOf(metric("a"), metric("b")))
        val updated = cfg.updateMetric(metric("b", name = "腰围"))
        assertEquals(listOf("a", "b"), updated.metrics.map { it.id })
        assertEquals("腰围", updated.metricById("b")?.name)
    }

    @Test
    fun `delete metric removes metric and its entries`() {
        val cfg =
            TrendConfig(
                metrics = listOf(metric("a"), metric("b")),
                entries =
                mapOf(
                    "a" to listOf(entry("e1", 1L, mapOf("f1" to 1.0))),
                    "b" to listOf(entry("e2", 2L, mapOf("f1" to 2.0))),
                ),
            )
        val after = cfg.deleteMetric("a")
        assertEquals(listOf("b"), after.metrics.map { it.id })
        assertTrue(after.entriesOf("a").isEmpty())
        assertFalse(after.entries.containsKey("a"))
        assertEquals(1, after.entriesOf("b").size)
    }

    @Test
    fun `update metric prunes removed field values`() {
        val before = metric("m1", fields = listOf(field("f1"), field("f2")))
        val cfg =
            TrendConfig(
                metrics = listOf(before),
                entries = mapOf("m1" to listOf(entry("e1", 1L, mapOf("f1" to 1.0, "f2" to 2.0)))),
            )
        val after = cfg.updateMetric(before.copy(fields = listOf(field("f1"))))
        assertEquals(mapOf("f1" to 1.0), after.entriesOf("m1").single().fieldValues)
    }

    // ---------- 记录 ----------

    @Test
    fun `add entry keeps ascending time order`() {
        var cfg = TrendConfig().addMetric(metric())
        cfg = cfg.addEntry("m1", entry("e2", 200L, mapOf("f1" to 2.0)))!!
        cfg = cfg.addEntry("m1", entry("e1", 100L, mapOf("f1" to 1.0)))!!
        cfg = cfg.addEntry("m1", entry("e3", 300L, mapOf("f1" to 3.0)))!!
        assertEquals(listOf("e1", "e2", "e3"), cfg.entriesOf("m1").map { it.id })
    }

    @Test
    fun `add entry on unknown metric returns null`() {
        val cfg = TrendConfig()
        assertNull(cfg.addEntry("missing", entry("e1", 1L, mapOf("f1" to 1.0))))
    }

    @Test
    fun `add entry without measured value is rejected`() {
        val cfg = TrendConfig().addMetric(metric())
        assertNull(cfg.addEntry("m1", entry("e1", 1L, emptyMap())))
        assertNull(cfg.addEntry("m1", entry("e2", 1L, mapOf("d1" to 1.0))))
    }

    @Test
    fun `add entry allows partial measured values`() {
        val cfg = TrendConfig().addMetric(metric(fields = listOf(field("f1"), field("f2"))))
        val added = cfg.addEntry("m1", entry("e1", 1L, mapOf("f2" to 2.0)))!!
        assertEquals(mapOf("f2" to 2.0), added.entriesOf("m1").single().fieldValues)
    }

    @Test
    fun `add entry rejects when metric reached the limit`() {
        val existing =
            (0 until TrendMaxEntriesPerMetric).map {
                entry("e$it", it.toLong(), mapOf("f1" to it.toDouble()))
            }
        val cfg =
            TrendConfig(
                metrics = listOf(metric()),
                entries = mapOf("m1" to existing),
            )
        assertNull(cfg.addEntry("m1", entry("overflow", Long.MAX_VALUE, mapOf("f1" to 0.0))))
        assertEquals(TrendMaxEntriesPerMetric, cfg.entriesOf("m1").size)
    }

    @Test
    fun `update entry changes values note and time then resorts`() {
        val cfg =
            TrendConfig(
                metrics = listOf(metric()),
                entries = mapOf(
                    "m1" to listOf(
                        entry("e1", 100L, mapOf("f1" to 70.0)),
                        entry("e2", 200L, mapOf("f1" to 71.0)),
                    ),
                ),
            )
        val updated = cfg.updateEntry(
            "m1",
            cfg.entriesOf("m1").first().copy(
                atMillis = 300L,
                fieldValues = mapOf("f1" to 69.0),
                note = "补录",
                recordedAt = 400L,
            ),
        )
        assertEquals(listOf("e2", "e1"), updated.entriesOf("m1").map { it.id })
        val moved = updated.entriesOf("m1").last()
        assertEquals(69.0, moved.valueOf("f1")!!, 0.0001)
        assertEquals("补录", moved.note)
        assertEquals(400L, moved.recordedAt)
    }

    @Test
    fun `update entry on unknown entry is a no-op`() {
        val cfg =
            TrendConfig(
                metrics = listOf(metric()),
                entries = mapOf("m1" to listOf(entry("e1", 100L, mapOf("f1" to 70.0)))),
            )
        assertEquals(cfg, cfg.updateEntry("m1", entry("nope", 1L, mapOf("f1" to 1.0))))
    }

    @Test
    fun `delete entry removes one and drops empty bucket`() {
        val cfg =
            TrendConfig(
                metrics = listOf(metric()),
                entries = mapOf(
                    "m1" to listOf(
                        entry("e1", 100L, mapOf("f1" to 70.0)),
                        entry("e2", 200L, mapOf("f1" to 71.0)),
                    ),
                ),
            )
        val one = cfg.deleteEntry("m1", "e1")
        assertEquals(listOf("e2"), one.entriesOf("m1").map { it.id })
        val none = one.deleteEntry("m1", "e2")
        assertTrue(none.entriesOf("m1").isEmpty())
        assertFalse(none.entries.containsKey("m1"))
        assertNotNull(none.metricById("m1"))
    }

    // ---------- v1 迁移 ----------

    // ---------- 指标默认值 ----------

    @Test
    fun `metric defaults are safe`() {
        val m = TrendMetric()
        assertEquals(1, m.safeDecimals)
        assertEquals(0, TrendMetric(decimals = -1).safeDecimals)
        assertEquals(TrendMaxDecimals, TrendMetric(decimals = 99).safeDecimals)
        assertNull(m.primaryField)
        assertEquals(1, m.copy(fields = listOf(TrendField("f1"))).measuredFields.size)
    }
}
