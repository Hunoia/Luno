package hunoia.luno.records.trend

import android.text.format.DateFormat
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.records.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun trendGoalLabel(direction: EntryGoalDirection): String = stringResource(
    when (direction) {
        EntryGoalDirection.LOWER_IS_BETTER -> R.string.trend_goal_lower
        EntryGoalDirection.HIGHER_IS_BETTER -> R.string.trend_goal_higher
        EntryGoalDirection.NEUTRAL -> R.string.trend_goal_neutral
    },
)

@Composable
fun trendRangeLabel(range: TrendRange): String = stringResource(
    when (range) {
        TrendRange.DAYS_7 -> R.string.trend_range_7
        TrendRange.DAYS_30 -> R.string.trend_range_30
        TrendRange.DAYS_90 -> R.string.trend_range_90
        TrendRange.YEAR -> R.string.trend_range_year
        TrendRange.ALL -> R.string.trend_range_all
    },
)

/** 字段展示名：派生字段允许空名，回落「计算值」；测量字段单值时回落记录项名。 */
@Composable
fun entryFieldLabel(entry: Entry, field: EntryField, index: Int): String = field.name.trim().ifEmpty {
    val measured = entry.effectiveFields.filter { it.isMeasured }
    if (field.isDerived) {
        stringResource(R.string.trend_field_default_derived)
    } else if (measured.size <= 1) {
        entry.name
    } else {
        val measuredIndex = measured.indexOfFirst { it.id == field.id }
        stringResource(R.string.trend_slot_value, (measuredIndex.takeIf { it >= 0 } ?: index) + 1)
    }
}

/** 涨跌颜色：朝目标方向是好（主色），反方向是坏（错误色），中立/无变化用次级文字色。 */
@Composable
fun trendDeltaColor(delta: Double?, direction: EntryGoalDirection): Color {
    if (delta == null || delta == 0.0 || direction == EntryGoalDirection.NEUTRAL) {
        return MaterialTheme.colorScheme.onSurfaceVariant
    }
    val good = when (direction) {
        EntryGoalDirection.LOWER_IS_BETTER -> delta < 0
        EntryGoalDirection.HIGHER_IS_BETTER -> delta > 0
        EntryGoalDirection.NEUTRAL -> true
    }
    return if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
}

/**
 * 涨跌的紧凑写法：`↑0.3` / `↓0.3` / `→0`。
 *
 * 用箭头替代「较上次」这类标签，卡片上只留符号与数字；单位由调用方拼。
 */
fun trendDeltaArrow(delta: Double, decimals: Int): String {
    val arrow = when {
        delta > 0 -> "↑"
        delta < 0 -> "↓"
        else -> "→"
    }
    return arrow + formatTrendValue(abs(delta), decimals)
}

@Composable
fun trendMomentLabel(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val dateTime = Instant.ofEpochMilli(atMillis).atZone(zone)
    val locale = LocalConfiguration.current.locales[0]
    val time = dateTime.format(
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale),
    )
    val today = LocalDate.now(zone)
    return when (dateTime.toLocalDate()) {
        today -> stringResource(R.string.trend_time_today, time)
        today.minusDays(1) -> stringResource(R.string.trend_time_yesterday, time)
        else -> trendDateText(dateTime.toLocalDate(), today, locale) + " " + time
    }
}

@Composable
fun trendDayTitle(day: LocalDate, today: LocalDate): String {
    val locale = LocalConfiguration.current.locales[0]
    return when (day) {
        today -> stringResource(R.string.trend_day_today)
        today.minusDays(1) -> stringResource(R.string.trend_day_yesterday)
        else -> trendDateText(day, today, locale)
    }
}

/** 本地化日期：同年省年份，跨年带年份；用系统日期骨架，不硬编码「月日」顺序。 */
fun trendDateText(day: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
    val skeleton = if (day.year == today.year) "MMMd" else "yMMMd"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return day.format(DateTimeFormatter.ofPattern(pattern, locale))
}

/** 记录时间（只给时刻，日期在组头）。 */
fun trendTimeText(atMillis: Long, zone: ZoneId, locale: Locale = Locale.getDefault()): String = Instant.ofEpochMilli(atMillis)
    .atZone(zone)
    .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
