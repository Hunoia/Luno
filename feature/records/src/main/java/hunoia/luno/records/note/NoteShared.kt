package hunoia.luno.records.note

import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 笔记行内边距（与记账 / 待办行同一手感；本模块不在 UI 严格区，按既有页面写法收在文件内）。 */
internal val NoteRowHorizontalPadding = 16.dp
internal val NoteRowVerticalPadding = 12.dp
internal val NoteRowTitleGap = 8.dp

/**
 * 列表行时间：今天只给时分，其余给日期（与记账 / 待办行的信息密度一致）。
 *
 * 数字格式不跟地区走：与记账 CSV 的 `yyyy/M/d` 同一口径，列表行不出现长短不一的本地化日期。
 */
internal fun formatNoteTime(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val dateTime = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    return when (dateTime.toLocalDate()) {
        today -> dateTime.format(HourMinuteFormat)
        else -> dateTime.format(DayFormat)
    }
}

private val DayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/M/d")
private val HourMinuteFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")
