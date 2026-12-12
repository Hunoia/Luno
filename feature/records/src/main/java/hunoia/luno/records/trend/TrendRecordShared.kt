package hunoia.luno.records.trend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.TrendMaxNoteLength
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.theme.ListSpacing

/**
 * 记录 / 编辑弹窗共用的时间行：时间本身可点，补录标记跟在后面。
 *
 * 两处弹窗只差标题和删除入口，时间行 / 备注输入必须同源，避免一边改一边漂。
 */
@Composable
internal fun TrendRecordTimeRow(
    atMillis: Long,
    backfilled: Boolean,
    onPickTime: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ListSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressTextButton(onClick = onPickTime) {
            Text(
                text = stringResource(R.string.trend_record_time_value, trendDateTimeLabel(atMillis)),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (backfilled) {
            Text(
                text = stringResource(R.string.trend_backfilled),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

/** 未来时间的阻断提示；只在真选了未来时间时占位。 */
@Composable
internal fun TrendFutureTimeWarning(show: Boolean) {
    if (!show) return
    Text(
        text = stringResource(R.string.trend_record_future_time),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

/** 备注输入：两处弹窗共用同一个长度上限与输入形态。 */
@Composable
internal fun TrendNoteField(
    note: String,
    onNoteChange: (String) -> Unit,
) {
    LunoDialogField(
        value = note,
        onValueChange = { onNoteChange(it.take(TrendMaxNoteLength)) },
        label = stringResource(R.string.trend_record_note),
        placeholder = stringResource(R.string.trend_record_note_hint),
        singleLine = false,
        minLines = 2,
    )
}
