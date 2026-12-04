package hunoia.luno.records.ledger

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.actions.library.IconPaletteStrip
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.upsertDefinition
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.lunoMenuTrigger
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 分类与账户管理：支出 / 收入 / 账户三组；行点按进编辑弹窗，长按归档。
 * 账户编辑额外带类型与期初余额；最后一个可用账户禁止归档。
 */
@Composable
fun LedgerCategoriesScreen(
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    // editing = null（新建）/ definition（编辑）；kind 决定新建哪类。
    var editing by remember { mutableStateOf<LedgerDefinition?>(null) }
    var creatingKind by remember { mutableStateOf<LedgerDefinitionKind?>(null) }
    var creatingDirection by remember { mutableStateOf(LedgerDirection.EXPENSE) }

    val expenseCats = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.EXPENSE }
        .sortedBy { it.sortOrder }
    val incomeCats = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.INCOME }
        .sortedBy { it.sortOrder }
    val accounts = config.activeAccounts()
    val balances = remember(config) { config.accountBalances() }
    val archived = config.definitions.filter { it.archived }
    val usage = remember(config) { config.entries.groupBy { it.categoryId }.mapValues { it.value.size } }

    // ---------- 账单导入 / 导出（CSV，SAF 免权限） ----------
    val context = LocalContext.current
    // 文案走 stringResource（配置感知）；协程里不调 context.getString（lint 会拦）。
    val exportDoneText = stringResource(R.string.ledger_export_done)
    val exportFailedText = stringResource(R.string.ledger_export_failed)
    val importFailedText = stringResource(R.string.ledger_import_failed)
    val importDoneTemplate = stringResource(R.string.ledger_import_done)
    var importPlan by remember { mutableStateOf<LedgerImportPlan?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            val text = encodeLedgerCsv(config)
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    ?: error("open output failed")
            }.isSuccess
            showToast(if (ok) exportDoneText else exportFailedText)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            if (text == null) {
                showToast(importFailedText)
            } else {
                importPlan = parseLedgerCsv(text, config)
            }
        }
    }

    fun save(
        name: String,
        iconKey: String,
        accountType: LedgerAccountType?,
        openingBalanceMinor: Long,
        direction: LedgerDirection,
    ) {
        val target = editing
        val isAccount = target?.isAccount == true || creatingKind == LedgerDefinitionKind.ACCOUNT
        // 有记录的分类改方向会让旧记录与分类方向对不上（validateEntry 拒绝），只允许空分类改。
        val keepDirection = isAccount || (target != null && (usage[target.id] ?: 0) > 0)
        val base = target ?: LedgerDefinition(
            kind = creatingKind ?: LedgerDefinitionKind.CATEGORY,
            name = name,
            direction = direction.takeUnless { isAccount },
        )
        scope.launch {
            LedgerCenter.upsertDefinition(
                base.copy(
                    name = name,
                    iconKey = iconKey,
                    direction = if (keepDirection) base.direction else direction,
                    accountType = accountType,
                    openingBalanceMinor = openingBalanceMinor,
                ),
            )
        }
    }

    fun archive(definition: LedgerDefinition) {
        if (definition.isAccount && config.activeAccounts().size <= 1) {
            showToast(R.string.ledger_archive_last_account)
            return
        }
        scope.launch { LedgerCenter.archiveDefinition(definition.id) }
    }

    LunoPage(
        title = stringResource(R.string.ledger_categories_title),
        onBack = onBack,
        actions = {
            PressIconButton(
                onClick = {
                    creatingKind = LedgerDefinitionKind.CATEGORY
                    creatingDirection = LedgerDirection.EXPENSE
                },
            ) {
                Icon(
                    imageVector = LunoIcons.Add.vector,
                    contentDescription = stringResource(R.string.ledger_add_category),
                )
            }
            PressIconButton(onClick = { creatingKind = LedgerDefinitionKind.ACCOUNT }) {
                Icon(
                    imageVector = LunoIcons.AccountBalanceWallet.vector,
                    contentDescription = stringResource(R.string.ledger_add_account),
                )
            }
        },
    ) {
        list {
            section(title = stringResource(R.string.ledger_categories_expense)) {
                expenseCats.forEach { definition ->
                    item(key = "cat-${definition.id}") { shape ->
                        DefinitionRow(
                            shape = shape,
                            definition = definition,
                            subtitle = usage[definition.id]?.takeIf { it > 0 }?.let {
                                stringResource(R.string.ledger_usage_count, it)
                            },
                            onClick = { editing = definition },
                            onLongClick = { archive(definition) },
                        )
                    }
                }
            }
            section(title = stringResource(R.string.ledger_categories_income)) {
                incomeCats.forEach { definition ->
                    item(key = "cati-${definition.id}") { shape ->
                        DefinitionRow(
                            shape = shape,
                            definition = definition,
                            subtitle = usage[definition.id]?.takeIf { it > 0 }?.let {
                                stringResource(R.string.ledger_usage_count, it)
                            },
                            onClick = { editing = definition },
                            onLongClick = { archive(definition) },
                        )
                    }
                }
            }
            section(title = stringResource(R.string.ledger_accounts_title)) {
                accounts.forEach { definition ->
                    item(key = "acc-${definition.id}") { shape ->
                        DefinitionRow(
                            shape = shape,
                            definition = definition,
                            subtitle = accountSubtitle(
                                definition = definition,
                                balanceMinor = balances[definition.id] ?: definition.openingBalanceMinor,
                            ),
                            onClick = { editing = definition },
                            onLongClick = { archive(definition) },
                        )
                    }
                }
            }
            if (archived.isNotEmpty()) {
                section(title = stringResource(R.string.ledger_archived_section)) {
                    archived.forEach { definition ->
                        item(key = "arch-${definition.id}") { shape ->
                            DefinitionRow(
                                shape = shape,
                                definition = definition,
                                subtitle = if (definition.isAccount) {
                                    accountSubtitle(
                                        definition = definition,
                                        balanceMinor = balances[definition.id] ?: definition.openingBalanceMinor,
                                    )
                                } else {
                                    usage[definition.id]?.takeIf { it > 0 }?.let {
                                        stringResource(R.string.ledger_usage_count, it)
                                    }
                                },
                                archived = true,
                                onClick = {},
                                onLongClick = {},
                                onRestoreClick = {
                                    scope.launch { LedgerCenter.restoreDefinition(definition.id) }
                                },
                            )
                        }
                    }
                }
            }
            section(title = stringResource(R.string.ledger_data_section)) {
                item(key = "ledger-import") { shape ->
                    LedgerDataRow(
                        shape = shape,
                        icon = LunoIcons.FileOpen,
                        title = stringResource(R.string.ledger_import),
                        subtitle = stringResource(R.string.ledger_import_desc),
                        onClick = { importLauncher.launch("*/*") },
                    )
                }
                item(key = "ledger-export") { shape ->
                    LedgerDataRow(
                        shape = shape,
                        icon = LunoIcons.FileDownload,
                        title = stringResource(R.string.ledger_export),
                        subtitle = stringResource(R.string.ledger_export_desc),
                        onClick = { exportLauncher.launch("luno_ledger_${LocalDate.now()}.csv") },
                    )
                }
            }
        }
    }

    val editorTarget = editing
    val createKind = creatingKind
    if (editorTarget != null || createKind != null) {
        val isAccount = editorTarget?.isAccount == true || createKind == LedgerDefinitionKind.ACCOUNT
        LedgerDefinitionDialog(
            title = stringResource(
                when {
                    editorTarget != null && editorTarget.isAccount -> R.string.ledger_edit_account
                    editorTarget != null -> R.string.ledger_edit_definition
                    createKind == LedgerDefinitionKind.ACCOUNT -> R.string.ledger_add_account
                    else -> R.string.ledger_add_category
                },
            ),
            initialName = editorTarget?.name.orEmpty(),
            initialIconKey = editorTarget?.iconKey.orEmpty(),
            defaultIcon = when {
                isAccount -> LunoIcons.AccountBalanceWallet
                editorTarget?.direction == LedgerDirection.INCOME -> LunoIcons.Savings
                else -> LunoIcons.Category
            },
            isAccount = isAccount,
            // 有记录的分类不让改方向：旧记录会与分类方向对不上（validateEntry 拒绝）。
            showDirection = !isAccount && (editorTarget == null || (usage[editorTarget.id] ?: 0) == 0),
            initialDirection = editorTarget?.direction ?: creatingDirection,
            initialAccountType = editorTarget?.accountType ?: LedgerAccountType.CASH,
            initialOpeningBalanceMinor = editorTarget?.openingBalanceMinor ?: 0L,
            onDismissRequest = {
                editing = null
                creatingKind = null
            },
            onConfirm = { name, iconKey, accountType, opening, direction ->
                save(name, iconKey, accountType, opening, direction)
                editing = null
                creatingKind = null
            },
        )
    }

    importPlan?.let { plan ->
        val importedCount = plan.entries.size
        val skippedCount = plan.skippedRows
        val newCategoryCount = plan.newDefinitions.count { it.isCategory }
        val newAccountCount = plan.newDefinitions.count { it.isAccount }
        ConfirmDialog(
            title = stringResource(R.string.ledger_import_confirm_title),
            text = stringResource(
                R.string.ledger_import_confirm_text,
                importedCount,
                skippedCount,
                newCategoryCount,
                newAccountCount,
            ),
            confirmLabel = stringResource(R.string.ledger_import_confirm_action),
            onDismissRequest = { importPlan = null },
            onConfirm = {
                val doneMessage = String.format(java.util.Locale.ROOT, importDoneTemplate, importedCount, skippedCount)
                scope.launch {
                    plan.newDefinitions.forEach { LedgerCenter.upsertDefinition(it) }
                    plan.entries.forEach { LedgerCenter.addEntry(it) }
                    importPlan = null
                    showToast(doneMessage)
                }
            },
        )
    }
}

/** 一条定义行：图标 + 名字 + 副标题；点按编辑、长按归档；归档行给「恢复」。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DefinitionRow(
    shape: Shape,
    definition: LedgerDefinition,
    subtitle: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    archived: Boolean = false,
    onRestoreClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = rememberIconVector(ledgerIcon(definition)),
                contentDescription = null,
                tint = if (archived) scheme.onSurfaceVariant.copy(alpha = 0.5f) else scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = definition.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (archived) scheme.onSurfaceVariant else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (archived) {
                onRestoreClick?.let { restore ->
                    Text(
                        text = stringResource(R.string.ledger_unarchive),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                        modifier = Modifier.pressClickable(onClick = restore).padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun accountSubtitle(definition: LedgerDefinition, balanceMinor: Long): String {
    val type = accountTypeLabel(definition.accountType ?: LedgerAccountType.OTHER)
    return if (definition.accountType == LedgerAccountType.CREDIT && balanceMinor < 0) {
        "$type · " + stringResource(R.string.ledger_credit_due, formatMinorAmount(-balanceMinor))
    } else {
        "$type · " + formatMinorAmount(balanceMinor)
    }
}

/** 定义编辑弹窗：名字 + 图标；分类带方向，账户带类型与期初余额。 */
@Composable
private fun LedgerDefinitionDialog(
    title: String,
    initialName: String,
    initialIconKey: String,
    defaultIcon: LunoIcon,
    isAccount: Boolean,
    showDirection: Boolean,
    initialDirection: LedgerDirection,
    initialAccountType: LedgerAccountType,
    initialOpeningBalanceMinor: Long,
    onDismissRequest: () -> Unit,
    onConfirm: (
        name: String,
        iconKey: String,
        accountType: LedgerAccountType?,
        openingBalanceMinor: Long,
        direction: LedgerDirection,
    ) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var iconKey by rememberSaveable { mutableStateOf(initialIconKey) }
    var direction by rememberSaveable { mutableStateOf(initialDirection) }
    var accountType by rememberSaveable { mutableStateOf(initialAccountType) }
    var openingText by rememberSaveable {
        mutableStateOf(if (isAccount) formatSignedAmountInput(initialOpeningBalanceMinor) else "0.00")
    }
    val typeMenu = rememberLunoMenuState()
    val directionMenu = rememberLunoMenuState()

    TextInputDialog(
        title = title,
        label = stringResource(R.string.ledger_definition_name),
        initialValue = name,
        requireNonBlank = true,
        onDismissRequest = onDismissRequest,
        onConfirm = {
            val opening = parseSignedAmountMinor(openingText) ?: 0L
            onConfirm(
                it.trim(),
                iconKey,
                accountType.takeIf { _ -> isAccount },
                if (isAccount) opening else 0L,
                direction,
            )
        },
        content = {
            // 与 IconPickerSheet 共用 IconPaletteStrip（§1 单一实现）；内联而非再开弹层（§3.2 一屏一个弹层）。
            IconPaletteStrip(
                selectedKey = iconKey.takeIf { it.isNotBlank() },
                defaultIcon = defaultIcon,
                onSelect = { iconKey = it.orEmpty() },
            )
            if (showDirection) {
                DefinitionMenuRow(
                    title = stringResource(R.string.ledger_direction),
                    value = directionLabel(direction),
                    state = directionMenu,
                    options = listOf(
                        directionLabel(LedgerDirection.EXPENSE) to { direction = LedgerDirection.EXPENSE },
                        directionLabel(LedgerDirection.INCOME) to { direction = LedgerDirection.INCOME },
                    ),
                )
            }
            if (isAccount) {
                DefinitionMenuRow(
                    title = stringResource(R.string.ledger_account_type),
                    value = accountTypeLabel(accountType),
                    state = typeMenu,
                    options = LedgerAccountType.entries.map { type ->
                        accountTypeLabel(type) to { accountType = type }
                    },
                )
                LunoCardInput(
                    value = openingText,
                    onValueChange = { openingText = it.take(12) },
                    label = stringResource(R.string.ledger_opening_balance),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
    )
}

/** 弹窗里的「标题 + 当前值」下拉行；按下即开（菜单宿主由 AnchoredDialog 提供）。 */
@Composable
private fun DefinitionMenuRow(
    title: String,
    value: String,
    state: LunoMenuState,
    options: List<Pair<String, () -> Unit>>,
) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SmallShape)
                .background(cardSurfaceColor())
                .lunoMenuTrigger(state)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LunoDropdownMenu(state = state) {
            options.forEach { (label, onClick) ->
                LunoDropdownMenuItem(text = label, onClick = onClick)
            }
        }
    }
}

@Composable
private fun directionLabel(direction: LedgerDirection): String = stringResource(
    if (direction == LedgerDirection.INCOME) R.string.ledger_income else R.string.ledger_expense,
)

/** 「数据」区的一行：图标 + 标题 + 副标题，点按触发导入 / 导出。 */
@Composable
private fun LedgerDataRow(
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
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
