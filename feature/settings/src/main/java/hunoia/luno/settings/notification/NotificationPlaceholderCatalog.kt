package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.recognition.RecognitionNotificationPlaceholders
import hunoia.luno.records.reminder.entry.EntryReminderNotifier
import hunoia.luno.records.reminder.todo.TodoReminderNotifier
import hunoia.luno.settings.R

/**
 * 通知类型 → 调用方声明的模板占位。
 *
 * 占位由各调用方维护（token + 本地化含义），设置页只做这张映射；新增通知类型时
 * 在这里补一行，不允许在 UI 里再写一张所有类型混在一起的静态占位表。
 * 记录提醒（Entry / Todo）占位取两者并集（同名 token 由先出现者定义）。
 */
internal fun notificationPlaceholders(kind: NotificationKind): List<NotificationPlaceholder> = when (kind) {
    NotificationKind.REMINDER ->
        EntryReminderNotifier.placeholders +
            TodoReminderNotifier.placeholders

    NotificationKind.RECOGNITION -> RecognitionNotificationPlaceholders.placeholders

    NotificationKind.SYSTEM,
    NotificationKind.PROMPT,
    -> emptyList()
}

/** 同类聚合摘要模板的固定占位（由 `NotificationGrouping.summaryContent` 替换）。 */
internal val aggregationPlaceholders: List<NotificationPlaceholder> = listOf(
    NotificationPlaceholder("count", R.string.notification_aggregation_placeholder_count),
    NotificationPlaceholder("kind", R.string.notification_aggregation_placeholder_kind),
    NotificationPlaceholder("latest", R.string.notification_aggregation_placeholder_latest),
)

/** 内置直给内容 token：所有呈现文案模板都可用。 */
internal val builtInTextPlaceholders: List<NotificationPlaceholder> = listOf(
    NotificationPlaceholder("title", R.string.notification_token_title),
    NotificationPlaceholder("body", R.string.notification_token_body),
    NotificationPlaceholder("capsule", R.string.notification_token_capsule),
)

/** 动作模板专用的上下文 token。 */
internal val actionTitlePlaceholder = NotificationPlaceholder("actionTitle", R.string.notification_token_action_title)

/** 进度模板专用的上下文 token。 */
internal val progressPercentPlaceholder = NotificationPlaceholder("percent", R.string.notification_token_percent)

/** 业务占位优先：同名业务 token 覆盖内置 token，只保留一份菜单项。 */
internal fun withBuiltInPlaceholders(
    placeholders: List<NotificationPlaceholder>,
): List<NotificationPlaceholder> {
    val callerTokens = placeholders.mapTo(mutableSetOf()) { it.token }
    return builtInTextPlaceholders.filterNot { it.token in callerTokens } + placeholders
}
