package hunoia.luno.records.todo

import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.config.model.records.TodoReminderLabelKind
import hunoia.luno.config.model.records.label
import java.time.Instant
import java.time.ZoneId

/**
 * 待办紧迫度（未完成行的分组与排序依据，代办页列表用）。
 *
 * 展示优先级 = [ordinal]：已过期最上，其次今天，再是即将（明天及以后），最后无提醒。
 * 分类复用 `:core:domain` 的 [TodoReminder.label]（已过期 / 今天 / 明天 / 其它日期），
 * 避免与提醒文案的判断分叉。
 */
enum class TodoUrgency {
    Overdue,
    Today,
    Upcoming,
    NoReminder,
}

/** 一组未完成待办：同一紧迫度，保持原创建顺序。 */
data class TodoGroup(
    val urgency: TodoUrgency,
    val todos: List<TodoItem>,
)

/**
 * [todo] 的紧迫度；既没有截止日也没有提醒恒为 [TodoUrgency.NoReminder]。
 *
 * 有显式截止日时按「日」判定（截止日当天不算过期，一整天都有效）；
 * 旧数据只有提醒时沿用提醒的「日 + 分钟」口径（过点即过期），行为不变。
 */
fun TodoItem.urgency(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): TodoUrgency {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
    dueDay?.let { due ->
        return when {
            due < today -> TodoUrgency.Overdue
            due == today -> TodoUrgency.Today
            else -> TodoUrgency.Upcoming
        }
    }
    val reminder = reminder ?: return TodoUrgency.NoReminder
    return when (reminder.label(nowMillis, zone).kind) {
        TodoReminderLabelKind.OVERDUE -> TodoUrgency.Overdue

        TodoReminderLabelKind.TODAY -> TodoUrgency.Today

        TodoReminderLabelKind.TOMORROW,
        TodoReminderLabelKind.DATE,
        -> TodoUrgency.Upcoming
    }
}

/**
 * 未完成待办的展示序（待办页 / 面板部件 / 桌面部件共用一份）：
 * 先按紧迫度（[TodoUrgency] 声明序：已过期 → 今天 → 即将 → 无提醒），
 * 组内按提醒时刻**升序**（最早到期在前）。无提醒的次键取 [Long.MAX_VALUE]，
 * 稳定排序让它保持原创建顺序排在最后。
 */
fun todoDisplayComparator(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Comparator<TodoItem> = compareBy<TodoItem> { it.urgency(nowMillis, zone).ordinal }
    .thenBy { it.reminder?.toEpochMillis(zone) ?: Long.MAX_VALUE }

/** 未完成列表按 [todoDisplayComparator] 排序（部件用：不分组，直接给有序平铺列表）。 */
fun sortPending(
    todos: List<TodoItem>,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TodoItem> = todos.sortedWith(todoDisplayComparator(nowMillis, zone))

/**
 * 未完成按紧迫度分组，组序固定为 [TodoUrgency] 声明序（已过期 → 无提醒）；
 * 空组不保留，组内按 [todoDisplayComparator] 排序（有提醒的按时间升序，无提醒保持创建顺序）。
 */
fun groupPending(
    todos: List<TodoItem>,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TodoGroup> {
    // 先按紧迫度分桶：每个待办只判一次 urgency（原实现每个分组各扫一遍、同一待办重复判 4 次）。
    val buckets = HashMap<TodoUrgency, MutableList<TodoItem>>()
    todos.forEach { todo ->
        buckets.getOrPut(todo.urgency(nowMillis, zone)) { mutableListOf() } += todo
    }
    return TodoUrgency.entries.mapNotNull { urgency ->
        buckets[urgency]
            ?.sortedWith(todoDisplayComparator(nowMillis, zone))
            ?.takeIf { it.isNotEmpty() }
            ?.let { TodoGroup(urgency, it) }
    }
}

/**
 * 未完成分区是否要画标题：只有一个非空分区时省掉标题。
 * 少量待办（例如全是无提醒）配一排分区头只会更吵；两个以上分区才需要「已过期 / 今天」的区分。
 */
fun showSectionHeaders(groups: List<TodoGroup>): Boolean = groups.size > 1

/**
 * 行内提醒的色调：过期 = error，今天/明天 = 主色，其它未来日期 = 中性。
 * 无提醒不显示提醒行，不产生色调。
 */
enum class ReminderTone {
    Overdue,
    Soon,
    Neutral,
}

fun TodoReminder.tone(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): ReminderTone = when (label(nowMillis, zone).kind) {
    TodoReminderLabelKind.OVERDUE -> ReminderTone.Overdue

    TodoReminderLabelKind.TODAY,
    TodoReminderLabelKind.TOMORROW,
    -> ReminderTone.Soon

    TodoReminderLabelKind.DATE -> ReminderTone.Neutral
}
