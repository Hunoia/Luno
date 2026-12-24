package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** 已完成代办保留天数默认值：完成超 `now − retention` 天写时惰性裁剪，避免无限增长。 */
const val TodoDefaultDoneRetentionDays = 7

/** 已完成保留天数可选范围（天）。 */
const val TodoDoneRetentionMinDays = 1
const val TodoDoneRetentionMaxDays = 30

private const val DayMillis = 86_400_000L

/**
 * 保留天数收敛到允许范围：[withDoneRetentionDays] 写入与 [TodoConfig.pruneDone] /
 * [TodoConfig.countPrunable] 读取共用这一份，避免「存进去的档位」与「按档裁剪」两套口径。
 */
fun normalizeDoneRetentionDays(days: Int): Int = days.coerceIn(TodoDoneRetentionMinDays, TodoDoneRetentionMaxDays)

/**
 * 待办优先级（重要性轴）：2 档，[Low] = 不重要（默认），[High] = 重要。
 *
 * 象限由「重要性 × 紧迫性」派生，重要性就是本字段；不另存「象限」，
 * 避免两套事实源（见 architecture §11.4「派生量不落盘」同一口径）。
 */
@Keep
enum class TodoPriority { Low, High }

/** 待办重复规则的类别：每天 / 工作日 / 每周指定星期 / 每月指定日。 */
@Serializable
@Keep
enum class TodoRepeatKind { DAILY, WEEKDAYS, WEEKLY, MONTHLY }

/**
 * 待办重复规则：完成一次后自动生成下一期。
 *
 * - [DAILY]：每天；
 * - [WEEKDAYS]：周一至周五；
 * - [WEEKLY]：每周的 [weekdays]（1=周一…7=周日，默认周一）；
 * - [MONTHLY]：每月的 [dayOfMonth]（1..31，当月天数不足时取月末）。
 */
@Serializable
@Keep
data class TodoRepeat(
    val kind: TodoRepeatKind = TodoRepeatKind.DAILY,
    val weekdays: Set<Int> = emptySet(),
    val dayOfMonth: Int? = null,
) {
    fun normalized(): TodoRepeat = when (kind) {
        TodoRepeatKind.DAILY -> TodoRepeat(TodoRepeatKind.DAILY)

        TodoRepeatKind.WEEKDAYS -> TodoRepeat(TodoRepeatKind.WEEKDAYS, weekdays = setOf(1, 2, 3, 4, 5))

        TodoRepeatKind.WEEKLY -> TodoRepeat(
            kind = TodoRepeatKind.WEEKLY,
            weekdays = weekdays.filterTo(LinkedHashSet()) { it in 1..7 }.ifEmpty { setOf(1) },
        )

        TodoRepeatKind.MONTHLY -> TodoRepeat(
            kind = TodoRepeatKind.MONTHLY,
            dayOfMonth = (dayOfMonth ?: 1).coerceIn(1, 31),
        )
    }
}

/** 按 [repeat] 计算严格晚于 [anchorDay] 的下一次发生日（本地 epochDay）。 */
fun nextTodoOccurrence(anchorDay: Long, repeat: TodoRepeat): Long {
    val rule = repeat.normalized()
    return when (rule.kind) {
        TodoRepeatKind.DAILY -> anchorDay + 1

        TodoRepeatKind.WEEKDAYS -> nextMatchingWeekday(anchorDay, setOf(1, 2, 3, 4, 5))

        TodoRepeatKind.WEEKLY -> nextMatchingWeekday(anchorDay, rule.weekdays.ifEmpty { setOf(1) })

        TodoRepeatKind.MONTHLY -> {
            val anchor = LocalDate.ofEpochDay(anchorDay)
            val dom = rule.dayOfMonth ?: anchor.dayOfMonth
            var month = YearMonth.from(anchor)
            var candidate = month.atDay(dom.coerceAtMost(month.lengthOfMonth()))
            if (!candidate.isAfter(anchor)) {
                month = month.plusMonths(1)
                candidate = month.atDay(dom.coerceAtMost(month.lengthOfMonth()))
            }
            candidate.toEpochDay()
        }
    }
}

private fun nextMatchingWeekday(anchorDay: Long, allowed: Set<Int>): Long {
    var day = anchorDay + 1
    while (LocalDate.ofEpochDay(day).dayOfWeek.value !in allowed) day++
    return day
}

private fun localEpochDay(millis: Long): Long = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()

/**
 * 待办提醒 ↔ 系统日历镜像的提醒归属：
 * - [BOTH]：日历事件带提醒 + Luno 自身提醒（可能双弹）。
 * - [LUNO_ONLY]：只 Luno 提醒，日历事件仅做可见性（默认，不重复弹）。
 * - [CALENDAR_ONLY]：只日历提醒，抑制 Luno 自身提醒。
 */
@Serializable
@Keep
enum class CalendarReminderMode { BOTH, LUNO_ONLY, CALENDAR_ONLY }

/** 镜像的日历事件是否附带提醒（[LUNO_ONLY] 不带）。 */
val CalendarReminderMode.calendarEventHasReminder: Boolean
    get() = this != CalendarReminderMode.LUNO_ONLY

/** Luno 自身是否仍排提醒（[CALENDAR_ONLY] 抑制，交给日历）。 */
val CalendarReminderMode.lunoReminderEnabled: Boolean
    get() = this != CalendarReminderMode.CALENDAR_ONLY

/**
 * 待办与日历镜像冲突时以谁为准：
 * - [TODO_WINS]：待办是唯一事实源，覆盖日历里的修改（默认）。
 * - [CALENDAR_WINS]：日历里被改过的事件（`DIRTY`）不再被待办覆盖。
 */
@Serializable
@Keep
enum class CalendarConflictPolicy { TODO_WINS, CALENDAR_WINS }

/**
 * 一个代办。一次性任务：只有文字 + 完成标记（无 streak / interval / 历史点阵）。
 *
 * 字段：
 * - [text]：代办文字（唯一用户可见内容）。
 * - [done]：是否已完成。
 * - [createdAt]：创建时刻（epoch millis），仅展示用。
 * - [completedAt]：完成时刻（epoch millis），供「完成 N 天后自动清理」；未完成为 null。
 * - [reminder]：一次性提醒（墙钟）；null = 没设提醒。完成待办不清除它：
 *   撤销完成时未来提醒要能恢复，过期提醒则只在界面上显示「已过期」。
 * - [priority]：重要性轴（低 / 高），默认低；[TodoPriority.High] = 重要，[TodoPriority.Low] = 不重要。
 * - [dueDay]：截止日（本地 epochDay）；**与 [reminder] 分离**——「什么时候算逾期」和
 *   「什么时候弹通知」是两件事。null = 没有截止日。
 * - [importedFromCalendar]：true = 从系统日历导入的待办，不参与「待办提醒→系统日历」回写，
 *   避免导入后又镜像回日历造成重复。
 */
@Serializable
@Keep
data class TodoItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val done: Boolean = false,
    val createdAt: Long = 0L,
    val completedAt: Long? = null,
    val reminder: TodoReminder? = null,
    val priority: TodoPriority = TodoPriority.Low,
    val dueDay: Long? = null,
    val importedFromCalendar: Boolean = false,
    /** 重复规则；null = 一次性任务（默认）。 */
    val repeat: TodoRepeat? = null,
    /** 完成本期时自动生成的下一期待办 id（撤销完成时一并移除）。 */
    val nextOccurrenceId: String? = null,
) {

    /**
     * 紧迫性判断用的截止日：显式 [dueDay] 优先；旧数据没有截止日时回落到提醒当天。
     *
     * 回落只在读取时生效，不回写——把「提醒我」擅自当成「截止」会制造假紧迫。
     */
    val effectiveDueDay: Long?
        get() = dueDay ?: reminder?.day
}

/**
 * 代办配置域：代办列表（一次性任务）。
 *
 * 数据流：网格面板部件与管理页都经 `:core:data` 的 `ConfigProvider` 门面读写，
 * 不直接进 `ActionRequest`（应用内状态变更，非可执行 Action）。
 */
@Serializable
@Keep
data class TodoConfig(
    val todos: List<TodoItem> = emptyList(),
    /**
     * 通知「推迟」后多久再提醒一次（分钟）：待办域全局设置，范围
     * [TodoMinSnoozeMinutes]..[TodoMaxSnoozeMinutes]。只影响推迟重弹，不改原提醒时间。
     */
    val reminderSnoozeMinutes: Int = TodoDefaultSnoozeMinutes,
    /**
     * 已完成代办保留天数：完成超 `now − retention` 天写时惰性裁剪，范围
     * [TodoDoneRetentionMinDays]..[TodoDoneRetentionMaxDays]。设置页可调，降低后立即裁剪。
     */
    val doneRetentionDays: Int = TodoDefaultDoneRetentionDays,
    /**
     * 待办提醒镜像到系统日历（写进 Luno 待办专用本地日历）：需 WRITE_CALENDAR。默认关。
     * 由 `TodoCalendarSync` 订阅配置变化做增量同步；关闭时清理已写入的镜像事件。
     */
    val calendarSyncEnabled: Boolean = false,
    /**
     * 镜像事件与 Luno 自身提醒的关系：双提醒 / 仅 Luno / 仅日历。默认仅 Luno（日历只做可见性，不重复弹）。
     * 见 [CalendarReminderMode]：决定日历事件是否附带提醒、以及是否抑制 Luno 自身提醒。
     */
    val calendarReminderMode: CalendarReminderMode = CalendarReminderMode.LUNO_ONLY,
    /** 日历提醒提前量（分钟，0 = 准时）；仅 [CalendarReminderMode] 带日历提醒时生效。 */
    val calendarReminderLeadMinutes: Int = 0,
    /** 冲突策略：待办为准（默认）/ 日历为准。 */
    val calendarConflictPolicy: CalendarConflictPolicy = CalendarConflictPolicy.TODO_WINS,
    /**
     * 记录中心是否展示「接下来日程」（读系统日历）：需 READ_CALENDAR。默认关。
     * 属记录中心的展示开关，随待办域配置/备份走，便于和同步开关放在同一处维护。
     */
    val calendarAgendaEnabled: Boolean = false,
) {

    val pendingCount: Int get() = todos.count { !it.done }

    val doneCount: Int get() = todos.count { it.done }

    fun withReminderSnoozeMinutes(minutes: Int): TodoConfig = copy(reminderSnoozeMinutes = minutes.coerceIn(TodoMinSnoozeMinutes, TodoMaxSnoozeMinutes))

    fun withDoneRetentionDays(days: Int): TodoConfig = copy(doneRetentionDays = normalizeDoneRetentionDays(days))

    /** 清空全部已完成代办（保留未完成）。 */
    fun clearDone(): TodoConfig = copy(todos = todos.filterNot { it.done })

    fun todoById(id: String): TodoItem? = todos.firstOrNull { it.id == id }

    /**
     * 加入一条代办：默认追加到末尾（新建）；传 [index] 时插回该位置。
     * 撤销删除靠它回到原位，而不是落到列表最后；下标越界（例如等待期间被保留期裁剪）
     * 收敛到首/尾，不抛异常。
     */
    fun addTodo(todo: TodoItem, index: Int = todos.size): TodoConfig {
        val at = index.coerceIn(0, todos.size)
        val safe = todo.copy(repeat = todo.repeat?.normalized(), nextOccurrenceId = null)
        if (at == todos.size) return copy(todos = todos + safe)
        return copy(todos = todos.toMutableList().apply { add(at, safe) })
    }

    fun updateTodo(todo: TodoItem): TodoConfig = copy(
        todos = todos.map { if (it.id == todo.id) todo.copy(repeat = todo.repeat?.normalized()) else it },
    )

    fun deleteTodo(todoId: String): TodoConfig = copy(todos = todos.filterNot { it.id == todoId })

    /**
     * 切换完成态：done=true 记录完成时刻（供自动清理），取消完成清空 completedAt。
     * 幂等：状态无变化原样返回（避免无意义写盘）。
     */
    fun toggleTodo(
        todoId: String,
        done: Boolean,
        completedAt: Long = System.currentTimeMillis(),
        completedDay: Long = localEpochDay(completedAt),
    ): TodoConfig {
        val index = todos.indexOfFirst { it.id == todoId }
        if (index < 0) return this
        val current = todos[index]
        if (current.done == done) return this
        val next = todos.toMutableList()
        if (!done) {
            // 取消完成：同时移除完成当下生成的下一期（若还在），避免出现两份待办。
            val followUpId = current.nextOccurrenceId
            next[index] = current.copy(done = false, completedAt = null, nextOccurrenceId = null)
            if (followUpId != null) {
                val followIndex = next.indexOfFirst { it.id == followUpId && !it.done }
                if (followIndex >= 0) next.removeAt(followIndex)
            }
            return copy(todos = next)
        }
        val rule = current.repeat?.normalized()
        if (rule == null) {
            next[index] = current.copy(done = true, completedAt = completedAt)
            return copy(todos = next)
        }
        // 重复任务：完成本期 → 保留本期到已完成区，并生成下一期待办（到期日 / 提醒按偏移平移）。
        val anchor = current.dueDay ?: current.reminder?.day ?: completedDay
        val nextDay = nextTodoOccurrence(anchor, rule)
        val nextReminder = current.reminder?.let { rem ->
            val offset = if (current.dueDay != null) rem.day - current.dueDay else 0L
            rem.copy(day = nextDay + offset)
        }
        val nextDue = when {
            current.dueDay != null -> nextDay
            current.reminder != null -> null
            else -> nextDay
        }
        val followUp = current.copy(
            id = UUID.randomUUID().toString(),
            done = false,
            completedAt = null,
            createdAt = completedAt,
            dueDay = nextDue,
            reminder = nextReminder,
            repeat = rule,
            nextOccurrenceId = null,
        )
        next[index] = current.copy(done = true, completedAt = completedAt, repeat = rule, nextOccurrenceId = followUp.id)
        next.add(index + 1, followUp)
        return copy(todos = next)
    }

    /**
     * 按 [retentionDays] 会被裁掉的已完成条数（设置页「将删除 N 项」的预览）。
     * 与 [pruneDone] 共用同一判定，预览数字与真正落盘结果不会分叉。
     */
    fun countPrunable(nowMillis: Long, retentionDays: Int): Int = todos.count { isPrunable(it, nowMillis, retentionDays) }

    /**
     * 惰性裁剪：移除完成超 `now − retentionDays` 天的代办。无变化原样返回（避免无意义写盘）。
     * 写时调用，存储有界；保留天数见 [doneRetentionDays]，调用方传当前配置值。
     */
    fun pruneDone(nowMillis: Long, retentionDays: Int): TodoConfig {
        val next = todos.filterNot { isPrunable(it, nowMillis, retentionDays) }
        return if (next == todos) this else copy(todos = next)
    }

    /** 该条是否已超过保留期（[countPrunable] 与 [pruneDone] 的唯一判定）。 */
    private fun isPrunable(todo: TodoItem, nowMillis: Long, retentionDays: Int): Boolean {
        val cutoff = nowMillis - normalizeDoneRetentionDays(retentionDays) * DayMillis
        return todo.done && todo.completedAt?.let { it < cutoff } == true
    }
}
