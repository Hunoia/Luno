package hunoia.luno.capability.notify

import android.content.Context
import hunoia.luno.capability.notify.R
import hunoia.luno.config.model.notification.NotificationChannelImportance
import hunoia.luno.config.model.notification.NotificationKind

/**
 * 通知通道的**单一注册表**：类型 → 通道 id / 名称 / 描述 / 默认行为 / 角标。
 *
 * 调用方不再自持通道字符串（历史上 `auto_backup` / `runtime_incidents` / `recognition`
 * 散在各个模块，识别通道名还是硬编码中文）。通道创建后不可变，所以行为只在
 * 「第一次建通道」时生效；要换重要级 / 声音 / 震动只能走系统设置或重建通道
 * （`NotificationDisplaySettings.channelVersions` 自增 → `<id>.v2`）。
 *
 * 类型已按用户可调粒度收敛为 4 个（记录提醒 / 系统事件 / 识别提醒 / 动作执行提示）：
 * 习惯 / 待办 / 趋势共用 `records_reminder`，备份失败 / 运行故障共用 `system_event`。
 */
internal object NotificationChannelRegistry {

    /** 动作执行提示（Toast 模式）固定用的通道 id。 */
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
        NotificationKind.REMINDER -> Entry(
            baseId = "records_reminder",
            nameRes = R.string.notification_channel_reminder,
            descriptionRes = R.string.notification_channel_reminder_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
        )

        NotificationKind.SYSTEM -> Entry(
            baseId = "system_event",
            nameRes = R.string.notification_channel_system,
            descriptionRes = R.string.notification_channel_system_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
            showBadge = true,
        )

        NotificationKind.RECOGNITION -> Entry(
            baseId = "recognition",
            nameRes = R.string.notification_channel_recognition,
            descriptionRes = R.string.notification_channel_recognition_desc,
            importance = kind.defaultImportance,
            sound = kind.defaultSound,
            vibration = kind.defaultVibration,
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
