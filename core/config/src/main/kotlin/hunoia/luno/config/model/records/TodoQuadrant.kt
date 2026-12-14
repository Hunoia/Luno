package hunoia.luno.config.model.records

import androidx.annotation.Keep

/**
 * 艾森豪威尔四象限：**派生量**，不落盘。
 *
 * - 紧迫性：截止日 ≤ 今天（今天到期也算紧迫）；
 * - 重要性：[TodoPriority.High]（默认；只有 [TodoPriority.Low] 算不重要）。
 *
 * 两个轴都来自用户输入（截止日 / 优先级），象限只是投影；拖动或快捷调整改的是
 * 底层字段，任务本身不搬家（参考 TickTick 的矩阵规则实现）。
 */
@Keep
enum class TodoQuadrant {
    /** 重要且紧迫：马上做。 */
    Do,

    /** 重要不紧迫：安排时间。 */
    Schedule,

    /** 紧迫不重要：交出去 / 快速清掉。 */
    Delegate,

    /** 都不：删掉。 */
    Drop,
}

/** 紧迫性轴：有截止日且不晚于今天。没有截止日一律不算紧迫。 */
fun TodoItem.isUrgent(today: Long): Boolean = effectiveDueDay?.let { it <= today } == true

/** 重要性轴：[TodoPriority.High] = 重要（默认），[TodoPriority.Low] = 不重要。 */
fun TodoItem.isImportant(): Boolean = priority == TodoPriority.High

/** 一条件办落在哪个象限。 */
fun todoQuadrant(todo: TodoItem, today: Long): TodoQuadrant = when {
    todo.isUrgent(today) && todo.isImportant() -> TodoQuadrant.Do
    todo.isUrgent(today) -> TodoQuadrant.Delegate
    todo.isImportant() -> TodoQuadrant.Schedule
    else -> TodoQuadrant.Drop
}

/** 象限的固定展示序：Do → Schedule → Delegate → Drop。 */
fun quadrantTodos(todos: List<TodoItem>, today: Long): Map<TodoQuadrant, List<TodoItem>> = TodoQuadrant.entries.associateWith { quadrant ->
    todos.filter { todoQuadrant(it, today) == quadrant }
}
