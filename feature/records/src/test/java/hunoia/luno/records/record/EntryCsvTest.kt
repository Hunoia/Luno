package hunoia.luno.records.record

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryDailyAggregate
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.EntryReminderTime
import hunoia.luno.config.model.records.EntryStep
import hunoia.luno.config.model.records.EntryTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 记录项 CSV 导出 / 导入：往返一致、去重幂等、已有定义不覆盖、坏行跳过。 */
class EntryCsvTest {

    private val today = 700L

    private fun sampleConfig() = EntryConfig(
        entries = listOf(
            Entry(
                id = "water",
                name = "喝水",
                form = EntryForm.COUNT,
                target = EntryTarget.TARGET,
                dailyTarget = 2000.0,
                unit = "ml",
                decimals = 0,
                goalDirection = EntryGoalDirection.HIGHER_IS_BETTER,
                dailyAggregate = EntryDailyAggregate.Sum,
                reminderEnabled = true,
                reminders = listOf(EntryReminderTime(20, 0, setOf(1, 3, 5))),
                createdAt = 10L,
            ),
            Entry(
                id = "check",
                name = "早起",
                form = EntryForm.CHECK,
                target = EntryTarget.DONE,
                tags = listOf("健康"),
                fields = listOf(EntryField(id = "f1", name = "起床")),
                archived = true,
                createdAt = 20L,
            ),
            Entry(
                id = "step",
                name = "阅读",
                form = EntryForm.COUNT,
                target = EntryTarget.TARGET,
                dailyTarget = 30.0,
                unit = "分钟",
                steps = listOf(EntryStep(15.0)),
                allowNegative = false,
                createdAt = 30L,
            ),
        ),
        events = listOf(
            EntryEvent(
                id = "e1",
                entryId = "water",
                ts = 1000L,
                day = today,
                value = 500.0,
                note = "早上, 记一笔 \"水\"",
                recordedAt = 1100L,
            ),
            EntryEvent(
                id = "e2",
                entryId = "check",
                ts = 2000L,
                day = today,
                value = 1.0,
                text = null,
                tags = emptyList(),
                recordedAt = 2100L,
            ),
            EntryEvent(
                id = "e3",
                entryId = "step",
                ts = 3000L,
                day = today - 1,
                value = 15.0,
                recordedAt = 3100L,
            ),
        ),
    )

    @Test
    fun `roundtrip preserves entries and events`() {
        val original = sampleConfig()
        val csv = encodeEntryCsv(original)
        val plan = parseEntryCsv(csv, EntryConfig())
        val restored = EntryConfig().mergedWith(plan)
        assertEquals(original.entries.sortedBy { it.id }, restored.entries.sortedBy { it.id })
        assertEquals(original.events.sortedBy { it.id }, restored.events.sortedBy { it.id })
        assertEquals(0, plan.skippedRows)
        assertEquals(3, plan.newEntries.size)
        assertEquals(3, plan.events.size)
    }

    @Test
    fun `reimport is idempotent and skips duplicates`() {
        val current = sampleConfig()
        val csv = encodeEntryCsv(current)
        val plan = parseEntryCsv(csv, current)
        assertTrue(plan.newEntries.isEmpty())
        assertTrue(plan.events.isEmpty())
        assertEquals(3, plan.skippedRows)
        assertEquals(current, current.mergedWith(plan))
    }

    @Test
    fun `existing definition is kept and missing events are appended`() {
        val current = sampleConfig().let { cfg ->
            cfg.copy(entries = cfg.entries.map { if (it.id == "water") it.copy(name = "本地改名") else it })
        }
        val csv = encodeEntryCsv(sampleConfig())
        val plan = parseEntryCsv(csv, current)
        assertTrue(plan.newEntries.isEmpty())
        assertTrue(plan.events.isEmpty())
        val merged = current.mergedWith(plan)
        assertEquals("本地改名", merged.entryById("water")!!.name)
    }

    @Test
    fun `skip flag roundtrips through csv`() {
        val skip = hunoia.luno.config.model.records.EntryEvent(
            id = "skip:water:$today",
            entryId = "water",
            ts = 1000L,
            day = today,
            recordedAt = 1000L,
            skip = true,
        )
        val original = sampleConfig().let { it.copy(events = it.events + skip) }
        val plan = parseEntryCsv(encodeEntryCsv(original), EntryConfig())
        val restored = EntryConfig().mergedWith(plan)
        assertEquals(original.events.sortedBy { it.id }, restored.events.sortedBy { it.id })
        assertTrue(restored.events.single { it.id == skip.id }.skip)
    }

    @Test
    fun `malformed rows are skipped without breaking valid ones`() {
        val header = encodeEntryCsv(EntryConfig()).trimEnd()
        fun row(entryId: String, name: String, form: String, eventId: String, ts: String, day: String) = listOf(
            entryId, name, form, "DONE", "1", "", "0", "NEUTRAL", "1", "Last", "", "", "", "false", "", "30", "true", "0", "false",
            "0",
            eventId, ts, day, "1.0", "", "", "", "", "false", "100",
        ).joinToString(",")
        val csv = buildString {
            append(header).append("\r\n")
            append(row("bad", "Bad", "BOGUS", "ev1", "100", "10")).append("\r\n")
            append(row("good", "好习惯", "CHECK", "ev2", "notanumber", "10")).append("\r\n")
            append(row("good", "好习惯", "CHECK", "ev3", "100", "10")).append("\r\n")
        }
        val plan = parseEntryCsv(csv, EntryConfig())
        assertEquals(1, plan.newEntries.size)
        assertEquals("good", plan.newEntries.single().id)
        assertEquals(1, plan.events.size)
        assertEquals("ev3", plan.events.single().id)
        assertEquals(2, plan.skippedRows)
        assertNull(plan.events.single().note)
    }
}
