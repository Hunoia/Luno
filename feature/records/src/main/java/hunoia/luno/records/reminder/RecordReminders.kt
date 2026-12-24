package hunoia.luno.records.reminder

import android.content.Context
import hunoia.luno.records.reminder.entry.EntryReminderScheduler
import hunoia.luno.records.reminder.todo.TodoGroupScheduler
import hunoia.luno.records.reminder.todo.TodoReminderScheduler

/**
 * 记录提醒统一入口。
 *
 * 系统触发（开机 / 包替换 / 改时间）与进程启动只调这里，内部按域分派到
 * Entry / Todo 两个策略调度器；新增记录域时在这里补一行，不依赖各调用点各自记得排。
 */
object RecordReminders {

    fun startObserving(context: Context) {
        EntryReminderScheduler.startObserving(context)
        TodoReminderScheduler.startObserving(context)
        TodoGroupScheduler.startObserving(context)
    }

    fun rescheduleAll(context: Context) {
        EntryReminderScheduler.rescheduleAll(context)
        TodoGroupScheduler.rescheduleAll(context)
        TodoReminderScheduler.rescheduleAll(context)
    }
}
