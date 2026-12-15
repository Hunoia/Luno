package hunoia.luno.records.calendar

/** 镜像事件的默认时长（毫秒）：提醒时刻起算 30 分钟。 */
const val TodoCalendarEventDurationMillis = 30 * 60_000L

/** 一条待办 + 它在系统日历里已有的镜像事件 id（来自本地运行态，不落配置）。 */
data class TodoCalendarTodo(
    val id: String,
    val text: String,
    val reminderMillis: Long?,
    val done: Boolean,
    val importedFromCalendar: Boolean,
    val eventId: Long?,
)

/** 需要新建（[eventId]=null）或更新的事件。 */
data class CalendarUpsert(
    val todoId: String,
    val eventId: Long?,
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
)

/** 需要删除的事件。 */
data class CalendarDelete(
    val todoId: String,
    val eventId: Long,
)

data class TodoCalendarSyncPlan(
    val upserts: List<CalendarUpsert>,
    val deletes: List<CalendarDelete>,
    /** 镜像事件是否附加到点提醒（全局设置，写 / 更新事件时用）。 */
    val withReminder: Boolean = true,
    /** 提醒提前分钟数（[withReminder] 为 true 时生效）。 */
    val reminderMinutes: Int = 0,
) {
    val isEmpty: Boolean get() = upserts.isEmpty() && deletes.isEmpty()
}

/**
 * 纯规划：根据待办当前状态与同步开关，决定要新建 / 更新 / 删除哪些系统日历事件。
 *
 * - [enabled]=false：只产出删除，用来清理关闭同步后遗留的历史镜像；不新增。
 * - 只有「未完成、非日历导入、且有提醒」的待办才镜像成事件。
 * - 导入的待办（[TodoCalendarTodo.importedFromCalendar]）不参与镜像，避免导入后又回流成新事件。
 *
 * 不碰 Android、不读时钟，便于纯 JVM 单测；事件 id 的运行态存储由 [TodoCalendarSync] 负责。
 */
fun planTodoCalendarSync(
    todos: List<TodoCalendarTodo>,
    enabled: Boolean,
    withReminder: Boolean = true,
    reminderMinutes: Int = 0,
): TodoCalendarSyncPlan {
    val upserts = ArrayList<CalendarUpsert>()
    val deletes = ArrayList<CalendarDelete>()
    for (todo in todos) {
        val reminderMillis = todo.reminderMillis
        val wantsMirror = enabled && !todo.done && !todo.importedFromCalendar && reminderMillis != null
        when {
            wantsMirror -> upserts += CalendarUpsert(
                todoId = todo.id,
                eventId = todo.eventId,
                title = todo.text.ifBlank { "待办" },
                beginMillis = reminderMillis,
                endMillis = reminderMillis + TodoCalendarEventDurationMillis,
            )

            todo.eventId != null -> deletes += CalendarDelete(todoId = todo.id, eventId = todo.eventId)
        }
    }
    return TodoCalendarSyncPlan(
        upserts = upserts,
        deletes = deletes,
        withReminder = withReminder,
        reminderMinutes = reminderMinutes,
    )
}
