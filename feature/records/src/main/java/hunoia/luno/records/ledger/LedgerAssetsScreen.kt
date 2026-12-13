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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.TileInnerPadding
import kotlinx.coroutines.launch

/**
 * 资产页：净资产 + 按类型分组的账户余额；**账户管理在本页**。
 *
 * 底栏「新建账户」；点账户行进账户详情（编辑 / 调整余额 / 归档）；归档账户行可就地恢复或删除
 * （删除只移除账户定义，流水保留）。
 * 两个入口共用本页：记账页左滑的覆盖面板（[LedgerAssetsPanel]，`onBack` = 收面板）
 * 与未来可能的导航入口——内容只有这一份 Luno 模板实现。
 */
@Composable
fun LedgerAssetsScreen(
    onBack: () -> Unit,
    onOpenAccount: (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val balances = remember(config) { config.accountBalances() }
    val accounts = config.accounts()
    val active = accounts.filterNot { it.archived }
    val archived = accounts.filter { it.archived }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LedgerDefinition?>(null) }

    LunoPage(
        title = stringResource(R.string.ledger_assets_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { creating = true },
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(R.string.ledger_add_account),
                )
            }
        },
        dialogs = {
            deleting?.let { account ->
                ConfirmDialog(
                    title = stringResource(R.string.ledger_delete_account),
                    text = stringResource(R.string.ledger_delete_account_text),
                    confirmLabel = stringResource(hunoia.luno.design.R.string.delete),
                    destructive = true,
                    onDismissRequest = { deleting = null },
                    onConfirm = {
                        deleting = null
                        scope.launch { LedgerCenter.deleteArchivedAccount(account.id) }
                    },
                )
            }
        },
    ) {
        list {
            section {
                item(key = "ledger_net_worth") { shape ->
                    NetWorthCard(shape = shape, netWorthMinor = config.netWorthMinor())
                }
            }
            LedgerAccountType.entries.forEach { type ->
                val group = active.filter { (it.accountType ?: LedgerAccountType.OTHER) == type }
                if (group.isEmpty()) return@forEach
                section(title = accountTypeLabel(type)) {
                    group.forEach { account ->
                        item(key = "asset-${account.id}") { shape ->
                            AccountBalanceRow(
                                shape = shape,
                                account = account,
                                balanceMinor = balances[account.id] ?: account.openingBalanceMinor,
                                onClick = { onOpenAccount(account.id) },
                            )
                        }
                    }
                }
            }
            if (archived.isNotEmpty()) {
                section(title = stringResource(R.string.ledger_archived_section)) {
                    archived.forEach { account ->
                        item(key = "asset-arch-${account.id}") { shape ->
                            AccountBalanceRow(
                                shape = shape,
                                account = account,
                                balanceMinor = balances[account.id] ?: account.openingBalanceMinor,
                                archived = true,
                                onRestore = {
                                    scope.launch { LedgerCenter.restoreDefinition(account.id) }
                                },
                                onDelete = { deleting = account },
                            )
                        }
                    }
                }
            }
            if (accounts.isEmpty()) {
                block(key = "ledger_assets_empty") {
                    hunoia.luno.ui.component.feedback.EmptyState(
                        message = stringResource(R.string.ledger_assets_empty),
                    )
                }
            }
        }
    }

    if (creating) {
        LedgerDefinitionDialog(
            initialName = "",
            initialIconKey = "",
            defaultIcon = LunoIcons.AccountBalanceWallet,
            isAccount = true,
            showDirection = false,
            initialDirection = LedgerDirection.EXPENSE,
            initialAccountType = LedgerAccountType.CASH,
            initialOpeningBalanceMinor = 0L,
            onDismissRequest = { creating = false },
            onConfirm = { name, iconKey, accountType, opening, _ ->
                scope.launch {
                    LedgerCenter.upsertDefinition(
                        LedgerDefinition(
                            kind = LedgerDefinitionKind.ACCOUNT,
                            name = name,
                            iconKey = iconKey,
                            accountType = accountType,
                            openingBalanceMinor = opening,
                        ),
                    )
                }
                creating = false
            },
        )
    }
}

@Composable
private fun NetWorthCard(
    shape: Shape,
    netWorthMinor: Long,
) {
    val scheme = MaterialTheme.colorScheme
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            Text(
                text = stringResource(R.string.ledger_net_worth),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = formatMinorAmount(netWorthMinor),
                style = MaterialTheme.typography.headlineMedium,
                color = if (netWorthMinor < 0) scheme.error else scheme.onSurface,
            )
        }
    }
}

@Composable
private fun AccountBalanceRow(
    shape: Shape,
    account: LedgerDefinition,
    balanceMinor: Long,
    archived: Boolean = false,
    onClick: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val type = account.accountType ?: LedgerAccountType.OTHER
    val due = type == LedgerAccountType.CREDIT && balanceMinor < 0
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.pressClickable(onClick = onClick) else Modifier)
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val render = ledgerIconRender(ledgerIcon(account))
            Icon(
                imageVector = render.vector,
                contentDescription = null,
                tint = render.tint(if (archived) scheme.onSurfaceVariant.copy(alpha = 0.5f) else scheme.onSurfaceVariant),
            )
            Spacer(Modifier.width(RowLeadingGap))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (archived) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = accountTypeLabel(type),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (due) {
                    stringResource(R.string.ledger_credit_due, formatMinorAmount(-balanceMinor))
                } else {
                    formatMinorAmount(balanceMinor)
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (due) scheme.error else scheme.onSurface,
            )
            if (archived && onRestore != null) {
                Text(
                    text = stringResource(R.string.ledger_unarchive),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    modifier = Modifier
                        .pressClickable(onClick = onRestore)
                        .padding(start = RowLeadingGap, top = CardInnerSpacing, bottom = CardInnerSpacing),
                )
            }
            if (archived && onDelete != null) {
                Text(
                    text = stringResource(hunoia.luno.design.R.string.delete),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.error,
                    modifier = Modifier
                        .pressClickable(onClick = onDelete)
                        .padding(start = RowLeadingGap, top = CardInnerSpacing, bottom = CardInnerSpacing),
                )
            }
        }
    }
}
