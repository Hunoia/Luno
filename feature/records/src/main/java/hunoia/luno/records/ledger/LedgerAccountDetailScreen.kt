package hunoia.luno.records.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.accountMonthTotals
import hunoia.luno.config.model.records.entriesOfAccount
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoPageListScope
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.CardInnerSpacing
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.abs

/**
 * 账户详情：当前余额 + 本月收支 / 转入转出 + 该账户全部流水 + 编辑 / 调整余额。
 *
 * 期初余额不在这里改：余额变化统一走「调整余额」（生成一条普通收支），
 * 这样账户余额与月收支 / 占比 / 预算永远同一口径。
 */
@Composable
fun LedgerAccountDetailScreen(
    accountId: String,
    onBack: () -> Unit,
    onManageAccounts: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val account = config.accountById(accountId)
    var showEdit by remember { mutableStateOf(false) }
    var showAdjust by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    val adjustmentCategoryName = stringResource(R.string.ledger_adjustment_category)
    val invalidBalanceText = stringResource(R.string.ledger_adjust_invalid)

    val balance = remember(config, accountId) {
        config.accountBalances()[accountId] ?: account?.openingBalanceMinor ?: 0L
    }
    val monthTotals = remember(config, accountId) {
        config.accountMonthTotals(YearMonth.now(), accountId)
    }
    // 内联组合 lambda 不捕获裸 Long（Kotlin 2.4 inliner 缺陷），先装箱。
    val balanceBox = remember(balance) { LedgerMinor(balance) }
    val entries = remember(config, accountId) { config.entriesOfAccount(accountId) }
    val entriesByDay = remember(entries) { entries.groupBy { it.occurredEpochDay } }

    LunoPage(
        title = account?.name ?: stringResource(R.string.ledger_asset_account),
        onBack = onBack,
        actions = {
            PressIconButton(onClick = onManageAccounts) {
                Icon(
                    imageVector = LunoIcons.Category.vector,
                    contentDescription = stringResource(R.string.ledger_manage_accounts),
                )
            }
        },
    ) {
        list {
            AccountDetailBody(
                account = account,
                balance = balanceBox,
                monthTotals = monthTotals,
                entriesByDay = entriesByDay,
                config = config,
                onEdit = { showEdit = true },
                onAdjust = { showAdjust = true },
                onEntryClick = { editingEntry = it },
            )
        }
    }

    if (showEdit && account != null) {
        LedgerDefinitionDialog(
            title = stringResource(R.string.ledger_edit_account),
            initialName = account.name,
            initialIconKey = account.iconKey,
            defaultIcon = LunoIcons.AccountBalanceWallet,
            isAccount = true,
            showDirection = false,
            initialDirection = LedgerDirection.EXPENSE,
            initialAccountType = account.accountType ?: LedgerAccountType.OTHER,
            initialOpeningBalanceMinor = account.openingBalanceMinor,
            // 余额变化统一走调整；这里不露出期初余额。
            showOpeningBalance = false,
            onDismissRequest = { showEdit = false },
            onConfirm = { name, iconKey, accountType, opening, _ ->
                scope.launch {
                    LedgerCenter.upsertDefinition(
                        account.copy(
                            name = name,
                            iconKey = iconKey,
                            accountType = accountType,
                            openingBalanceMinor = opening,
                        ),
                    )
                }
                showEdit = false
            },
        )
    }

    if (showAdjust && account != null) {
        TextInputDialog(
            title = stringResource(R.string.ledger_adjust_balance_title),
            label = stringResource(R.string.ledger_adjust_balance_amount),
            initialValue = formatSignedAmountInput(balance),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            validator = { text ->
                if (parseSignedAmountMinor(text) == null) invalidBalanceText else null
            },
            onDismissRequest = { showAdjust = false },
            onConfirm = { text ->
                val target = parseSignedAmountMinor(text) ?: return@TextInputDialog
                scope.launch {
                    LedgerCenter.adjustBalance(
                        accountId = accountId,
                        targetBalanceMinor = target,
                        categoryName = adjustmentCategoryName,
                    )
                }
                showAdjust = false
            },
        )
    }

    editingEntry?.let { entry ->
        LedgerEntrySheet(
            editing = entry,
            onDismissRequest = { editingEntry = null },
        )
    }
}

@Composable
private fun LunoPageListScope.AccountDetailBody(
    account: LedgerDefinition?,
    balance: LedgerMinor,
    monthTotals: hunoia.luno.config.model.records.LedgerAccountMonthTotals,
    entriesByDay: Map<Long, List<LedgerEntry>>,
    config: hunoia.luno.config.model.records.LedgerConfig,
    onEdit: () -> Unit,
    onAdjust: () -> Unit,
    onEntryClick: (LedgerEntry) -> Unit,
) {
    if (account == null) {
        block(key = "account-missing") {
            hunoia.luno.ui.component.feedback.EmptyState(
                message = stringResource(R.string.ledger_assets_empty),
            )
        }
        return
    }
    section {
        item(key = "account-balance") { shape ->
            AccountBalanceCard(shape = shape, account = account, balanceMinor = balance.value)
        }
        item(key = "account-month") { shape ->
            AccountMonthCard(shape = shape, totals = monthTotals)
        }
        item(key = "account-edit") { shape ->
            AccountActionRow(
                shape = shape,
                icon = LunoIcons.Edit,
                title = stringResource(R.string.ledger_edit_account),
                subtitle = stringResource(R.string.ledger_edit_account_desc),
                onClick = onEdit,
            )
        }
        item(key = "account-adjust") { shape ->
            AccountActionRow(
                shape = shape,
                icon = LunoIcons.Tune,
                title = stringResource(R.string.ledger_adjust_balance),
                subtitle = stringResource(R.string.ledger_adjust_balance_hint),
                onClick = onAdjust,
            )
        }
    }
    if (entriesByDay.isEmpty()) {
        block(key = "account-empty") {
            hunoia.luno.ui.component.feedback.EmptyState(
                message = stringResource(R.string.ledger_account_empty),
            )
        }
    } else {
        entriesByDay.entries.forEach { group ->
            val day = LedgerMinor(group.key)
            val dayEntries = group.value
            section(title = formatDayHeader(java.time.LocalDate.ofEpochDay(day.value))) {
                dayEntries.forEach { entry ->
                    item(key = "acc-entry-${entry.id}") { shape ->
                        LedgerEntryRow(
                            shape = shape,
                            entry = entry,
                            config = config,
                            onClick = { onEntryClick(entry) },
                            onLongClick = { onEntryClick(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountBalanceCard(
    shape: Shape,
    account: LedgerDefinition,
    balanceMinor: Long,
) {
    val scheme = MaterialTheme.colorScheme
    val type = account.accountType ?: LedgerAccountType.OTHER
    val due = type == LedgerAccountType.CREDIT && balanceMinor < 0
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = rememberIconVector(ledgerIcon(account)),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = accountTypeLabel(type),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (due) {
                    stringResource(R.string.ledger_credit_due, formatMinorAmount(-balanceMinor))
                } else {
                    formatMinorAmount(balanceMinor)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = if (due || balanceMinor < 0) scheme.error else scheme.onSurface,
            )
        }
    }
}

@Composable
private fun AccountMonthCard(
    shape: Shape,
    totals: hunoia.luno.config.model.records.LedgerAccountMonthTotals,
) {
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.ledger_account_this_month),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerAmount(
                    label = stringResource(R.string.ledger_income),
                    minor = totals.incomeMinor,
                    color = ledgerIncomeColor(),
                    modifier = Modifier.weight(1f),
                )
                LedgerAmount(
                    label = stringResource(R.string.ledger_expense),
                    minor = totals.expenseMinor,
                    color = ledgerExpenseColor(),
                    modifier = Modifier.weight(1f),
                )
                LedgerAmount(
                    label = stringResource(R.string.ledger_net_change),
                    minor = totals.netMinor,
                    emphasized = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.ledger_transfer_in) + " " + formatMinorAmount(totals.transferInMinor),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.ledger_transfer_out) + " " + formatMinorAmount(totals.transferOutMinor),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AccountActionRow(
    shape: Shape,
    icon: LunoIcon,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = rememberIconVector(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
