package hunoia.luno.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.currentStreakOf
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.hasCalendarSemantics
import java.time.LocalDate

/**
 * 记录项桌面部件（点阵 / 热力图）共用的绑定投影。
 *
 * [HabitWidget] 与 [HeatmapWidget] 是两种呈现形态（各自 Glance provider 身份不变），
 * 但「读每实例 state → 取绑定 Entry → 派生 checks / counts / 连续天数 / 标题 / 空态文案」
 * 只此一份，避免两个部件各写一套解析后语义漂移。
 */
internal data class WidgetEntryBinding(
    val entry: Entry?,
    val today: Long,
    val checks: Set<Long>,
    val counts: Map<Long, Int>,
    val target: Int,
    val interval: Int,
    val streak: Long,
    val titleText: String,
    val emptyText: String,
)

/** 解析当前实例绑定的记录项；只接受打卡 / 步进语义（`hasCalendarSemantics`）。 */
internal fun bindWidgetEntry(
    context: Context,
    config: EntryConfig,
    prefs: Preferences,
): WidgetEntryBinding {
    val entryId = prefs[WidgetStateKeys.HABIT_ID].orEmpty()
    val entry = config.entryById(entryId)?.takeIf { it.hasCalendarSemantics }
    val today = LocalDate.now().toEpochDay()
    val ledger = entry?.let { config.dayLedger(it) }
    val target = entry?.safeDailyTarget?.toInt()?.coerceAtLeast(1) ?: 1
    val streak = entry?.let { config.currentStreakOf(it, today) } ?: 0L
    // 未绑定（放置配置被取消 / 旧版本没写入 id）不能报「记录项已删除」。
    val emptyText = context.getString(
        if (entryId.isNotEmpty()) R.string.widget_habit_missing else R.string.widget_habit_unconfigured,
    )
    val titleText = entry?.let {
        context.resources.getQuantityString(R.plurals.widget_habit_streak, streak.toInt(), it.name, streak)
    } ?: ""
    return WidgetEntryBinding(
        entry = entry,
        today = today,
        checks = ledger?.checks.orEmpty(),
        counts = ledger?.counts.orEmpty(),
        target = target,
        interval = entry?.interval ?: 1,
        streak = streak,
        titleText = titleText,
        emptyText = emptyText,
    )
}
