package hunoia.luno.gridpanel.ledger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.theme.ListSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 记账日期选择（只取日期，无时间）：可补录，不允许选未来。
 *
 * 口径照 `TrendDateTimePicker`：DatePicker 用 UTC 起点换算 epochDay，选完由调用方收口。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LedgerDatePickerDialog(
    initialEpochDay: Long,
    maxEpochDay: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val initial = LocalDate.ofEpochDay(initialEpochDay)
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.ledger_date),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            DatePicker(state = dateState, showModeToggle = false)
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            PressTextButton(onClick = dismiss) {
                Text(stringResource(hunoia.luno.design.R.string.cancel))
            }
            PressTextButton(
                onClick = {
                    val millis = dateState.selectedDateMillis
                        ?: initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    // 不允许未来：选了未来日期按今天落账。
                    onConfirm(picked.toEpochDay().coerceAtMost(maxEpochDay))
                },
            ) {
                Text(stringResource(hunoia.luno.design.R.string.confirm))
            }
        }
    }
}
