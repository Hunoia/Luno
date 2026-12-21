package hunoia.luno.records.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.monthSummary
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.tnum
import java.time.YearMonth

/**
 * 记录中心的记账聚合卡（与笔记卡同组双列）：本月支出 / 结余 + 快记入口。
 *
 * 只读（写入走快记弹层与记账页）；净资产等明细留在记账页，不移到窄卡里挤成省略号。
 */
@Composable
fun LedgerSummaryTile(
    onOpen: () -> Unit,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val scheme = MaterialTheme.colorScheme
    val summary = YearMonth.now().let { config.monthSummary(it) }
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = ListItemVerticalPadding),
            // 与笔记卡等高时，三段内容分居上 / 中 / 下，两卡的「大数字」自然对齐。
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.ledger_month_expense),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PressIconButton(onClick = onQuickAdd) {
                    Icon(
                        imageVector = LunoIcons.Add.vector,
                        contentDescription = stringResource(R.string.ledger_add_entry),
                    )
                }
            }
            Text(
                text = formatMinorAmount(summary.totalExpenseMinor),
                style = MaterialTheme.typography.titleLarge.tnum(),
                color = ledgerExpenseColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${stringResource(R.string.ledger_balance)} ${formatMinorAmount(summary.balanceMinor)}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
