package hunoia.luno.records.ledger

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.upsertDefinition
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.launch

/** 分类格上下内边距：比行内间距多一点，名字不被裁。 */
private val LedgerCategoryTileVerticalPadding = 10.dp

/**
 * 分类管理：支出 / 收入两组网格 + 归档恢复。
 *
 * 网格点按编辑、长按归档；大字号降为 3 列避免名字被裁。新建分类走底部动作栏。
 *
 * **只管分类**：账户的增删改在资产页（新建）与账户详情（编辑 / 归档），导入导出在记账页
 * 顶栏 `⋮`。三处各管一件事，不再挤在同一个管理页里。
 */
@Composable
fun LedgerCategoriesScreen(
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    // editing = 已有分类；creating = 新建分类（方向可在弹层里切）。
    var editing by remember { mutableStateOf<LedgerDefinition?>(null) }
    var creating by remember { mutableStateOf(false) }
    var creatingDirection by remember { mutableStateOf(LedgerDirection.EXPENSE) }

    val expenseCats = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.EXPENSE && !it.archived }
        .sortedBy { it.sortOrder }
    val incomeCats = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.INCOME && !it.archived }
        .sortedBy { it.sortOrder }
    val archived = config.definitions.filter { it.isCategory && it.archived }.sortedBy { it.sortOrder }
    val usage = remember(config) { config.entries.groupBy { it.categoryId }.mapValues { it.value.size } }
    val archivedTemplate = stringResource(R.string.ledger_category_archived)

    fun save(name: String, iconKey: String, direction: LedgerDirection) {
        val target = editing
        // 有记录的分类改方向会让旧记录与分类方向对不上（validateEntry 拒绝），只允许空分类改。
        val keepDirection = target != null && (usage[target.id] ?: 0) > 0
        val base = target ?: LedgerDefinition(
            kind = LedgerDefinitionKind.CATEGORY,
            name = name,
            direction = direction,
        )
        scope.launch {
            LedgerCenter.upsertDefinition(
                base.copy(
                    name = name,
                    iconKey = iconKey,
                    direction = if (keepDirection) base.direction else direction,
                ),
            )
        }
    }

    fun archive(definition: LedgerDefinition) {
        scope.launch { LedgerCenter.archiveDefinition(definition.id) }
        showToast(String.format(java.util.Locale.ROOT, archivedTemplate, definition.name))
    }

    LunoPage(
        title = stringResource(R.string.ledger_categories_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = {
                        creating = true
                        creatingDirection = LedgerDirection.EXPENSE
                    },
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(R.string.ledger_add_category),
                )
            }
        },
    ) {
        list {
            if (expenseCats.isEmpty() && incomeCats.isEmpty()) {
                block(key = "categories-empty") {
                    EmptyState(message = stringResource(R.string.ledger_categories_empty))
                }
            }
            if (expenseCats.isNotEmpty()) {
                block(key = "cat-expense") {
                    CategoryGroup(
                        title = stringResource(R.string.ledger_categories_expense),
                        categories = expenseCats,
                        usage = usage,
                        onEdit = { editing = it },
                        onArchive = ::archive,
                    )
                }
            }
            if (incomeCats.isNotEmpty()) {
                block(key = "cat-income") {
                    CategoryGroup(
                        title = stringResource(R.string.ledger_categories_income),
                        categories = incomeCats,
                        usage = usage,
                        onEdit = { editing = it },
                        onArchive = ::archive,
                    )
                }
            }
            if (archived.isNotEmpty()) {
                section(title = stringResource(R.string.ledger_archived_section)) {
                    archived.forEach { definition ->
                        item(key = "arch-${definition.id}") { shape ->
                            DefinitionRow(
                                shape = shape,
                                definition = definition,
                                subtitle = usage[definition.id]?.takeIf { it > 0 }?.let {
                                    pluralStringResource(R.plurals.ledger_usage_count, it, it)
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
        }
    }

    val editorTarget = editing
    if (editorTarget != null || creating) {
        LedgerDefinitionDialog(
            initialName = editorTarget?.name.orEmpty(),
            initialIconKey = editorTarget?.iconKey.orEmpty(),
            defaultIcon = if (editorTarget?.direction == LedgerDirection.INCOME) LunoIcons.Savings else LunoIcons.Category,
            isAccount = false,
            // 有记录的分类不让改方向：旧记录会与分类方向对不上（validateEntry 拒绝）。
            showDirection = editorTarget == null || (usage[editorTarget.id] ?: 0) == 0,
            initialDirection = editorTarget?.direction ?: creatingDirection,
            initialAccountType = LedgerAccountType.CASH,
            initialOpeningBalanceMinor = 0L,
            onDismissRequest = {
                editing = null
                creating = false
            },
            onConfirm = { name, iconKey, _, _, direction ->
                save(name, iconKey, direction)
                editing = null
                creating = false
            },
        )
    }
}

/** 一组分类：标题 + 网格（正常 4 列，大字号 3 列）。 */
@Composable
private fun CategoryGroup(
    title: String,
    categories: List<LedgerDefinition>,
    usage: Map<String, Int>,
    onEdit: (LedgerDefinition) -> Unit,
    onArchive: (LedgerDefinition) -> Unit,
) {
    val columns = if (LocalDensity.current.fontScale >= 1.3f) 3 else 4
    Column(verticalArrangement = Arrangement.spacedBy(RowTrailingGap)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .semantics { heading() }
                .padding(top = TileInnerPadding, bottom = TileInnerPadding),
        )
        categories.chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RowTrailingGap),
            ) {
                row.forEach { definition ->
                    CategoryCell(
                        modifier = Modifier.weight(1f),
                        definition = definition,
                        usage = usage[definition.id] ?: 0,
                        onClick = { onEdit(definition) },
                        onLongClick = { onArchive(definition) },
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 一个分类格：图标 + 名称（+ 使用数）；点按编辑、长按归档。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryCell(
    modifier: Modifier,
    definition: LedgerDefinition,
    usage: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(SmallShape)
            .background(cardSurfaceColor())
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = TileInnerPadding, vertical = LedgerCategoryTileVerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
    ) {
        val render = ledgerIconRender(ledgerIcon(definition))
        Icon(
            imageVector = render.vector,
            contentDescription = null,
            tint = render.tint(scheme.onSurfaceVariant),
        )
        Text(
            text = definition.name,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (usage > 0) {
            Text(
                text = pluralStringResource(R.plurals.ledger_usage_count, usage, usage),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 一条归档分类行：图标 + 名字 + 使用数 + 「恢复」。 */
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
                .padding(horizontal = CardContentHorizontalPadding, vertical = ListItemVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val render = ledgerIconRender(ledgerIcon(definition))
            Icon(
                imageVector = render.vector,
                contentDescription = null,
                tint = render.tint(if (archived) scheme.onSurfaceVariant.copy(alpha = 0.5f) else scheme.onSurfaceVariant),
            )
            Spacer(Modifier.width(RowLeadingGap))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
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
                        modifier = Modifier.pressClickable(onClick = restore).padding(CardInnerSpacing),
                    )
                }
            }
        }
    }
}
