package hunoia.luno.capability.notify

import android.content.Context
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationKind

/**
 * 通知通道的**单一注册表**：类型 → 通道 id / 名称 / 描述 / 默认行为 / 角标。
 *
 * 调用方不再自持通道字符串（历史上 `auto_backup` / `runtime_incidents` / `recognition`
 * 散在各个模块，识别通道名还是硬编码中文）。通道创建后不可变，所以行为只在
 * 「第一次建通道」时生效；要换重要级 / 声音 / 震动只能走系统设置或重建通道
 * （`NotificationDisplaySettings.channelVersions` 自增 → `<id>.v2`）。
 */
internal object NotificationChannelRegistry {

    /** 动作提示（Toast 模式）固定用的通道 id。 */
    const val PROMPT_CHANNEL_ID = "toast_prompt"

    /**
     * 一条通道的定义。
     *
     * [importance] / [sound] / [vibration] / [showBadge] 只在创建时生效。
     */
    data class Entry(
        val baseId: String,
        val nameRes: Int,
        val descriptionRes: Int,
        val importance: NotificationChannelImportance,
        val sound: Boolean,
        val vibration: Boolean,
        val showBadge: Boolean = false,
    )

    fun entry(kind: NotificationKind): Entry = when (kind) {
        NotificationKind.HABIT -> Entry(
            baseId = "habit_reminder",
            nameRes = R.string.notification_channel_habit,
            descriptionRes = R.string.notification_channel_habit_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )

        NotificationKind.TODO -> Entry(
            baseId = "todo_reminder",
            nameRes = R.string.notification_channel_todo,
            descriptionRes = R.string.notification_channel_todo_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )

        NotificationKind.TREND -> Entry(
            baseId = "trend_reminder",
            nameRes = R.string.notification_channel_trend,
            descriptionRes = R.string.notification_channel_trend_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )

        NotificationKind.RECOGNITION -> Entry(
            baseId = "recognition",
            nameRes = R.string.notification_channel_recognition,
            descriptionRes = R.string.notification_channel_recognition_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )

        NotificationKind.BACKUP -> Entry(
            baseId = "auto_backup",
            nameRes = R.string.notification_channel_backup,
            descriptionRes = R.string.notification_channel_backup_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )

        NotificationKind.INCIDENT -> Entry(
            baseId = "runtime_incidents",
            nameRes = R.string.notification_channel_incident,
            descriptionRes = R.string.notification_channel_incident_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
            showBadge = true,
        )

        NotificationKind.PROMPT -> Entry(
            baseId = PROMPT_CHANNEL_ID,
            nameRes = R.string.notification_channel_prompt,
            descriptionRes = R.string.notification_channel_prompt_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )
    }

    /** 当前版本对应的通道 id；[version] ≤ 0 = 基础 id。 */
    fun id(
        kind: NotificationKind,
        version: Int,
    ): String = if (version <= 0) entry(kind).baseId else "${entry(kind).baseId}.v$version"

    /** 通道显示名（聚合摘要的 `{kind}` 占位也用它）。 */
    fun label(
        context: Context,
        kind: NotificationKind,
    ): String = context.getString(entry(kind).nameRes)
}
