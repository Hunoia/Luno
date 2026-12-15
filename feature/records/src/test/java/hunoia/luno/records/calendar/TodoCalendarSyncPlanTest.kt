package hunoia.luno.records.calendar

import hunoia.luno.config.model.records.CalendarReminderMode
import hunoia.luno.config.model.records.calendarEventHasReminder
import hunoia.luno.config.model.records.lunoReminderEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 待办 ↔ 系统日历镜像的纯规划函数（无 Android 依赖）。 */
class TodoCalendarSyncPlanTest {

    private fun todo(
        id: String,
        reminderMillis: Long? = 1_000L,
        done: Boolean = false,
        imported: Boolean = false,
        eventId: Long? = null,
    ) = TodoCalendarTodo(
        id = id,
        text = "todo-$id",
        reminderMillis = reminderMillis,
        done = done,
        importedFromCalendar = imported,
        eventId = eventId,
    )

    @Test
    fun `有新提醒的待办在没有镜像时新建事件`() {
        val plan = planTodoCalendarSync(listOf(todo("a")), enabled = true)
        assertTrue("不应有删除", plan.deletes.isEmpty())
        assertEquals(1, plan.upserts.size)
        val upsert = plan.upserts.single()
        assertEquals("a", upsert.todoId)
        assertEquals(null, upsert.eventId)
        assertEquals(1_000L, upsert.beginMillis)
        assertEquals(1_000L + TodoCalendarEventDurationMillis, upsert.endMillis)
    }

    @Test
    fun `已有镜像的待办走更新而不是新建`() {
        val plan = planTodoCalendarSync(listOf(todo("a", eventId = 42L)), enabled = true)
        assertEquals(1, plan.upserts.size)
        assertEquals(42L, plan.upserts.single().eventId)
        assertTrue(plan.deletes.isEmpty())
    }

    @Test
    fun `完成或删提醒的待办删除既有镜像`() {
        val done = planTodoCalendarSync(listOf(todo("a", done = true, eventId = 7L)), enabled = true)
        assertEquals(listOf("a"), done.deletes.map { it.todoId })
        assertEquals(listOf(7L), done.deletes.map { it.eventId })
        assertTrue(done.upserts.isEmpty())

        val noReminder = planTodoCalendarSync(listOf(todo("b", reminderMillis = null, eventId = 8L)), enabled = true)
        assertEquals(listOf("b"), noReminder.deletes.map { it.todoId })
    }

    @Test
    fun `导入的待办不参与镜像`() {
        val plan = planTodoCalendarSync(listOf(todo("a", imported = true)), enabled = true)
        assertTrue(plan.isEmpty)
    }

    @Test
    fun `关闭同步只清理已有镜像不新增`() {
        val plan = planTodoCalendarSync(
            listOf(todo("a", eventId = 3L), todo("b")),
            enabled = false,
        )
        assertTrue("关闭时不应新增", plan.upserts.isEmpty())
        assertEquals(listOf("a"), plan.deletes.map { it.todoId })
    }

    @Test
    fun `关闭同步且无镜像时无事可做`() {
        assertTrue(planTodoCalendarSync(listOf(todo("a")), enabled = false).isEmpty)
    }

    @Test
    fun `withReminder 设置透传到计划`() {
        val plan = planTodoCalendarSync(listOf(todo("a")), enabled = true, withReminder = false)
        assertFalse(plan.withReminder)
        assertTrue(planTodoCalendarSync(listOf(todo("a")), enabled = true).withReminder)
    }

    @Test
    fun `提醒提前量透传到计划`() {
        val plan = planTodoCalendarSync(listOf(todo("a")), enabled = true, withReminder = true, reminderMinutes = 15)
        assertEquals(15, plan.reminderMinutes)
    }

    @Test
    fun `提醒归属模式映射到日历与 Luno 开关`() {
        assertTrue(CalendarReminderMode.BOTH.calendarEventHasReminder)
        assertTrue(CalendarReminderMode.BOTH.lunoReminderEnabled)

        assertFalse(CalendarReminderMode.LUNO_ONLY.calendarEventHasReminder)
        assertTrue(CalendarReminderMode.LUNO_ONLY.lunoReminderEnabled)

        assertTrue(CalendarReminderMode.CALENDAR_ONLY.calendarEventHasReminder)
        assertFalse(CalendarReminderMode.CALENDAR_ONLY.lunoReminderEnabled)
    }
}
