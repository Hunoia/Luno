package hunoia.luno.records.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import hunoia.luno.records.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor
import java.time.YearMonth

/**
 * 记账月份选择：年步进 + 12 个月格；点某个月立即回调。
 *
 * 与 DatePicker 只取月粒度不同（记账按月浏览），所以自绘一个轻量年月选择器。
 */
@Composable
fun LedgerMonthPickerDialog(
    current: YearMonth,
    onDismiss: () -> Unit,
    onConfirm: (YearMonth) -> Unit,
) {
    var year by remember(current) { mutableIntStateOf(current.year) }
    val scheme = MaterialTheme.colorScheme
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.ledger_pick_month),
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PressIconButton(onClick = { year -= 1 }) {
                Icon(
                    imageVector = LunoIcons.ChevronRight.vector,
                    contentDescription = stringResource(R.string.ledger_month_prev),
                    modifier = Modifier.rotate(180f),
                )
            }
            Text(
                text = year.toString(),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            PressIconButton(onClick = { year += 1 }) {
                Icon(
                    imageVector = LunoIcons.ChevronRight.vector,
                    contentDescription = stringResource(R.string.ledger_month_next),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(RowTrailingGap)) {
            (1..12).chunked(4).forEach { rowMonths ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RowTrailingGap),
                ) {
                    rowMonths.forEach { m ->
                        val selected = year == current.year && m == current.monthValue
                        val style = if (selected) {
                            Modifier.background(scheme.primaryContainer)
                        } else {
                            Modifier.background(cardSurfaceColor())
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(SmallShape)
                                .then(style)
                                .pressClickable { onConfirm(YearMonth.of(year, m)) }
                                .padding(vertical = ListItemVerticalPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.ledger_month_short, m),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f))
            PressTextButton(onClick = dismiss) {
                Text(stringResource(hunoia.luno.design.R.string.cancel))
            }
        }
    }
}
