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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.LedgerRecurrence
import hunoia.luno.config.model.records.LedgerRecurrenceUnit
import hunoia.luno.config.model.records.categoryBudgetProgress
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.LunoSwitch
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SegmentedGap
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * 记账自动化二级页：周期记账规则管理 + 分类每月预算。
 *
 * 周期规则只读运行态：可停用 / 修改金额、备注、周期 / 删除（不删已生成流水）；
 * 分类预算按月循环生效，留空保存即清除。
 */
@Composable
fun LedgerRulesScreen(onBack: () -> Unit) {
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    val budget by LedgerCenter.budget.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestBudget(),
    )
    val scope = rememberCoroutineScope()
    var editingRule by remember { mutableStateOf<LedgerRecurrence?>(null) }
    var editingCategory by remember { mutableStateOf<LedgerDefinition?>(null) }

    val rules = config.recurrences.sortedBy { it.createdAtMillis }
    val expenseCategories = config.definitions
        .filter { it.isCategory && it.direction == LedgerDirection.EXPENSE && !it.archived }
        .sortedWith(compareBy({ it.sortOrder }, { it.name }))
    val month = YearMonth.now()
    val budgetProgress = config.categoryBudgetProgress(month, budget.categoryLimits).associateBy { it.category.id }

    LunoPage(
        title = stringResource(R.string.ledger_rules_title),
        onBack = onBack,
    ) {
        list {
            if (rules.isEmpty()) {
                block(key = "rules-empty") {
                    LunoSectionTitle(stringResource(R.string.ledger_rules_recurring_title))
                    Text(
                        text = stringResource(R.string.ledger_rules_recurring_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = PageGutter, vertical = CardInnerSpacing),
                    )
                }
            } else {
                section(title = stringResource(R.string.ledger_rules_recurring_title)) {
                    rules.forEach { rule ->
                        item(key = "rule-${rule.id}") { shape ->
                            val categoryName = config.categoryById(rule.categoryId)?.name.orEmpty()
                            val accountName = config.accountById(rule.accountId)?.name.orEmpty()
                            val toAccountName = config.accountById(rule.transferAccountId)?.name.orEmpty()
                            val title = if (rule.kind == LedgerEntryKind.TRANSFER) {
                                stringResource(R.string.ledger_transfer) + " " + formatMinorAmount(rule.amountMinor)
                            } else {
                                listOf(categoryName, formatMinorAmount(rule.amountMinor))
                                    .filter { it.isNotBlank() }
                                    .joinToString(" ")
                            }
                            val nextText = if (!rule.enabled) {
                                stringResource(R.string.ledger_rule_disabled)
                            } else {
                                val date = LocalDate.ofEpochDay(rule.nextEpochDay)
                                stringResource(R.string.ledger_rule_next_date, date.monthValue, date.dayOfMonth)
                            }
                            val subtitle = listOfNotNull(
                                ledgerRepeatLabel(rule.unit),
                                nextText,
                                accountName.takeIf { it.isNotBlank() },
                                toAccountName.takeIf { it.isNotBlank() && rule.kind == LedgerEntryKind.TRANSFER },
                                rule.note.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            LunoGroupItem(shape = shape) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressClickable { editingRule = rule }
                                        .padding(
                                            horizontal = CardContentHorizontalPadding,
                                            vertical = ListItemVerticalPadding,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = LunoIcons.Repeat.vector,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(RowLeadingGap))
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(SegmentedGap),
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (rule.enabled) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(CardInnerSpacing))
                                    LunoSwitch(
                                        checked = rule.enabled,
                                        onCheckedChange = { enabled ->
                                            scope.launch {
                                                LedgerCenter.upsertRecurrence(rule.copy(enabled = enabled))
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            section(title = stringResource(R.string.ledger_rules_budgets_title)) {
                expenseCategories.forEach { category ->
                    item(key = "budget-${category.id}") { shape ->
                        val limit = budget.categoryLimitOf(category.id)
                        val progress = budgetProgress[category.id]
                        LunoGroupItem(shape = shape) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressClickable { editingCategory = category }
                                    .padding(
                                        horizontal = CardContentHorizontalPadding,
                                        vertical = ListItemVerticalPadding,
                                    ),
                                verticalArrangement = Arrangement.spacedBy(SegmentedGap),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = category.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = limit?.let { formatMinorAmount(it) }
                                            ?: stringResource(R.string.ledger_category_budget_unset),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (limit != null) {
                                    val spent = progress?.spentMinor ?: 0L
                                    val over = progress?.overLimit ?: false
                                    val detail = buildString {
                                        append(
                                            stringResource(
                                                R.string.ledger_category_budget_progress,
                                                formatMinorAmount(spent),
                                                formatMinorAmount(limit),
                                            ),
                                        )
                                        if (over) {
                                            append(" · ")
                                            append(
                                                stringResource(
                                                    R.string.ledger_category_budget_over,
                                                    formatMinorAmount(spent - limit),
                                                ),
                                            )
                                        }
                                    }
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    LedgerBudgetBar(
                                        fraction = progress?.progress ?: 0f,
                                        over = over,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingRule?.let { rule ->
        LedgerRecurrenceEditDialog(
            rule = rule,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                scope.launch { LedgerCenter.upsertRecurrence(updated) }
                editingRule = null
            },
            onDelete = {
                scope.launch { LedgerCenter.deleteRecurrence(rule.id) }
                editingRule = null
            },
        )
    }
    editingCategory?.let { category ->
        CategoryBudgetDialog(
            category = category,
            initialLimit = budget.categoryLimitOf(category.id),
            onDismiss = { editingCategory = null },
            onSave = { minor ->
                scope.launch { LedgerCenter.setCategoryLimit(category.id, minor) }
                editingCategory = null
            },
        )
    }
}

/** 周期规则编辑：金额 / 备注 / 周期（分类与账户保留不变）；可删除规则。 */
@Composable
private fun LedgerRecurrenceEditDialog(
    rule: LedgerRecurrence,
    onDismiss: () -> Unit,
    onSave: (LedgerRecurrence) -> Unit,
    onDelete: () -> Unit,
) {
    var amountText by remember(rule.id) { mutableStateOf(formatAmountInput(rule.amountMinor)) }
    var noteText by remember(rule.id) { mutableStateOf(rule.note) }
    var unit by remember(rule.id) { mutableStateOf(rule.unit) }
    val amountMinor = parseAmountMinor(amountText)
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.ledger_rule_edit_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoDialogField(
            value = amountText,
            onValueChange = { amountText = it },
            label = stringResource(R.string.ledger_rule_amount),
            placeholder = "0.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        LunoDialogField(
            value = noteText,
            onValueChange = { noteText = it },
            label = stringResource(R.string.ledger_rule_note),
            placeholder = stringResource(R.string.ledger_note_hint),
        )
        Text(
            text = stringResource(R.string.ledger_rule_cycle),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            LedgerRecurrenceUnit.entries.forEach { option ->
                PressFilterChip(
                    selected = unit == option,
                    onClick = { unit = option },
                    label = { Text(ledgerRepeatLabel(option)) },
                )
            }
        }
        PressTextButton(
            onClick = {
                onDelete()
                dismiss()
            },
            modifier = Modifier.align(Alignment.Start),
        ) {
            Text(
                text = stringResource(R.string.ledger_rule_delete),
                color = MaterialTheme.colorScheme.error,
            )
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                val amount = amountMinor ?: return@SheetActionButtons
                onSave(rule.copy(amountMinor = amount, note = noteText, unit = unit))
                dismiss()
            },
            confirmLabel = stringResource(R.string.trend_save),
            confirmEnabled = amountMinor != null,
        )
    }
}

/** 分类每月预算输入：留空保存即清除；金额只允许正数（分）。 */
@Composable
private fun CategoryBudgetDialog(
    category: LedgerDefinition,
    initialLimit: Long?,
    onDismiss: () -> Unit,
    onSave: (Long?) -> Unit,
) {
    var text by remember(category.id) { mutableStateOf(initialLimit?.let(::formatAmountInput).orEmpty()) }
    val parsed = text.trim().takeIf { it.isNotEmpty() }?.let(::parseAmountMinor)
    val invalid = text.isNotBlank() && parsed == null
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = category.name,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoDialogField(
            value = text,
            onValueChange = { text = it },
            label = stringResource(R.string.ledger_category_budget_dialog_title),
            placeholder = stringResource(R.string.ledger_category_budget_dialog_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onSave(parsed)
                dismiss()
            },
            confirmLabel = stringResource(R.string.trend_save),
            confirmEnabled = !invalid,
        )
    }
}
