package hunoia.luno.records.todo

import hunoia.luno.config.model.records.TodoItem
import hunoia.luno.config.model.records.TodoQuadrant
import hunoia.luno.config.model.records.TodoReminder
import hunoia.luno.config.model.records.TodoReminderLabelKind
import hunoia.luno.config.model.records.label
import hunoia.luno.config.model.records.todoQuadrant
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
 * 列表里的一张「卡」：普通单条待办（[runId] = null）或一张待办组卡（同 [runId] 的子项聚合）。
 *
 * 子项顺序已按展示序整理：未完成按紧迫度 / 提醒时刻在前，已完成划线项在后。
 * 组卡按卡内最紧迫的未完成子项参与紧迫度分区 / 矩阵。
 */
data class TodoUnit(
    val key: String,
    val runId: String? = null,
    val title: String? = null,
    val todos: List<TodoItem>,
) {
    val isGroup: Boolean get() = runId != null

    val pendingTodos: List<TodoItem> get() = todos.filterNot { it.done }

    val doneTodos: List<TodoItem> get() = todos.filter { it.done }

    val allDone: Boolean get() = todos.isNotEmpty() && todos.all { it.done }

    val completedAt: Long? get() = todos.mapNotNull { it.completedAt }.maxOrNull()
}

/** 一组同紧迫度的卡（组卡 + 普通单条），保持展示序。 */
data class TodoUnitGroup(
    val urgency: TodoUrgency,
    val units: List<TodoUnit>,
)

/**
 * 列表投影：未完成卡按紧迫度分组（组序同 [TodoUrgency]）。
 *
 * - 同 [TodoItem.groupRunId] 的子项聚成一张组卡；只要卡里还有未完成子项就是未完成卡，
 *   卡内已完成的子项也留在卡里（划线显示），不落进已完成区；
 * - 组卡的分区 / 排序键取卡内最紧迫的未完成子项（[todoDisplayComparator] 最小者）；
 * - 普通单条待办照旧；已完成组卡与已完成单条由 [doneTodoUnits] 给出。
 */
fun groupPendingUnits(
    todos: List<TodoItem>,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TodoUnitGroup> {
    val comparator = todoDisplayComparator(nowMillis, zone)
    data class Entry(val unit: TodoUnit, val urgency: TodoUrgency, val sortMillis: Long)

    val entries = mutableListOf<Entry>()
    todos
        .filter { it.groupRunId != null }
        .groupBy { it.groupRunId!! }
        .forEach { (runId, items) ->
            val pending = items.filterNot { it.done }
            if (pending.isEmpty()) return@forEach
            val sortedPending = pending.sortedWith(comparator)
            val done = items.filter { it.done }.sortedBy { it.completedAt ?: Long.MAX_VALUE }
            val representative = sortedPending.first()
            entries += Entry(
                unit = TodoUnit(
                    key = "group:$runId",
                    runId = runId,
                    title = items.firstOrNull { !it.groupTitle.isNullOrBlank() }?.groupTitle.orEmpty(),
                    todos = sortedPending + done,
                ),
                urgency = representative.urgency(nowMillis, zone),
                sortMillis = representative.reminder?.toEpochMillis(zone) ?: Long.MAX_VALUE,
            )
        }
    todos
        .filter { it.groupRunId == null && !it.done }
        .forEach { todo ->
            entries += Entry(
                unit = TodoUnit(key = "solo:${todo.id}", todos = listOf(todo)),
                urgency = todo.urgency(nowMillis, zone),
                sortMillis = todo.reminder?.toEpochMillis(zone) ?: Long.MAX_VALUE,
            )
        }
    return TodoUrgency.entries.mapNotNull { urgency ->
        val bucket = entries.filter { it.urgency == urgency }
        if (bucket.isEmpty()) {
            null
        } else {
            TodoUnitGroup(
                urgency = urgency,
                units = bucket.sortedBy { it.sortMillis }.map { it.unit },
            )
        }
    }
}

/** 已完成区的卡：整卡全部完成的组卡 + 已完成的普通单条，按完成时刻倒序（刚完成在上）。 */
fun doneTodoUnits(todos: List<TodoItem>): List<TodoUnit> {
    val units = mutableListOf<TodoUnit>()
    todos
        .filter { it.groupRunId != null }
        .groupBy { it.groupRunId!! }
        .forEach { (runId, items) ->
            if (items.isNotEmpty() && items.all { it.done }) {
                units += TodoUnit(
                    key = "group:$runId",
                    runId = runId,
                    title = items.firstOrNull { !it.groupTitle.isNullOrBlank() }?.groupTitle.orEmpty(),
                    todos = items.sortedBy { it.completedAt ?: Long.MAX_VALUE },
                )
            }
        }
    todos
        .filter { it.groupRunId == null && it.done }
        .forEach { todo -> units += TodoUnit(key = "solo:${todo.id}", todos = listOf(todo)) }
    return units.sortedByDescending { it.completedAt ?: Long.MIN_VALUE }
}

/** 组卡落入矩阵时的象限：按卡内最紧迫的未完成子项（没有则取首项）判定。 */
fun todoUnitQuadrant(unit: TodoUnit, today: Long): TodoQuadrant {
    val representative = unit.pendingTodos.firstOrNull() ?: unit.todos.first()
    return todoQuadrant(representative, today)
}

/** 未完成卡按象限投影（矩阵页复用列表页算好的同一批卡）。 */
fun quadrantTodoUnits(units: List<TodoUnit>, today: Long): Map<TodoQuadrant, List<TodoUnit>> = TodoQuadrant.entries.associateWith { quadrant ->
    units.filter { todoUnitQuadrant(it, today) == quadrant }
}

/**
 * 未完成分区是否要画标题：只有一个非空分区时省掉标题。
 * 少量待办（例如全是无提醒）配一排分区头只会更吵；两个以上分区才需要「已过期 / 今天」的区分。
 */
fun showUnitSectionHeaders(groups: List<TodoUnitGroup>): Boolean = groups.size > 1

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
