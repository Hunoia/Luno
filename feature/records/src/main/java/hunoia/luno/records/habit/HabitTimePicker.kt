package hunoia.luno.records.habit

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.records.R
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons

/**
 * 提醒时间选择：M3 表盘（[LunoTimePicker]）装在底部锚定卡片里。
 *
 * 只走底部锚定卡片承载，不用 M3 默认居中 AlertDialog
 *（ui-guidelines §4.4 禁止直接用默认居中弹窗）。
 */
@Composable
internal fun HabitTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val state = rememberLunoTimePickerState(initialHour, initialMinute)
    AnchoredDialog(
        onDismiss = onDismiss,
    ) { dismiss ->
        Text(
            text = stringResource(R.string.habit_reminder_time),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoTimePicker(state = state)
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onConfirm(state.hour, state.minute)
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
