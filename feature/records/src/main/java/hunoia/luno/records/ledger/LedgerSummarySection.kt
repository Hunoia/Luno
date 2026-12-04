package hunoia.luno.records.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.monthSummary
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import java.time.YearMonth

/**
 * 记录中心的记账聚合卡：本月支出 / 结余一行摘要 + 「记一笔」快记 + 进记账页。
 * 只读（写入走快记弹层与记账页），照习惯 / 待办「摘要 + 轻操作」的中心口径。
 */
@Composable
fun LedgerSummarySection(
    onOpen: () -> Unit,
    onQuickAdd: () -> Unit,
) {
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val scheme = MaterialTheme.colorScheme
    val summary = YearMonth.now().let { config.monthSummary(it) }
    group(title = stringResource(R.string.ledger_this_month)) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressClickable(onClick = onOpen)
                        .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "${stringResource(R.string.ledger_expense)} ${formatMinorAmount(summary.totalExpenseMinor)}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${stringResource(R.string.ledger_balance)} ${formatMinorAmount(summary.balanceMinor)} · " +
                                "${stringResource(R.string.ledger_net_worth)} ${formatMinorAmount(config.netWorthMinor())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    PressIconButton(onClick = onQuickAdd) {
                        Icon(
                            imageVector = LunoIcons.Add.vector,
                            contentDescription = stringResource(R.string.ledger_add_entry),
                        )
                    }
                }
            }
        }
    }
}
