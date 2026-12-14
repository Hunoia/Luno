package hunoia.luno.records.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.accountMonthTotals
import hunoia.luno.config.model.records.entriesOfAccount
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoPageListScope
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.tnum
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.abs

/**
 * 账户详情：当前余额 + 本月收支 / 转入转出 + 该账户全部流水。
 *
 * 期初余额不在这里改：余额变化统一走「调整余额」（生成一条普通收支），
 * 这样账户余额与月收支 / 占比 / 预算永远同一口径。
 *
 * 顶栏 `⋮` 收账户管理：编辑 / 调整余额 / 归档（归档二次确认；最后一个可用账户会被拦下）。
 * 流水与本页其他行一致：点按编辑，长按删除并给 4 秒撤销。
 */
@Composable
fun LedgerAccountDetailScreen(
    accountId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val account = config.accountById(accountId)
    var showEdit by remember { mutableStateOf(false) }
    var showAdjust by remember { mutableStateOf(false) }
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    val undo = rememberLedgerUndoState()
    val menuState = rememberLunoMenuState()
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

    fun deleteWithUndo(entry: LedgerEntry) {
        scope.launch {
            LedgerCenter.deleteEntry(entry.id)
            undo.offer(entry)
        }
    }

    LunoPage(
        title = account?.name ?: stringResource(R.string.ledger_asset_account),
        onBack = onBack,
        actions = {
            if (account != null) {
                LunoMenuIconButton(
                    state = menuState,
                    icon = LunoIcons.MoreVert,
                    contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                )
                LunoDropdownMenu(state = menuState) {
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.ledger_edit_account),
                        leadingIcon = { Icon(LunoIcons.Edit.vector, contentDescription = null) },
                        onClick = { showEdit = true },
                    )
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.ledger_adjust_balance),
                        leadingIcon = { Icon(LunoIcons.Tune.vector, contentDescription = null) },
                        onClick = { showAdjust = true },
                    )
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.ledger_archive_account),
                        isError = true,
                        onClick = {
                            if (config.activeAccounts().size <= 1) {
                                showToast(R.string.ledger_archive_last_account)
                            } else {
                                showArchiveConfirm = true
                            }
                        },
                    )
                }
            }
        },
        floatingContent = {
            LedgerUndoHost(
                state = undo,
                onUndo = { entry ->
                    scope.launch {
                        LedgerCenter.addEntry(entry)
                        if (undo.pending === entry) undo.consume()
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = PageGutter)
                    .navigationBarsPadding()
                    .padding(bottom = ListItemVerticalPadding),
            )
        },
        dialogs = {
            if (showArchiveConfirm && account != null) {
                ConfirmDialog(
                    title = stringResource(R.string.ledger_archive_account),
                    text = stringResource(R.string.ledger_archive_account_text),
                    confirmLabel = stringResource(R.string.ledger_archive),
                    destructive = true,
                    onDismissRequest = { showArchiveConfirm = false },
                    onConfirm = {
                        showArchiveConfirm = false
                        scope.launch {
                            LedgerCenter.archiveDefinition(account.id)
                            onBack()
                        }
                    },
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
                onEntryClick = { editingEntry = it },
                onEntryLongClick = ::deleteWithUndo,
            )
        }
    }

    if (showEdit && account != null) {
        LedgerDefinitionDialog(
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
    onEntryClick: (LedgerEntry) -> Unit,
    onEntryLongClick: (LedgerEntry) -> Unit,
) {
    if (account == null) {
        block(key = "account-missing") {
            hunoia.luno.ui.component.feedback.EmptyState(
                message = stringResource(R.string.ledger_account_missing),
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
            val dayNet = dayEntries.sumOf { entry ->
                when {
                    entry.kind == LedgerEntryKind.TRANSFER -> 0L
                    entry.direction == LedgerDirection.INCOME -> entry.amountMinor
                    else -> -entry.amountMinor
                }
            }
            section(
                title = formatDayHeader(java.time.LocalDate.ofEpochDay(day.value)),
                titleTrailing = {
                    if (dayNet != 0L) {
                        Text(
                            text = (if (dayNet > 0) "+" else "−") + formatMinorAmount(abs(dayNet)),
                            style = MaterialTheme.typography.labelSmall.tnum(),
                            color = if (dayNet > 0) {
                                ledgerIncomeColor()
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
            ) {
                dayEntries.forEach { entry ->
                    item(key = "acc-entry-${entry.id}") { shape ->
                        LedgerEntryRow(
                            shape = shape,
                            entry = entry,
                            config = config,
                            onClick = { onEntryClick(entry) },
                            onLongClick = { onEntryLongClick(entry) },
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
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val render = ledgerIconRender(ledgerIcon(account))
                Icon(
                    imageVector = render.vector,
                    contentDescription = null,
                    tint = render.tint(scheme.onSurfaceVariant),
                )
                Spacer(Modifier.width(CardInnerSpacing))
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
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Text(
                text = stringResource(R.string.ledger_account_this_month),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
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
