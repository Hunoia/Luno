package hunoia.luno.config.model.records

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TodoQuadrantTest {

    private val today = LocalDate.of(2026, 3, 10).toEpochDay()

    @Test
    fun `今天到期且高优先级 = 马上做`() {
        val todo = TodoItem(text = "交报告", priority = TodoPriority.High, dueDay = today)
        assertTrue(todo.isUrgent(today))
        assertTrue(todo.isImportant())
        assertEquals(TodoQuadrant.Do, todoQuadrant(todo, today))
    }

    @Test
    fun `已过期且低优先级 = 交出去`() {
        val todo = TodoItem(text = "回执", priority = TodoPriority.Low, dueDay = today - 1)
        assertEquals(TodoQuadrant.Delegate, todoQuadrant(todo, today))
    }

    @Test
    fun `明天到期且高优先级 = 安排时间`() {
        val todo = TodoItem(text = "健身", priority = TodoPriority.High, dueDay = today + 1)
        assertFalse(todo.isUrgent(today))
        assertEquals(TodoQuadrant.Schedule, todoQuadrant(todo, today))
    }

    @Test
    fun `没有截止日且默认优先级 = 安排时间`() {
        val todo = TodoItem(text = "随便看看")
        assertEquals(TodoPriority.High, todo.priority)
        assertFalse(todo.isUrgent(today))
        assertTrue(todo.isImportant())
        assertEquals(TodoQuadrant.Schedule, todoQuadrant(todo, today))
    }

    @Test
    fun `旧数据只有提醒时用提醒当天当截止日`() {
        val reminderDay = today
        val todo = TodoItem(
            text = "打电话",
            priority = TodoPriority.High,
            reminder = TodoReminder(day = reminderDay, minuteOfDay = 9 * 60),
        )
        assertEquals(reminderDay, todo.effectiveDueDay)
        assertEquals(TodoQuadrant.Do, todoQuadrant(todo, today))
    }

    @Test
    fun `显式截止日优先于提醒当天`() {
        val todo = TodoItem(
            text = "续签",
            priority = TodoPriority.High,
            dueDay = today + 5,
            reminder = TodoReminder(day = today, minuteOfDay = 9 * 60),
        )
        assertEquals(today + 5, todo.effectiveDueDay)
        assertEquals(TodoQuadrant.Schedule, todoQuadrant(todo, today))
    }

    @Test
    fun `象限分组按固定序且不丢项`() {
        val todos = listOf(
            TodoItem(id = "a", priority = TodoPriority.High, dueDay = today),
            TodoItem(id = "b", priority = TodoPriority.High, dueDay = today + 3),
            TodoItem(id = "c", priority = TodoPriority.Low, dueDay = today - 2),
            TodoItem(id = "d"),
        )
        val grouped = quadrantTodos(todos, today)
        assertEquals(listOf("a"), grouped.getValue(TodoQuadrant.Do).map { it.id })
        assertEquals(listOf("b", "d"), grouped.getValue(TodoQuadrant.Schedule).map { it.id })
        assertEquals(listOf("c"), grouped.getValue(TodoQuadrant.Delegate).map { it.id })
        assertEquals(emptyList<String>(), grouped.getValue(TodoQuadrant.Drop).map { it.id })
        assertEquals(TodoQuadrant.entries, grouped.keys.toList())
        assertEquals(todos.size, grouped.values.sumOf { it.size })
    }
}
