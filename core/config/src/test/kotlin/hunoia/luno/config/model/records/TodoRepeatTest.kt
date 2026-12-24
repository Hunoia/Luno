package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 待办重复规则：下一期日期、完成生成下一期 / 撤销回收、提醒偏移与裁剪。 */
class TodoRepeatTest {

    // 2026-11-09 周一
    private val monday = LocalDate.of(2026, 11, 9).toEpochDay()

    private fun todo(
        id: String = "t",
        dueDay: Long? = null,
        reminder: TodoReminder? = null,
        repeat: TodoRepeat? = null,
    ) = TodoItem(
        id = id,
        text = "吃药",
        dueDay = dueDay,
        reminder = reminder,
        repeat = repeat,
    )

    private fun configOf(vararg todos: TodoItem) = TodoConfig(todos = todos.toList())

    @Test
    fun `next occurrence follows each repeat kind`() {
        assertEquals(monday + 1, nextTodoOccurrence(monday, TodoRepeat(TodoRepeatKind.DAILY)))
        // 周五 → 下周一
        val friday = monday + 4
        assertEquals(monday + 7, nextTodoOccurrence(friday, TodoRepeat(TodoRepeatKind.WEEKDAYS)))
        // 每周一、三：周一 → 周三；周三 → 下周一
        val rule = TodoRepeat(TodoRepeatKind.WEEKLY, weekdays = setOf(1, 3))
        assertEquals(monday + 2, nextTodoOccurrence(monday, rule))
        assertEquals(monday + 7, nextTodoOccurrence(monday + 2, rule))
        // 每月 31 日：1 月 31 → 2 月 28（2026 非闰年）；2 月 28 → 3 月 31
        val jan31 = LocalDate.of(2026, 1, 31).toEpochDay()
        val feb28 = LocalDate.of(2026, 2, 28).toEpochDay()
        val monthly31 = TodoRepeat(TodoRepeatKind.MONTHLY, dayOfMonth = 31)
        assertEquals(feb28, nextTodoOccurrence(jan31, monthly31))
        assertEquals(LocalDate.of(2026, 3, 31).toEpochDay(), nextTodoOccurrence(feb28, monthly31))
        // 每月 15 日：本月 10 日 → 本月 15 日
        val monthly15 = TodoRepeat(TodoRepeatKind.MONTHLY, dayOfMonth = 15)
        assertEquals(LocalDate.of(2026, 11, 15).toEpochDay(), nextTodoOccurrence(LocalDate.of(2026, 11, 10).toEpochDay(), monthly15))
    }

    @Test
    fun `normalization clamps invalid repeat values`() {
        assertEquals(setOf(1), TodoRepeat(TodoRepeatKind.WEEKLY).normalized().weekdays)
        assertEquals(setOf(2, 7), TodoRepeat(TodoRepeatKind.WEEKLY, weekdays = setOf(0, 2, 7, 9)).normalized().weekdays)
        assertEquals(setOf(1, 2, 3, 4, 5), TodoRepeat(TodoRepeatKind.WEEKDAYS).normalized().weekdays)
        assertEquals(31, TodoRepeat(TodoRepeatKind.MONTHLY, dayOfMonth = 99).normalized().dayOfMonth)
        assertEquals(1, TodoRepeat(TodoRepeatKind.MONTHLY).normalized().dayOfMonth)
    }

    @Test
    fun `completing recurring todo spawns next occurrence and undo removes it`() {
        val daily = todo(dueDay = monday, repeat = TodoRepeat(TodoRepeatKind.DAILY))
        val done = configOf(daily).toggleTodo("t", true, completedAt = 1000L, completedDay = monday)
        assertEquals(2, done.todos.size)
        val completed = done.todos[0]
        val next = done.todos[1]
        assertTrue(completed.done)
        assertEquals(next.id, completed.nextOccurrenceId)
        assertEquals(monday + 1, next.dueDay)
        assertEquals(daily.repeat, next.repeat)
        assertTrue(!next.done)

        // 幂等：再次完成同一条不重复生成。
        assertEquals(done, done.toggleTodo("t", true, completedAt = 2000L, completedDay = monday))

        // 撤销完成：回收生成的下一期并恢复本条。
        val undone = done.toggleTodo("t", false)
        assertEquals(1, undone.todos.size)
        assertEquals("t", undone.todos.single().id)
        assertTrue(!undone.todos.single().done)
        assertNull(undone.todos.single().nextOccurrenceId)
    }

    @Test
    fun `reminder offset is preserved across occurrences`() {
        // 截止周五，提醒提前一天周四 09:00。
        val thursday = monday + 3
        val friday = monday + 4
        val weekly = todo(
            dueDay = friday,
            reminder = TodoReminder(day = thursday, minuteOfDay = 9 * 60),
            repeat = TodoRepeat(TodoRepeatKind.WEEKLY, weekdays = setOf(5)),
        )
        val done = configOf(weekly).toggleTodo("t", true, completedAt = 1000L, completedDay = friday)
        val next = done.todos[1]
        assertEquals(friday + 7, next.dueDay)
        assertEquals(thursday + 7, next.reminder?.day)
        assertEquals(9 * 60, next.reminder?.minuteOfDay)
    }

    @Test
    fun `recurring todo with no due or reminder anchors on completion day`() {
        val daily = todo(repeat = TodoRepeat(TodoRepeatKind.DAILY))
        val done = configOf(daily).toggleTodo("t", true, completedAt = 1000L, completedDay = monday)
        val next = done.todos[1]
        assertEquals(monday + 1, next.dueDay)
        assertNull(next.reminder)
    }

    @Test
    fun `pruning completed occurrence keeps pending next occurrence`() {
        val daily = todo(dueDay = monday, repeat = TodoRepeat(TodoRepeatKind.DAILY))
        val done = configOf(daily).toggleTodo("t", true, completedAt = 1000L, completedDay = monday)
        val pruned = done.pruneDone(1000L + 30L * 86_400_000L, retentionDays = 7)
        assertEquals(1, pruned.todos.size)
        assertNotNull(pruned.todos.single().repeat)
        assertTrue(!pruned.todos.single().done)
    }

    @Test
    fun `non recurring completion behaves as before`() {
        val once = todo(dueDay = monday)
        val done = configOf(once).toggleTodo("t", true, completedAt = 1000L, completedDay = monday)
        assertEquals(1, done.todos.size)
        assertTrue(done.todos.single().done)
    }
}
