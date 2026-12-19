package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 「推迟」默认时长：30 分钟。 */
const val EntryDefaultSnoozeMinutes = 30

/** 「推迟」可选范围（分钟）：1 分钟 – 6 小时。 */
const val EntryMinSnoozeMinutes = 1
const val EntryMaxSnoozeMinutes = 6 * 60

/** 单个记录项每日目标次数上限。 */
const val EntryMaxDailyTarget = 20

/** 单个记录项最多提醒时间数。 */
const val EntryMaxReminders = 6

/** 明细保留天数（旧习惯口径；事件模型第一版不做裁剪，仅作统计窗口默认值）。 */
const val EntryDetailDays = 365

/** 一个提醒时间（本地时区，24 小时制）。 */
@Serializable
@Keep
data class EntryReminderTime(
    val hour: Int = 20,
    val minute: Int = 0,
) {
    /** 当天分钟数，便于排序 / 去重 / 调度。 */
    val minutesOfDay: Int
        get() = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59)
}

/** 排序 + 去重 + 限流到 [EntryMaxReminders]；编辑页、调度与通知共用同一口径。 */
fun normalizeReminderTimes(times: List<EntryReminderTime>): List<EntryReminderTime> = times
    .map { EntryReminderTime(it.hour.coerceIn(0, 23), it.minute.coerceIn(0, 59)) }
    .distinctBy { it.minutesOfDay }
    .sortedBy { it.minutesOfDay }
    .take(EntryMaxReminders)
