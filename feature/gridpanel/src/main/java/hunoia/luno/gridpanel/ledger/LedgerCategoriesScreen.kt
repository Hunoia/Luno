package hunoia.luno.gridpanel.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.LedgerConfig
import hunoia.luno.config.model.LedgerDefinition
import hunoia.luno.config.model.LedgerDefinitionKind
import hunoia.luno.config.model.LedgerDirection
import hunoia.luno.config.model.LedgerMaxDefinitions
import hunoia.luno.config.model.upsertDefinition
import hunoia.luno.domain.gridpanel.LedgerCenter
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import kotlinx.coroutines.launch

/**
 * 分类管理：支出 / 收入 / 支付方式三组；行点按进编辑弹窗（名字 + 图标），长按归档。
 * 归档区在页尾，可恢复。删除走归档（architecture §11.5），不物理删。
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

    val expenseCats = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.EXPENSE }
        .sortedBy { it.sortOrder }
    val incomeCats = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.INCOME }
        .sortedBy { it.sortOrder }
    val payments = config.definitions
        .filter { it.isPayment }
        .sortedBy { it.sortOrder }
    val archived = config.definitions.filter { it.archived }
    val usage = remember(config) { config.entries.groupBy { it.categoryId }.mapValues { it.value.size } }

    fun save(name: String, iconKey: String) {
        val base = editing ?: LedgerDefinition(
            kind = creatingKind ?: LedgerDefinitionKind.CATEGORY,
            name = name,
            direction = if (creatingKind == LedgerDefinitionKind.PAYMENT) {
                null
            } else {
                // 新建分类默认进支出列；收入分类从收入组的新建按钮进（editing 带方向）。
                LedgerDirection.EXPENSE
            },
        )
        scope.launch {
            LedgerCenter.upsertDefinition(base.copy(name = name, iconKey = iconKey))
        }
    }

    LunoPage(
        title = stringResource(R.string.ledger_categories_title),
        onBack = onBack,
        actions = {
            PressIconButton(onClick = { creatingKind = LedgerDefinitionKind.CATEGORY }) {
                Icon(
                    imageVector = LunoIcons.Add.vector,
                    contentDescription = stringResource(R.string.ledger_add_category),
                )
            }
        },
    ) {
        list {
            section(title = stringResource(R.string.ledger_categories_expense)) {
                expenseCats.forEach { definition ->
                    item(key = "cat-${definition.id}") { shape ->
                        DefinitionRow(
                            definition = definition,
                            usageCount = usage[definition.id] ?: 0,
                            onClick = { editing = definition },
                            onLongClick = {
                                scope.launch { LedgerCenter.archiveDefinition(definition.id) }
                            },
                        )
                    }
                }
            }
            section(title = stringResource(R.string.ledger_categories_income)) {
                incomeCats.forEach { definition ->
                    item(key = "cati-${definition.id}") { shape ->
                        DefinitionRow(
                            definition = definition,
                            usageCount = usage[definition.id] ?: 0,
                            onClick = { editing = definition },
                            onLongClick = {
                                scope.launch { LedgerCenter.archiveDefinition(definition.id) }
                            },
                        )
                    }
                }
            }
            section(title = stringResource(R.string.ledger_payments_title)) {
                payments.forEach { definition ->
                    item(key = "pay-${definition.id}") { shape ->
                        DefinitionRow(
                            definition = definition,
                            usageCount = 0,
                            onClick = { editing = definition },
                            onLongClick = {
                                scope.launch { LedgerCenter.archiveDefinition(definition.id) }
                            },
                        )
                    }
                }
            }
            if (archived.isNotEmpty()) {
                section(title = stringResource(R.string.ledger_archived_section)) {
                    archived.forEach { definition ->
                        item(key = "arch-${definition.id}") { shape ->
                            DefinitionRow(
                                definition = definition,
                                usageCount = usage[definition.id] ?: 0,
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
        }
    }

    val editorTarget = editing
    val createKind = creatingKind
    if (editorTarget != null || createKind != null) {
        LedgerDefinitionDialog(
            title = stringResource(
                when {
                    editorTarget != null -> R.string.ledger_edit_definition
                    createKind == LedgerDefinitionKind.PAYMENT -> R.string.ledger_add_payment
                    else -> R.string.ledger_add_category
                },
            ),
            initialName = editorTarget?.name.orEmpty(),
            initialIconKey = editorTarget?.iconKey.orEmpty(),
            onDismissRequest = {
                editing = null
                creatingKind = null
            },
            onConfirm = { name, iconKey ->
                save(name, iconKey)
                editing = null
                creatingKind = null
            },
        )
    }
}

/** 一条定义行：图标 + 名字 +（分类）引用计数；点按编辑、长按归档；归档行给「恢复」。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DefinitionRow(
    definition: LedgerDefinition,
    usageCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    archived: Boolean = false,
    onRestoreClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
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
            if (definition.isCategory && usageCount > 0) {
                Text(
                    text = stringResource(R.string.ledger_usage_count, usageCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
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

/** 定义编辑弹窗：名字（TextInputDialog 的 label 位）+ 图标横滚选择。 */
@Composable
private fun LedgerDefinitionDialog(
    title: String,
    initialName: String,
    initialIconKey: String,
    onDismissRequest: () -> Unit,
    onConfirm: (name: String, iconKey: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var iconKey by rememberSaveable { mutableStateOf(initialIconKey) }

    TextInputDialog(
        title = title,
        label = stringResource(R.string.ledger_definition_name),
        initialValue = name,
        requireNonBlank = true,
        onDismissRequest = onDismissRequest,
        onConfirm = { onConfirm(it.trim(), iconKey) },
        content = {
            IconPickerRow(
                selectedKey = iconKey,
                onSelect = { iconKey = it },
            )
        },
    )
}

/** 图标横滚：IconPalette 全集（语义图标，随图标包切换）；选中描边。 */
@Composable
private fun IconPickerRow(
    selectedKey: String,
    onSelect: (String) -> Unit,
) {
    val icons: List<Pair<String, LunoIcon>> = remember {
        hunoia.luno.actions.icon.IconPalette.all.map { it.key to it.icon }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icons.forEach { (key, icon) ->
            val selected = key == selectedKey
            Icon(
                imageVector = rememberIconVector(icon),
                contentDescription = key,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .pressClickable { onSelect(key) }
                    .size(36.dp)
                    .padding(6.dp),
            )
        }
    }
}
