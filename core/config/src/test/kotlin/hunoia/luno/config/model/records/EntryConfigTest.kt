package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryConfigTest {
    private val today = 1000L

    private fun at(daysAgo: Long, hour: Int = 9): Long = (today - daysAgo) * 86_400_000L + hour * 3_600_000L

    @Test
    fun `check entry is done after a single event and undo removes it`() {
        val entry = Entry(id = "e1", name = "跑步", form = EntryForm.CHECK, target = EntryTarget.DONE)
        var config = EntryConfig().upsertEntry(entry)
        assertFalse(config.isDoneOn(entry, today))
        assertEquals(0L, config.currentStreakOf(entry, today))

        val added = config.addEvent(EntryEvent.of("e1", ts = at(0), value = 1.0, day = today))!!
        config = added
        assertTrue(config.isDoneOn(entry, today))
        assertEquals(1L, config.currentStreakOf(entry, today))
        assertEquals(1, config.statsOf(entry, today).checkCount)

        val undone = config.undoLast("e1")
        assertFalse(undone.isDoneOn(entry, today))
        assertEquals(0L, undone.currentStreakOf(entry, today))
        assertNull(config.addEvent(EntryEvent.of("missing", ts = at(0), value = 1.0, day = today)))
    }

    @Test
    fun `target entry accumulates counts and completes when reaching target`() {
        val entry = Entry(
            id = "e2",
            name = "喝水",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = 8.0,
            steps = listOf(EntryStep(1.0), EntryStep(2.0)),
            unit = "杯",
        )
        var config = EntryConfig().upsertEntry(entry)
        config = config.addEvent(EntryEvent.of("e2", ts = at(0), value = 2.0, day = today))!!
        config = config.addEvent(EntryEvent.of("e2", ts = at(0, 10), value = 2.0, day = today))!!
        assertFalse(config.isDoneOn(entry, today))
        assertEquals(4.0, config.dayCountOf(entry, today), 1e-9)
        assertEquals(HabitDayState.INACTIVE, config.dayState(entry, today - 1, today))

        config = config.addEvent(EntryEvent.of("e2", ts = at(0, 11), value = 4.0, day = today))!!
        assertTrue(config.isDoneOn(entry, today))
        assertEquals(8.0, config.dayCountOf(entry, today), 1e-9)
        assertEquals("8杯/8杯", entry.progressText(config.dayCountOf(entry, today), true))
        assertEquals("4杯/8杯", entry.progressText(4.0, false))
    }

    @Test
    fun `negative step keeps correction as an event without going under zero`() {
        val entry = Entry(
            id = "e3",
            name = "咖啡",
            form = EntryForm.COUNT,
            target = EntryTarget.LOG_ONLY,
            steps = listOf(EntryStep(1.0), EntryStep(10.0)),
            allowNegative = true,
        )
        var config = EntryConfig().upsertEntry(entry)
        config = config.addEvent(EntryEvent.of("e3", ts = at(0), value = 10.0, day = today))!!
        config = config.addEvent(EntryEvent.of("e3", ts = at(0, 10), value = -1.0, day = today))!!
        assertEquals(2, config.eventsOf("e3").size)
        // LOG_ONLY 不产生完成态，但事件原样保留，可撤销 / 查看修正历史。
        assertFalse(config.isDoneOn(entry, today))
        assertEquals(HabitDayState.INACTIVE, config.dayState(entry, today, today))
        assertEquals(9.0, config.todayValueOf(entry, today), 1e-9)
    }

    @Test
    fun `note entry builds a timeline grouped by day newest first`() {
        val entry = Entry(id = "e4", name = "随记", form = EntryForm.NOTE, target = EntryTarget.LOG_ONLY, tags = listOf("想法", "摘录"))
        var config = EntryConfig().upsertEntry(entry)
        config = config.addEvent(EntryEvent.of("e4", ts = at(1), text = "昨天写的", tags = listOf("想法"), day = today - 1))!!
        config = config.addEvent(EntryEvent.of("e4", ts = at(1, 12), text = "昨天第二条", tags = listOf("摘录"), day = today - 1))!!
        config = config.addEvent(EntryEvent.of("e4", ts = at(0, 8), text = "今早", tags = listOf("摘录"), day = today))!!
        config = config.addEvent(EntryEvent.of("e4", ts = at(0, 10), text = "刚才", day = today))!!
        val timeline = config.timelineOf("e4")
        assertEquals(listOf(today, today - 1), timeline.map { it.day })
        assertEquals(listOf("刚才", "今早"), timeline.first().events.map { it.text })
        assertEquals(2, config.timelineOf("e4", tag = "摘录").sumOf { it.events.size })
        assertEquals(2, timeline.last().events.size)
        assertEquals(0, config.timelineOf("e4", tag = "不存在").size)
    }

    @Test
    fun `number entry records multi field events and daily series keeps last of the day`() {
        val entry = Entry(
            id = "e5",
            name = "体重",
            form = EntryForm.COUNT,
            target = EntryTarget.LOG_ONLY,
            unit = "kg",
            decimals = 1,
            fields = listOf(EntryField(id = "f1", name = "体重"), EntryField(id = "f2", name = "体脂")),
        )
        var config = EntryConfig().upsertEntry(entry)
        config = config.addEvent(
            EntryEvent.of("e5", ts = at(1), values = mapOf("f1" to 70.2, "f2" to 18.1), day = today - 1),
        )!!
        config = config.addEvent(EntryEvent.of("e5", ts = at(0, 7), values = mapOf("f1" to 70.0), day = today))!!
        config = config.addEvent(EntryEvent.of("e5", ts = at(0, 9), values = mapOf("f1" to 69.8), day = today))!!
        assertEquals(listOf(today - 1 to 70.2, today to 69.8), config.dailySeriesOf(entry, "f1"))
        assertEquals("69.8kg", entry.formatValue(69.8))
        assertEquals(2, entry.effectiveFields.size)
    }

    @Test
    fun `events per entry cap rejects further writes`() {
        val entry = Entry(id = "e6", name = "上限", form = EntryForm.NOTE, target = EntryTarget.LOG_ONLY)
        var config = EntryConfig().upsertEntry(entry)
        repeat(EntryMaxEventsPerEntry) { i ->
            config = config.addEvent(EntryEvent.of("e6", ts = at(0) + i, text = "t$i", day = today))!!
        }
        assertNull(config.addEvent(EntryEvent.of("e6", ts = at(0), text = "overflow", day = today)))
        assertEquals(EntryMaxEventsPerEntry, config.eventsOf("e6").size)
    }

    @Test
    fun `normalized clamps steps targets tags and reminders`() {
        val raw = Entry(
            id = "e7",
            name = "  name  ",
            form = EntryForm.COUNT,
            target = EntryTarget.TARGET,
            dailyTarget = -5.0,
            decimals = 99,
            interval = 0,
            steps = listOf(EntryStep(0.0), EntryStep(1e12), EntryStep(2.0), EntryStep(3.0), EntryStep(4.0), EntryStep(5.0)),
            stepIndex = 100,
            tags = listOf("a", " a ", "", "b"),
            reminderEnabled = true,
            reminders = listOf(EntryReminderTime(20, 0), EntryReminderTime(20, 0)),
            snoozeMinutes = 9999,
        ).normalized()
        assertEquals("name", raw.name)
        assertTrue(raw.dailyTarget > 0)
        assertEquals(EntryMaxDecimals, raw.decimals)
        assertEquals(1, raw.interval)
        assertEquals(EntryMaxSteps, raw.steps.size)
        assertEquals(3, raw.safeStepIndex)
        assertEquals(listOf("a", "b"), raw.tags)
        assertEquals(1, raw.reminderTimes.size)
        assertEquals(EntryMaxSnoozeMinutes, raw.snoozeMinutes)
    }

    @Test
    fun `day ledger of one day events matches full config ledger`() {
        val entry =
            Entry(
                id = "e8",
                form = EntryForm.COUNT,
                target = EntryTarget.TARGET,
                dailyTarget = 3.0,
                dailyAggregate = EntryDailyAggregate.Sum,
            )
        val events =
            listOf(
                EntryEvent.of("e8", ts = at(1), value = 1.0, day = today - 1),
                EntryEvent.of("e8", ts = at(0, 8), value = 2.0, day = today),
                EntryEvent.of("e8", ts = at(0, 9), value = 1.0, day = today),
            )
        val full = EntryConfig(entries = listOf(entry), events = events).dayLedger(entry)
        val dayOnly = entry.dayLedgerOf(events.filter { it.day == today })
        assertEquals(full.countOf(today, 3.0), dayOnly.countOf(today, 3.0), 0.0)
        assertTrue(today in dayOnly.checks)
        assertEquals(1.0, full.countOf(today - 1, 3.0), 0.0)
        assertFalse((today - 1) in dayOnly.checks)
    }

    @Test
    fun `longest streak matches the legacy routine for the same day checks`() {
        val entry = Entry(id = "shift", name = "读", form = EntryForm.CHECK, target = EntryTarget.DONE, interval = 3)
        var config = EntryConfig().upsertEntry(entry)
        val days = listOf(today - 10, today - 7, today - 1, today)
        days.forEach { d -> config = config.addEvent(EntryEvent.of(entry.id, ts = noonMillis(d), value = 1.0, day = d))!! }
        val checks = days.toSet()
        assertEquals(longestStreak(checks, entry.interval), config.longestStreakOf(entry))
        assertEquals(currentStreak(checks, today, entry.interval), config.currentStreakOf(entry, today))
        assertEquals(
            habitScore(checks, emptyMap(), 1.0, entry.interval, today),
            config.scoreOf(entry, today),
            1e-12,
        )
    }
}
