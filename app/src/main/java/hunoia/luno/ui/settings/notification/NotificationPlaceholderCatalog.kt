package hunoia.luno.ui.settings.notification

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.recognition.RecognitionNotificationPlaceholders
import hunoia.luno.records.reminder.habit.HabitReminderNotifier
import hunoia.luno.records.reminder.todo.TodoReminderNotifier
import hunoia.luno.records.reminder.trend.TrendReminderNotifier

/**
 * 通知类型 → 调用方声明的模板占位。
 *
 * 占位由各调用方维护（token + 本地化含义），设置页只做这张映射；新增通知类型时
 * 在这里补一行，不允许在 UI 里再写一张所有类型混在一起的静态占位表。
 * 记录提醒合并了习惯 / 待办 / 趋势，占位取三者的并集（同名 token 由先出现者定义）。
 */
internal fun notificationPlaceholders(kind: NotificationKind): List<NotificationPlaceholder> = when (kind) {
    NotificationKind.REMINDER ->
        HabitReminderNotifier.placeholders +
            TodoReminderNotifier.placeholders +
            TrendReminderNotifier.placeholders

    NotificationKind.RECOGNITION -> RecognitionNotificationPlaceholders.placeholders

    NotificationKind.SYSTEM,
    NotificationKind.PROMPT,
    -> emptyList()
}
