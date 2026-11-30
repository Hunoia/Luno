package hunoia.luno.ui.settings.notification

import hunoia.luno.config.model.NotificationKind
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.gridpanel.reminder.habit.HabitReminderNotifier
import hunoia.luno.gridpanel.reminder.todo.TodoReminderNotifier
import hunoia.luno.gridpanel.reminder.trend.TrendReminderNotifier
import hunoia.luno.recognition.RecognitionNotificationPlaceholders

/**
 * 通知类型 → 调用方声明的模板占位。
 *
 * 占位由各调用方维护（token + 本地化含义），设置页只做这张映射；新增通知类型时
 * 在这里补一行，不允许在 UI 里再写一张所有类型混在一起的静态占位表。
 */
internal fun notificationPlaceholders(kind: NotificationKind): List<NotificationPlaceholder> = when (kind) {
    NotificationKind.HABIT -> HabitReminderNotifier.placeholders

    NotificationKind.TODO -> TodoReminderNotifier.placeholders

    NotificationKind.TREND -> TrendReminderNotifier.placeholders

    NotificationKind.RECOGNITION -> RecognitionNotificationPlaceholders.placeholders

    NotificationKind.BACKUP,
    NotificationKind.INCIDENT,
    NotificationKind.PROMPT,
    -> emptyList()
}
