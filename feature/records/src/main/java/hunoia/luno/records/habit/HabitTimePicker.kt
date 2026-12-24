package hunoia.luno.records.habit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing

/**
 * 提醒时间选择：M3 表盘（[LunoTimePicker]）装在底部锚定卡片里。
 *
 * 只走底部锚定卡片承载，不用 M3 默认居中 AlertDialog
 *（ui-guidelines §4.4 禁止直接用默认居中弹窗）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int, weekdays: Set<Int>) -> Unit,
    initialWeekdays: Set<Int> = emptySet(),
) {
    val state = rememberLunoTimePickerState(initialHour, initialMinute)
    var weekdays by remember(initialHour, initialMinute) {
        mutableStateOf<Set<Int>>(initialWeekdays.filterTo(LinkedHashSet()) { it in 1..7 })
    }
    val labels = stringArrayResource(R.array.habit_weekdays)
    AnchoredDialog(
        onDismiss = onDismiss,
    ) { dismiss ->
        Text(
            text = stringResource(R.string.habit_reminder_time),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoTimePicker(state = state)
        Text(
            text = stringResource(R.string.habit_reminder_weekdays),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            (1..7).forEach { day ->
                PressFilterChip(
                    selected = day in weekdays,
                    onClick = {
                        weekdays = if (day in weekdays) weekdays - day else weekdays + day
                    },
                    label = { Text(labels.getOrElse(day - 1) { day.toString() }) },
                )
            }
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(state.hour, state.minute, weekdays)
                dismiss()
            },
        )
    }
}

/** 下一个提醒时间：最后一个时间 + 1 小时（空列表用 20:00），封顶 23:59。 */
internal fun nextReminderTime(times: List<hunoia.luno.config.model.records.EntryReminderTime>): hunoia.luno.config.model.records.EntryReminderTime {
    if (times.isEmpty()) return hunoia.luno.config.model.records.EntryReminderTime()
    val last = times.maxByOrNull { it.minutesOfDay } ?: return hunoia.luno.config.model.records.EntryReminderTime()
    val next = (last.minutesOfDay + 60).coerceAtMost(23 * 60 + 59)
    return hunoia.luno.config.model.records.EntryReminderTime(next / 60, next % 60)
}
