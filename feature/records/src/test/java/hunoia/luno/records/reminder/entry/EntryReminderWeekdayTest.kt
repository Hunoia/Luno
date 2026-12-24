package hunoia.luno.records.reminder.entry

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryReminderTime
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.normalizeReminderTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** 提醒按星期：星期过滤、跨周顺延、补弹按当天星期过滤。 */
class EntryReminderWeekdayTest {

    private val zone: ZoneId = ZoneId.systemDefault()

    // 2026-11-09 是周一。
    private val monday: Long = LocalDate.of(2026, 11, 9).toEpochDay()

    private fun millis(day: Long, hour: Int, minute: Int): Long = LocalDate.ofEpochDay(day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun habit(weekdays: Set<Int>, hour: Int = 20, minute: Int = 0) = Entry(
        id = "h",
        name = "跑步",
        form = EntryForm.CHECK,
        target = EntryTarget.DONE,
        reminderEnabled = true,
        reminders = listOf(EntryReminderTime(hour, minute, weekdays)),
    )

    @Test
    fun `matchesDay respects weekdays`() {
        assertTrue(EntryReminderTime(20, 0, setOf(1)).matchesDay(monday))
        assertTrue(EntryReminderTime(20, 0, setOf(3)).matchesDay(monday + 2))
        assertTrue(!EntryReminderTime(20, 0, setOf(2)).matchesDay(monday))
        assertTrue(EntryReminderTime(20, 0, emptySet()).matchesDay(monday + 5))
    }

    @Test
    fun `next trigger skips to next allowed weekday`() {
        val entry = habit(setOf(3)) // 周三
        val trigger = EntryReminderPolicy.nextTriggerMillis(
            entry,
            emptySet(),
            monday,
            millis(monday, 10, 0),
            20 * 60,
            entry.reminders.single().weekdays,
        )
        assertEquals(millis(monday + 2, 20, 0), trigger)
    }

    @Test
    fun `quick path skips disallowed weekday`() {
        val trigger = EntryReminderPolicy.nextTriggerMillisQuick(
            recordedToday = false,
            todayEpochDay = monday,
            now = millis(monday, 22, 0),
            slotMinutes = 20 * 60,
            weekdays = setOf(1), // 周一；今天已过 → 下周一
        )
        assertEquals(millis(monday + 7, 20, 0), trigger)
    }

    @Test
    fun `catch up ignores reminder on disallowed weekday`() {
        val wrongDay = habit(setOf(2)) // 周二
        assertNull(
            EntryReminderPolicy.latestCatchUpSlot(
                wrongDay,
                emptySet(),
                monday,
                millis(monday, 22, 0),
                Long.MIN_VALUE,
            ),
        )
        val rightDay = habit(setOf(1))
        assertEquals(
            20 * 60,
            EntryReminderPolicy.latestCatchUpSlot(
                rightDay,
                emptySet(),
                monday,
                millis(monday, 22, 0),
                Long.MIN_VALUE,
            ),
        )
    }

    @Test
    fun `normalize clamps weekdays and keeps empty as every day`() {
        val normalized = normalizeReminderTimes(
            listOf(
                EntryReminderTime(20, 0, setOf(0, 1, 3, 8)),
                EntryReminderTime(21, 0, emptySet()),
            ),
        )
        assertEquals(listOf(setOf(1, 3), emptySet()), normalized.map { it.weekdays })
    }
}
