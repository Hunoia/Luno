package hunoia.luno.gridpanel.trend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.theme.ListSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 补录用的日期 + 时间选择：M3 DatePicker + LunoTimePicker 装在居中卡片里。
 *
 * DatePicker 的 selectedDateMillis 是 UTC 零点，这里只取它的 LocalDate，再按系统时区
 * 与选中的时分合成 epoch millis。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendDateTimePickerDialog(
    initialMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val initial = Instant.ofEpochMilli(initialMillis).atZone(zone)
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = initial.toLocalDate()
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli(),
    )
    val timeState = rememberLunoTimePickerState(initial.hour, initial.minute)

    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.trend_record_time_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            DatePicker(state = dateState, showModeToggle = false)
            LunoTimePicker(state = timeState)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            PressTextButton(onClick = dismiss) {
                Text(stringResource(hunoia.luno.design.R.string.cancel))
            }
            PressTextButton(
                onClick = {
                    val selected = dateState.selectedDateMillis
                        ?: initial.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    val date = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                    val millis = date
                        .atTime(timeState.hour, timeState.minute)
                        .atZone(zone)
                        .toInstant()
                        .toEpochMilli()
                    onConfirm(millis)
                    dismiss()
                },
            ) {
                Text(stringResource(hunoia.luno.design.R.string.confirm))
            }
        }
    }
}

/** 日期标签：同年省年份，跨年带年份；与详情页记录分组同源。 */
fun trendDateTimeLabel(atMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val dateTime = Instant.ofEpochMilli(atMillis).atZone(zone)
    val today = LocalDate.now(zone)
    return trendDateText(dateTime.toLocalDate(), today) + " " + trendTimeText(atMillis, zone)
}
