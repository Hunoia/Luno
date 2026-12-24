package hunoia.luno.records.todo

import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoPriority
import hunoia.luno.config.model.records.TodoQuadrant
import hunoia.luno.config.model.records.TodoReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class TodoGroupCardProjectionTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val now: Long = Instant.parse("2026-11-20T12:00:00Z").toEpochMilli()
    private val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()

    private fun groupItem(
        id: String,
        runId: String?,
        done: Boolean = false,
        dueDay: Long? = null,
        reminder: TodoReminder? = null,
        priority: TodoPriority = TodoPriority.Low,
        completedAt: Long? = null,
        title: String = "组",
    ) = TodoItem(
        id = id,
        text = id,
        done = done,
        dueDay = dueDay,
        reminder = reminder,
        priority = priority,
        completedAt = completedAt,
        groupRunId = runId,
        groupTitle = title.takeIf { runId != null },
    )

    @Test
    fun `group card uses most urgent pending child for section and hides done child from done list`() {
        val items = listOf(
            groupItem("a", "run1", dueDay = today - 1), // 已过期
            groupItem("b", "run1", dueDay = today + 3), // 即将
            groupItem("c", "run1", done = true, completedAt = now),
            groupItem("solo", null, dueDay = today),
        )
        val groups = groupPendingUnits(items, now, zone)
        assertEquals(listOf(TodoUrgency.Overdue, TodoUrgency.Today), groups.map { it.urgency })
        val groupCard = groups.first().units.single()
        assertTrue(groupCard.isGroup)
        assertEquals("run1", groupCard.runId)
        assertEquals(3, groupCard.todos.size)
        assertEquals(listOf("a", "b"), groupCard.pendingTodos.map { it.id })
        assertEquals("c", groupCard.doneTodos.single().id)
        assertEquals(1, groups.last().units.size)
    }

    @Test
    fun `fully done group card moves to done units as one card sorted by completedAt`() {
        val items = listOf(
            groupItem("a", "run1", done = true, completedAt = now - 1000),
            groupItem("b", "run1", done = true, completedAt = now),
            groupItem("solo", null, done = true, completedAt = now + 1000),
        )
        assertTrue(groupPendingUnits(items, now, zone).isEmpty())
        val done = doneTodoUnits(items)
        assertEquals(listOf("solo:solo", "group:run1"), done.map { it.key })
        assertTrue(done.last().isGroup)
        assertEquals(now, done.last().completedAt)
    }

    @Test
    fun `group card quadrant follows most urgent pending child`() {
        val items = listOf(
            groupItem("a", "run1", dueDay = today - 1, priority = TodoPriority.High), // Do
            groupItem("b", "run1", dueDay = today + 5, priority = TodoPriority.High), // Schedule
        )
        val units = groupPendingUnits(items, now, zone).flatMap { it.units }
        assertEquals(TodoQuadrant.Do, todoUnitQuadrant(units.single(), today))
        val projected = quadrantTodoUnits(units, today)
        assertEquals(listOf("group:run1"), projected[TodoQuadrant.Do].orEmpty().map { it.key })
        assertTrue(projected[TodoQuadrant.Schedule].orEmpty().isEmpty())
    }

    @Test
    fun `group and solo without reminder keep original list order on ties`() {
        val items = listOf(
            groupItem("g1", "run1", title = "组一"),
            groupItem("solo", null),
            groupItem("g2", "run2", title = "组二"),
        )
        val units = groupPendingUnits(items, now, zone).single().units
        assertEquals(listOf("group:run1", "solo:solo", "group:run2"), units.map { it.key })
    }

    @Test
    fun `widget projection renders group header then pending children and counts cards`() {
        val items = listOf(
            groupItem("a", "run1", title = "组一"),
            groupItem("b", "run1", title = "组一", done = true, completedAt = now),
            groupItem("solo", null),
        )
        val projection = todoWidgetProjection(items, now, zone)
        assertEquals(2, projection.unitCount)
        val header = projection.rows.first() as TodoWidgetRow.GroupHeader
        assertEquals("组一", header.unit.title)
        assertEquals(listOf("a"), header.unit.pendingTodos.map { it.id })
        assertEquals(3, projection.rows.size)
        val itemRows = projection.rows.filterIsInstance<TodoWidgetRow.Item>()
        assertEquals(listOf("a", "solo"), itemRows.map { it.todo.id })
        assertEquals("run1", itemRows.first().groupRunId)
        assertEquals(null, itemRows.last().groupRunId)
    }

    @Test
    fun `single todo projection matches existing urgency grouping`() {
        val items = listOf(
            groupItem("overdue", null, dueDay = today - 1),
            groupItem("today", null, dueDay = today),
            groupItem("done", null, done = true, completedAt = now),
        )
        val groups = groupPendingUnits(items, now, zone)
        assertEquals(listOf(TodoUrgency.Overdue, TodoUrgency.Today), groups.map { it.urgency })
        assertFalse(groups.flatMap { it.units }.any { it.isGroup })
        assertEquals(1, doneTodoUnits(items).size)
    }
}
