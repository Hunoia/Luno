package hunoia.luno.records.record

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryRowStatus
import hunoia.luno.config.model.records.EntryStep
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.noonMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 今日记录项分组门禁（模型统一到 Entry）。
 *
 * 分组按**记录语义**分，不是一套习惯语义套所有形式：
 * - 完成型（打卡）：完成 → 今日已完成；跳过 → 今日无需记录；其余 → 今日待完成。
 * - 数量型（步进）：达标 → 今日已完成；其余 → 今日待完成。
 * - 记数 / 随记：今天记过 → 今日已记录；其余 → 今日待完成。
 */
class EntryGroupsTest {

    private val today = 20_000L

    private fun check(id: String, interval: Int = 1) = Entry(id = id, name = id, form = EntryForm.CHECK, target = EntryTarget.DONE, interval = interval)

    private fun step(id: String, target: Int) = Entry(
        id = id,
        name = id,
        form = EntryForm.COUNT,
        target = EntryTarget.TARGET,
        dailyTarget = target.toDouble(),
        steps = listOf(EntryStep(1.0)),
    )

    private fun number(id: String, name: String = id) = Entry(id = id, name = name, form = EntryForm.COUNT, target = EntryTarget.LOG_ONLY)

    private fun note(id: String, name: String = id) = Entry(id = id, name = name, form = EntryForm.NOTE, target = EntryTarget.LOG_ONLY)

    private fun dayEvent(entryId: String, day: Long, value: Double) = EntryEvent.of(
        entryId = entryId,
        ts = noonMillis(day),
        value = value,
        day = day,
        recordedAt = noonMillis(day),
    )

    private fun dayText(entryId: String, day: Long, text: String) = EntryEvent.of(
        entryId = entryId,
        ts = noonMillis(day),
        text = text,
        day = day,
        recordedAt = noonMillis(day),
    )

    @Test
    fun `checked today lands in done and skipped lands in skipped`() {
        val a = check("a")
        val b = check("b")
        val c = check("c", interval = 3)
        // c 每 3 日：昨天打过 → 今天跳过。
        val config = EntryConfig(
            entries = listOf(a, b, c),
            events = listOf(dayEvent("a", today, 1.0), dayEvent("c", today - 1, 1.0)),
        )
        val groups = groupEntriesToday(config, today)
        assertEquals(listOf("a"), groups.done.map { it.entryId })
        assertEquals(listOf("b"), groups.due.map { it.entryId })
        assertEquals(listOf("c"), groups.skipped.map { it.entryId })
    }

    @Test
    fun `count target shows partial progress and completes at target`() {
        val drink = step("drink", target = 5)
        val partial = EntryConfig(entries = listOf(drink), events = listOf(dayEvent("drink", today, 2.0)))
        val row = groupEntriesToday(partial, today).due.single()
        assertEquals(2, row.count)
        assertEquals(HabitDayState.INACTIVE, row.state)
        assertEquals(2f / 5f, row.progress)
        assertEquals(EntryRowStatus.Progress(2.0, 5.0), row.rowStatus)

        val done = EntryConfig(
            entries = listOf(drink),
            events = listOf(dayEvent("drink", today, 2.0), dayEvent("drink", today, 3.0)),
        )
        val settled = groupEntriesToday(done, today).done.single()
        assertTrue(settled.checkedToday)
        assertEquals(5, settled.count)
        assertEquals(EntryRowStatus.Done, settled.rowStatus)
    }

    @Test
    fun `log only and note entries are settled by today events without completion state`() {
        val weight = number("w", "体重")
        val config = EntryConfig(
            entries = listOf(weight),
            events = listOf(dayEvent("w", today, 70.0)),
        )
        val groups = groupEntriesToday(config, today)
        // 记数是测量值不是完成：今天记过 → 今日已记录。
        assertEquals(listOf("w"), groups.logged.map { it.entryId })
        assertTrue(groups.due.isEmpty())
        assertTrue(groups.done.isEmpty())
        assertTrue(groups.skipped.isEmpty())
        assertTrue(config.dayLedger(weight).checks.isEmpty())

        val notToday = EntryConfig(
            entries = listOf(weight),
            events = listOf(dayEvent("w", today - 1, 70.0)),
        )
        assertEquals(listOf("w"), groupEntriesToday(notToday, today).due.map { it.entryId })
    }

    @Test
    fun `note entries land in logged group when written today`() {
        val memo = note("memo", "随记")
        val config = EntryConfig(
            entries = listOf(memo),
            events = listOf(dayText("memo", today, "今天写了一句")),
        )
        val groups = groupEntriesToday(config, today)
        assertEquals(listOf("memo"), groups.logged.map { it.entryId })
        assertTrue(groups.due.isEmpty())
        val row = groups.logged.single()
        assertEquals(EntryRowStatus.Recorded(1), row.rowStatus)
        assertEquals(1, row.todayEventCount)
    }

    @Test
    fun `row status distinguishes pending done skipped and not recorded`() {
        val a = check("a")
        val b = check("b")
        val config = EntryConfig(entries = listOf(a, b), events = listOf(dayEvent("a", today, 1.0)))
        val groups = groupEntriesToday(config, today)
        assertEquals(EntryRowStatus.Done, groups.done.single().rowStatus)
        assertEquals(EntryRowStatus.NotRecorded, groups.due.single().rowStatus)
    }
}
