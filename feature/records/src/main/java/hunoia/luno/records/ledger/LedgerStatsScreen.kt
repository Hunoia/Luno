package hunoia.luno.records.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerMonthSummary
import hunoia.luno.config.model.records.categoryBudgetProgress
import hunoia.luno.config.model.records.categoryShares
import hunoia.luno.config.model.records.ledgerMonthSequence
import hunoia.luno.config.model.records.monthSummary
import hunoia.luno.config.model.records.monthlySummaries
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** 柱状图固定高度：卡片内一屏可读，不随数据条数变化。 */
private val LedgerStatsChartHeight = 112.dp

/**
 * 记账统计二级页：汇总 + 较上月 / 日均 + 预算 + 分类占比（支出 / 收入切换）+ 近 6 月趋势。
 *
 * 主页只留执行面；这里承载阅读面。月份由入口带入，趋势柱点按可切月。
 */
@Composable
fun LedgerStatsScreen(
    initialMonth: YearMonth,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    var month by rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.Saver(
            save = { it.toString() },
            restore = { YearMonth.parse(it) },
        ),
    ) { mutableStateOf(initialMonth) }
    var direction by rememberSaveable { mutableStateOf(LedgerDirection.EXPENSE) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    val budgetSettings by LedgerCenter.budget.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestBudget(),
    )
    val budgetMinor = budgetSettings.budgetOf(month)

    val summary = remember(config, month) { config.monthSummary(month) }
    val shares = remember(config, month, direction) { config.categoryShares(month, direction) }
    val categoryBudgets = remember(config, month, budgetSettings.categoryLimits) {
        config.categoryBudgetProgress(month, budgetSettings.categoryLimits)
    }
    val previousExpense = remember(config, month) {
        config.monthSummary(month.minusMonths(1)).totalExpenseMinor
    }
    // 内联组合 lambda 不捕获裸 Long（Kotlin 2.4 inliner 缺陷），统一装箱后再传入。
    val amounts = remember(previousExpense, budgetMinor) {
        StatsAmounts(previousExpenseMinor = previousExpense, budgetMinor = budgetMinor)
    }
    val trendMonths = remember(month) { ledgerMonthSequence(month, 6) }
    val trend = remember(config, trendMonths) { config.monthlySummaries(trendMonths) }

    LunoPage(
        title = stringResource(R.string.ledger_stats_title),
        onBack = onBack,
    ) {
        list {
            section {
                item(key = "stats-summary") { shape ->
                    LedgerStatsSummaryCard(
                        shape = shape,
                        month = month,
                        summary = summary,
                        amounts = amounts,
                        onPrev = { month = month.minusMonths(1) },
                        onNext = { month = month.plusMonths(1) },
                        onPickMonth = { showMonthPicker = true },
                        onEditBudget = { showBudgetEditor = true },
                    )
                }
            }
            section(
                title = stringResource(R.string.ledger_stats_categories),
                titleTrailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                        PressFilterChip(
                            selected = direction == LedgerDirection.EXPENSE,
                            onClick = { direction = LedgerDirection.EXPENSE },
                            label = { Text(stringResource(R.string.ledger_expense)) },
                        )
                        PressFilterChip(
                            selected = direction == LedgerDirection.INCOME,
                            onClick = { direction = LedgerDirection.INCOME },
                            label = { Text(stringResource(R.string.ledger_income)) },
                        )
                    }
                },
            ) {
                if (shares.isEmpty()) {
                    item(key = "stats-shares-empty") {
                        Text(
                            text = stringResource(R.string.ledger_stats_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
                        )
                    }
                } else {
                    val otherLabel = stringResource(R.string.ledger_share_other)
                    val rows = buildShareRows(shares, otherLabel)
                    rows.forEachIndexed { index, row ->
                        item(key = "stats-share-${row.key}") { shape ->
                            LedgerShareRow(
                                shape = shape,
                                name = row.name,
                                icon = row.icon,
                                amountMinor = row.amountMinor,
                                fraction = row.fraction,
                                barColor = ledgerShareColor(index),
                            )
                        }
                    }
                }
            }
            if (categoryBudgets.isNotEmpty()) {
                section(title = stringResource(R.string.ledger_rules_budgets_title)) {
                    categoryBudgets.forEach { progress ->
                        item(key = "stats-cat-budget-${progress.category.id}") { shape ->
                            LedgerCategoryBudgetRow(shape = shape, progress = progress)
                        }
                    }
                }
            }
            section(title = stringResource(R.string.ledger_stats_trend_title)) {
                item(key = "stats-trend") { shape ->
                    LedgerTrendCard(
                        shape = shape,
                        months = trend,
                        selectedMonth = month,
                        onSelectMonth = { month = it },
                    )
                }
            }
        }
    }

    if (showMonthPicker) {
        LedgerMonthPickerDialog(
            current = month,
            onDismiss = { showMonthPicker = false },
            onConfirm = {
                month = it
                showMonthPicker = false
            },
        )
    }

    if (showBudgetEditor) {
        TextInputDialog(
            title = stringResource(R.string.ledger_budget_title),
            label = stringResource(R.string.ledger_budget_amount),
            initialValue = budgetMinor?.let { formatMinorAmount(it) }.orEmpty(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            onDismissRequest = { showBudgetEditor = false },
            onConfirm = { text ->
                val minor = parseAmountMinor(text)
                scope.launch { LedgerCenter.setBudget(month, minor) }
                showBudgetEditor = false
            },
        )
    }
}

/** 统计页的金额入参（避免内联分区 lambda 直接捕获 Long）。 */
internal data class StatsAmounts(
    val previousExpenseMinor: Long,
    val budgetMinor: Long?,
)

/** 汇总卡：月份头 + 收支结余 + 较上月 / 日均 + 预算进度。 */
@Composable
private fun LedgerStatsSummaryCard(
    shape: androidx.compose.ui.graphics.Shape,
    month: YearMonth,
    summary: LedgerMonthSummary,
    amounts: StatsAmounts,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPickMonth: () -> Unit,
    onEditBudget: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val previousExpenseMinor = amounts.previousExpenseMinor
    val budgetMinor = amounts.budgetMinor
    val delta: Float? = if (previousExpenseMinor > 0) {
        (summary.totalExpenseMinor - previousExpenseMinor).toFloat() / previousExpenseMinor.toFloat()
    } else {
        null
    }
    val now = remember { LocalDate.now() }
    val daysElapsed = remember(month, now) {
        val daysInMonth = month.lengthOfMonth()
        if (YearMonth.from(now) == month) now.dayOfMonth.coerceAtMost(daysInMonth) else daysInMonth
    }
    val dailyAvg = if (daysElapsed > 0) summary.totalExpenseMinor / daysElapsed else 0L

    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            LedgerMonthHeader(
                month = month,
                onPrev = onPrev,
                onNext = onNext,
                onPick = onPickMonth,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                LedgerAmount(
                    label = stringResource(R.string.ledger_expense),
                    minor = summary.totalExpenseMinor,
                    color = ledgerExpenseColor(),
                    modifier = Modifier.weight(1f),
                )
                LedgerAmount(
                    label = stringResource(R.string.ledger_income),
                    minor = summary.totalIncomeMinor,
                    color = ledgerIncomeColor(),
                    modifier = Modifier.weight(1f),
                )
                LedgerAmount(
                    label = stringResource(R.string.ledger_balance),
                    minor = summary.balanceMinor,
                    modifier = Modifier.weight(1f),
                    emphasized = true,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                Text(
                    text = if (delta != null) {
                        stringResource(R.string.ledger_vs_last_month, formatPercent(delta))
                    } else {
                        stringResource(R.string.ledger_no_last_month)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        delta == null -> scheme.onSurfaceVariant
                        delta > 0f -> scheme.error
                        delta < 0f -> scheme.primary
                        else -> scheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.ledger_daily_avg, formatMinorAmount(dailyAvg)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LedgerBudgetBlock(
                expenseMinor = summary.totalExpenseMinor,
                budgetMinor = budgetMinor,
                onEditBudget = onEditBudget,
            )
        }
    }
}

/** 近 6 个月支出趋势：6 个可点列（不是 Canvas），天然可点、可读屏。 */
@Composable
private fun LedgerTrendCard(
    shape: androidx.compose.ui.graphics.Shape,
    months: List<LedgerMonthSummary>,
    selectedMonth: YearMonth,
    onSelectMonth: (YearMonth) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val maxExpense = months.maxOfOrNull { it.totalExpenseMinor }?.coerceAtLeast(1L) ?: 1L
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            verticalAlignment = Alignment.Bottom,
        ) {
            months.forEach { summary: LedgerMonthSummary ->
                val selected = summary.yearMonth == selectedMonth
                val fraction = summary.totalExpenseMinor.toFloat() / maxExpense.toFloat()
                val barHeight = (64f * fraction).dp + TileInnerPadding
                val monthLabel = stringResource(
                    R.string.ledger_month_short,
                    summary.yearMonth.monthValue,
                )
                val trendLabel = stringResource(
                    R.string.ledger_stats_trend_value,
                    monthLabel,
                    formatMinorAmount(summary.totalExpenseMinor),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(LedgerStatsChartHeight)
                        .semantics { contentDescription = trendLabel }
                        .pressClickable { onSelectMonth(summary.yearMonth) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(barHeight)
                            .clip(CapsuleShape)
                            .background(if (selected) scheme.primary else trackSurfaceColor()),
                    )
                    Spacer(Modifier.height(RowTrailingGap))
                    Text(
                        text = monthLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerCategoryBudgetRow(
    shape: androidx.compose.ui.graphics.Shape,
    progress: hunoia.luno.config.model.records.LedgerCategoryBudgetProgress,
) {
    val over = progress.overLimit
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = progress.category.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.ledger_category_budget_progress,
                        formatMinorAmount(progress.spentMinor),
                        formatMinorAmount(progress.limitMinor),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            LedgerBudgetBar(fraction = progress.progress, over = over)
            if (over) {
                Text(
                    text = stringResource(
                        R.string.ledger_category_budget_over,
                        formatMinorAmount(progress.spentMinor - progress.limitMinor),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                )
            }
        }
    }
}
