package hunoia.luno.ui.component.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hunoia.luno.ui.component.input.LunoTimePicker
import hunoia.luno.ui.component.input.rememberLunoTimePickerState
import hunoia.luno.ui.theme.ListSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 日期 + 时间选择弹层：M3 DatePicker + [LunoTimePicker] 装在底部卡片里。
 *
 * 日期取 UTC 零点换算出 `LocalDate`，再按系统时区与选中时分合成 epoch millis；
 * 「未来时间禁止保存」由调用方在提交时判断（与补录语义一致，组件不猜业务边界）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LunoDateTimePickerDialog(
    title: String,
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
            text = title,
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
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                val selected = dateState.selectedDateMillis
                    ?: initial.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val date = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                onConfirm(
                    date.atTime(timeState.hour, timeState.minute)
                        .atZone(zone)
                        .toInstant()
                        .toEpochMilli(),
                )
            },
        )
    }
}
