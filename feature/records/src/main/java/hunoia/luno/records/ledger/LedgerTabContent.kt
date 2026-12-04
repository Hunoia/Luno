package hunoia.luno.records.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerCategoryShare
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.categoryShares
import hunoia.luno.config.model.records.ledgerMonthRange
import hunoia.luno.config.model.records.monthSummary
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.records.todo.TodoUndoBar
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.sheet.TextInputDialog
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private const val UndoBarMillis = 4_000L

/**
 * 记账一级 tab 的内容：月切换 + 汇总头 + 分类占比 + 按天分组流水。
 *
 * 数据走 [LedgerCenter] 门面；统计是 `:core:domain` 纯函数（monthSummary / categoryShares）。
 * 删除 = 行长按，底部撤销条按原值插回（待办页同款语义）。
 * 顶栏标题 / 资产、分类入口 / 「记一笔」功能球都由主页外壳提供，这里只画内容与弹层。
 */
@Composable
fun LedgerTabContent(
    modifier: Modifier = Modifier,
    /** 功能球 / 记录中心快记触发：+1 后这里消费一次并归零，避免重进 tab 又弹窗。 */
    addRequest: Int = 0,
    onAddRequestHandled: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = 12.dp,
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
    ) { mutableStateOf(YearMonth.from(LocalDate.now())) }
    // 「自动记账失败 → 手动记一笔」：页面自己消费收件箱，失败重试不依赖组装根传参。
    val inboxEntry by LedgerDraftInbox.entry.collectAsStateWithLifecycle()
    var showEntrySheet by remember { mutableStateOf(false) }
    var pendingDraft by remember { mutableStateOf<LedgerEntryDraft?>(null) }
    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var undo by remember { mutableStateOf<Pair<String, LedgerEntry>?>(null) }

    // 功能球 / 记录中心快记：调用方把请求数 +1，这里消费一次后归零。
    LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            editingEntry = null
            pendingDraft = null
            showEntrySheet = true
            onAddRequestHandled()
        }
    }

    LaunchedEffect(inboxEntry) {
        val entry = inboxEntry ?: return@LaunchedEffect
        LedgerDraftInbox.consume()
        editingEntry = null
        pendingDraft = LedgerEntryDraft.fromEntry(entry)
        showEntrySheet = true
    }

    // 撤销计时归页面：同一键的新动作会重置 LaunchedEffect 重新计时。
    LaunchedEffect(undo) {
        val action = undo ?: return@LaunchedEffect
        delay(UndoBarMillis)
        if (undo === action) undo = null
    }

    val summary = remember(config, month) { config.monthSummary(month) }
    val shares = remember(config, month) { config.categoryShares(month, LedgerDirection.EXPENSE) }
    val budgetSettings by LedgerCenter.budget.collectAsStateWithLifecycle(
        initialValue = hunoia.luno.config.model.records.LedgerBudgetSettings(),
    )
    val budgetMinor = budgetSettings.budgetOf(month)
    var query by rememberSaveable { mutableStateOf("") }
    var filterCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    val entriesByDay = remember(config, month) {
        val range = ledgerMonthRange(month)
        config.entries
            .filter { range.contains(it.occurredEpochDay) }
            .sortedWith(
                compareByDescending<LedgerEntry> { it.occurredEpochDay }
                    .thenByDescending { it.createdAtMillis },
            )
            .groupBy { it.occurredEpochDay }
    }
    val categoryNameById = remember(config) { config.definitions.associate { it.id to it.name } }
    val filteredByDay = remember(entriesByDay, query, filterCategoryId, categoryNameById) {
        if (query.isBlank() && filterCategoryId == null) {
            entriesByDay
        } else {
            entriesByDay
                .mapValues { (_, list) ->
                    list.filter { entry ->
                        val matchCategory = filterCategoryId == null || entry.categoryId == filterCategoryId
                        val haystack = buildString {
                            append(entry.note)
                            append(' ')
                            append(categoryNameById[entry.categoryId].orEmpty())
                            append(' ')
                            append(formatMinorAmount(entry.amountMinor))
                        }
                        matchCategory && (query.isBlank() || haystack.contains(query.trim(), ignoreCase = true))
                    }
                }
                .filterValues { it.isNotEmpty() }
        }
    }
    val filtering = query.isNotBlank() || filterCategoryId != null

    fun deleteWithUndo(entry: LedgerEntry) {
        scope.launch {
            LedgerCenter.deleteEntry(entry.id)
            undo = entry.id to entry
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
            bottomContentPadding = bottomContentPadding,
        ) {
            section {
                item(key = "ledger_search") { shape ->
                    LunoGroupItem(shape = shape) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            LunoCardInput(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = stringResource(R.string.ledger_search_hint),
                            )
                            if (filterCategoryId != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.ledger_filter_category,
                                            categoryNameById[filterCategoryId].orEmpty(),
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    PressTextButton(onClick = { filterCategoryId = null }) {
                                        Text(stringResource(R.string.ledger_filter_clear))
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "ledger_summary") { shape ->
                    LedgerSummaryCard(
                        shape = shape,
                        month = month,
                        expenseMinor = summary.totalExpenseMinor,
                        incomeMinor = summary.totalIncomeMinor,
                        balanceMinor = summary.balanceMinor,
                        prevExpenseMinor = remember(config, month) {
                            config.monthSummary(month.minusMonths(1)).totalExpenseMinor
                        },
                        budgetMinor = budgetMinor,
                        onPickMonth = { showMonthPicker = true },
                        onEditBudget = { showBudgetEditor = true },
                        onMonthChange = { month = it },
                    )
                }
            }
            if (shares.isNotEmpty()) {
                section(stringResource(R.string.ledger_expense)) {
                    val otherLabel = stringResource(R.string.ledger_share_other)
                    val rows = buildShareRows(shares, otherLabel)
                    rows.forEachIndexed { index, row ->
                        item(key = "share-${row.key}") { shape ->
                            LedgerShareRow(
                                shape = shape,
                                name = row.name,
                                icon = row.icon,
                                amountMinor = row.amountMinor,
                                fraction = row.fraction,
                                barColor = ledgerShareColor(index),
                                onClick = if (row.key == "__other__") {
                                    null
                                } else {
                                    { filterCategoryId = row.key }
                                },
                            )
                        }
                    }
                }
            }
            if (filteredByDay.isEmpty()) {
                block(key = "ledger_empty") {
                    EmptyState(
                        message = stringResource(
                            if (filtering) R.string.ledger_search_empty else R.string.ledger_entries_empty,
                        ),
                    )
                }
            } else {
                filteredByDay.forEach { (day, dayEntries) ->
                    val dayNet = dayEntries.sumOf { entry ->
                        when {
                            entry.kind == LedgerEntryKind.TRANSFER -> 0L
                            entry.direction == LedgerDirection.INCOME -> entry.amountMinor
                            else -> -entry.amountMinor
                        }
                    }
                    section(
                        title = formatDayHeader(LocalDate.ofEpochDay(day)),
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
                            item(key = "entry-${entry.id}") { shape ->
                                LedgerEntryRow(
                                    shape = shape,
                                    entry = entry,
                                    config = config,
                                    onClick = {
                                        editingEntry = entry
                                        pendingDraft = null
                                        showEntrySheet = true
                                    },
                                    onLongClick = { deleteWithUndo(entry) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 撤销条：浮在内容层上方（LunoPage 之外），底部让位由宿主传入。
        AnimatedVisibility(
            visible = undo != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = PageGutter, end = PageGutter, bottom = undoBarBottomInset),
        ) {
            undo?.let { (_, entry) ->
                TodoUndoBar(
                    message = stringResource(R.string.ledger_deleted),
                    onUndo = {
                        scope.launch {
                            LedgerCenter.addEntry(entry)
                            if (undo?.first == entry.id) undo = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showEntrySheet) {
        LedgerEntrySheet(
            editing = editingEntry,
            initialDraft = pendingDraft,
            onDismissRequest = {
                showEntrySheet = false
                editingEntry = null
                pendingDraft = null
            },
        )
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

/** YearMonth 的 rememberSaveable saver（存 "2026-11" 字符串）。 */

/** 月汇总卡：月份左右切换（也可左右滑动）+ 支出 / 收入 / 结余 + 较上月 & 日均。 */
@Composable
private fun LedgerSummaryCard(
    shape: Shape,
    month: YearMonth,
    expenseMinor: Long,
    incomeMinor: Long,
    balanceMinor: Long,
    prevExpenseMinor: Long,
    budgetMinor: Long?,
    onPickMonth: () -> Unit,
    onEditBudget: () -> Unit,
    onMonthChange: (YearMonth) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 较上月：上月无数据时不展示（避免除零 / 无意义百分比）。
    val delta: Float? = if (prevExpenseMinor > 0) {
        (expenseMinor - prevExpenseMinor).toFloat() / prevExpenseMinor.toFloat()
    } else {
        null
    }
    val now = remember { LocalDate.now() }
    val daysElapsed = remember(month, now) {
        val daysInMonth = month.lengthOfMonth()
        if (YearMonth.from(now) == month) now.dayOfMonth.coerceAtMost(daysInMonth) else daysInMonth
    }
    val dailyAvg = if (daysElapsed > 0) expenseMinor / daysElapsed else 0L
    var dragAccum by remember { mutableFloatStateOf(0f) }
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(month) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragAccum > 72f) {
                                onMonthChange(month.minusMonths(1))
                            } else if (dragAccum < -72f) {
                                onMonthChange(month.plusMonths(1))
                            }
                            dragAccum = 0f
                        },
                        onDragCancel = { dragAccum = 0f },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            dragAccum += amount
                        },
                    )
                }
                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PressIconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
                    Icon(
                        imageVector = LunoIcons.ChevronRight.vector,
                        contentDescription = stringResource(R.string.ledger_month_prev),
                        modifier = Modifier.rotate(180f),
                    )
                }
                Text(
                    text = monthTitle(month),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .pressClickable(onClick = onPickMonth),
                )
                PressIconButton(onClick = { onMonthChange(month.plusMonths(1)) }) {
                    Icon(
                        imageVector = LunoIcons.ChevronRight.vector,
                        contentDescription = stringResource(R.string.ledger_month_next),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ListSpacing)) {
                LedgerAmount(
                    label = stringResource(R.string.ledger_expense),
                    minor = expenseMinor,
                    color = ledgerExpenseColor(),
                    modifier = Modifier.weight(1f),
                )
                LedgerAmount(
                    label = stringResource(R.string.ledger_income),
                    minor = incomeMinor,
                    color = ledgerIncomeColor(),
                    modifier = Modifier.weight(1f),
                )
                LedgerAmount(
                    label = stringResource(R.string.ledger_balance),
                    minor = balanceMinor,
                    modifier = Modifier.weight(1f),
                    emphasized = true,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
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
                expenseMinor = expenseMinor,
                budgetMinor = budgetMinor,
                onEditBudget = onEditBudget,
            )
        }
    }
}

/** 预算进度：已设预算画进度条 + 剩余/超支；未设则给「设预算」入口。 */
@Composable
private fun LedgerBudgetBlock(
    expenseMinor: Long,
    budgetMinor: Long?,
    onEditBudget: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (budgetMinor == null || budgetMinor <= 0L) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.ledger_budget_unset),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            PressTextButton(onClick = onEditBudget) {
                Text(stringResource(R.string.ledger_budget_set))
            }
        }
        return
    }
    val used = expenseMinor.coerceAtLeast(0L)
    val fraction = (used.toFloat() / budgetMinor.toFloat()).coerceIn(0f, 1f)
    val over = used > budgetMinor
    val remaining = budgetMinor - used
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.ledger_budget_label, formatMinorAmount(budgetMinor)),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (over) {
                stringResource(R.string.ledger_budget_over, formatMinorAmount(-remaining))
            } else {
                stringResource(R.string.ledger_budget_left, formatMinorAmount(remaining))
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (over) scheme.error else ledgerIncomeColor(),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CapsuleShape)
            .background(trackSurfaceColor())
            .pressClickable(onClick = onEditBudget),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(6.dp)
                .clip(CapsuleShape)
                .background(if (over) scheme.error else scheme.primary),
        )
    }
}

/** 比例 →「+12.3%」/「-4.0%」（保留一位小数，带正负号）。 */
private fun formatPercent(fraction: Float): String {
    val pct = fraction * 100f
    val sign = if (pct > 0f) {
        "+"
    } else if (pct < 0f) {
        "-"
    } else {
        ""
    }
    val abs = kotlin.math.abs(pct)
    return sign + String.format(java.util.Locale.ROOT, "%.1f", abs) + "%"
}

@Composable
private fun LedgerAmount(
    label: String,
    minor: Long,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    color: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Text(
            text = formatMinorAmount(minor),
            style = (if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium).tnum(),
            color = when {
                minor < 0 -> scheme.error
                color != null -> color
                else -> scheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 分类占比展示行（已把前 5 + 「其他」聚合好；UI 只负责画）。 */
private data class LedgerShareRowData(
    val key: String,
    val name: String,
    val icon: LunoIcon,
    val amountMinor: Long,
    val fraction: Float,
)

/** 最多展示 [ShareMaxRows] 行；超出时前 N-1 条 + 「其他」聚合，避免静默丢弃尾部金额。 */
private const val ShareMaxRows = 6

private fun buildShareRows(shares: List<LedgerCategoryShare>, otherLabel: String): List<LedgerShareRowData> {
    if (shares.size <= ShareMaxRows) {
        return shares.map {
            LedgerShareRowData(
                key = it.definition.id,
                name = it.definition.name,
                icon = ledgerIcon(it.definition),
                amountMinor = it.amountMinor,
                fraction = it.fraction,
            )
        }
    }
    val top = shares.take(ShareMaxRows - 1)
    val rest = shares.drop(ShareMaxRows - 1)
    val otherAmount = rest.sumOf { it.amountMinor }
    val otherFraction = rest.fold(0f) { acc, share -> acc + share.fraction }
    return top.map {
        LedgerShareRowData(
            key = it.definition.id,
            name = it.definition.name,
            icon = ledgerIcon(it.definition),
            amountMinor = it.amountMinor,
            fraction = it.fraction,
        )
    } + LedgerShareRowData(
        key = "__other__",
        name = otherLabel,
        icon = LunoIcons.Category,
        amountMinor = otherAmount,
        fraction = otherFraction,
    )
}

/** 占比条配色：按行号在主题色板里循环，让各分类可区分（仍全部落在主题色系内）。 */
@Composable
private fun ledgerShareColor(index: Int): Color {
    val s = MaterialTheme.colorScheme
    val palette = listOf(
        s.primary,
        s.tertiary,
        s.secondary,
        s.primary.copy(alpha = 0.55f),
        s.tertiary.copy(alpha = 0.55f),
        s.secondary.copy(alpha = 0.55f),
    )
    return palette[index % palette.size]
}

/** 分类占比行：图标 + 名称 + 金额 + 占比条（形状语义：占比条不是交互组件，无点击）。 */
@Composable
private fun LedgerShareRow(
    shape: Shape,
    name: String,
    icon: LunoIcon,
    amountMinor: Long,
    fraction: Float,
    barColor: Color,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.pressClickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = rememberIconVector(icon),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatMinorAmount(amountMinor),
                    style = MaterialTheme.typography.bodyMedium.tnum(),
                    color = scheme.onSurface,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CapsuleShape)
                    .background(trackSurfaceColor()),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                        .height(4.dp)
                        .clip(CapsuleShape)
                        .background(barColor),
                )
            }
        }
    }
}

/** 一条流水：分类/转账图标 + 摘要 + 金额。点按编辑，长按删除。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LedgerEntryRow(
    shape: Shape,
    entry: LedgerEntry,
    config: LedgerConfig,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val category = config.categoryById(entry.categoryId)
    val account = config.accountById(entry.accountId)
    val transferTo = config.accountById(entry.transferAccountId)
    val line = if (entry.isTransfer) {
        buildString {
            append(stringResource(R.string.ledger_transfer))
            append(" · ")
            append(account?.name ?: stringResource(R.string.ledger_account))
            append(" → ")
            append(transferTo?.name ?: stringResource(R.string.ledger_account))
            entry.note.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        }
    } else {
        buildString {
            append(category?.name ?: stringResource(R.string.ledger_category))
            entry.note.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
            account?.name?.let { append(" · ").append(it) }
        }
    }
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 16.dp, vertical = CardInnerSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = rememberIconVector(
                    if (entry.isTransfer) LunoIcons.SwapHoriz else category?.let { ledgerIcon(it) } ?: LunoIcons.Category,
                ),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (entry.isTransfer) {
                    formatMinorAmount(entry.amountMinor)
                } else {
                    (if (entry.direction == LedgerDirection.EXPENSE) "−" else "+") +
                        formatMinorAmount(entry.amountMinor)
                },
                style = MaterialTheme.typography.titleSmall.tnum(),
                color = when {
                    entry.isTransfer -> scheme.onSurfaceVariant
                    entry.direction == LedgerDirection.EXPENSE -> ledgerExpenseColor()
                    else -> ledgerIncomeColor()
                },
            )
        }
    }
}

/**
 * 分 → 「1234.56」：个人记账量级不加千分位，保留两位小数。
 *
 * 固定 `Locale.ROOT`：默认 locale 在阿拉伯语等区域会把 %d 渲染成非 ASCII 数字。
 */
fun formatMinorAmount(minor: Long): String {
    val negative = minor < 0
    val abs = if (negative) -minor else minor
    val text = "${groupThousands(abs / 100)}.${(abs % 100).toString().padStart(2, '0')}"
    return if (negative) "-$text" else text
}

/** 整数部分加千分位：`1234567` → `1,234,567`。 */
private fun groupThousands(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val sb = StringBuilder()
    var count = 0
    var i = digits.length - 1
    while (i >= 0) {
        sb.append(digits[i])
        count++
        if (count % 3 == 0 && i != 0) sb.append(',')
        i--
    }
    return sb.reverse().toString()
}

/** 等宽数字（tabular figures），金额纵向对齐。 */
internal fun androidx.compose.ui.text.TextStyle.tnum(): androidx.compose.ui.text.TextStyle = copy(fontFeatureSettings = "tnum")

/** 支出语义色（主题双色：支出=主色）。 */
@Composable
internal fun ledgerExpenseColor(): Color = MaterialTheme.colorScheme.primary

/** 收入语义色（主题双色：收入=次色）。 */
@Composable
internal fun ledgerIncomeColor(): Color = MaterialTheme.colorScheme.tertiary

/** 月份标题：「2026年12月」/「Dec 2026」，走资源避免中英混排。 */
@Composable
fun monthTitle(month: YearMonth): String = stringResource(R.string.ledger_month_title, month.year, month.monthValue)

/** 日期分组头（@Composable：「今天」需要 stringResource，星期取当前 locale）。 */
@Composable
fun formatDayHeader(date: LocalDate): String {
    if (date == LocalDate.now()) return stringResource(R.string.ledger_today)
    // 走 LocalLocale（可观察）而不是 Locale.getDefault()：切系统语言时分组头跟着重排。
    val weekday = date.dayOfWeek.getDisplayName(
        java.time.format.TextStyle.SHORT,
        LocalLocale.current.platformLocale,
    )
    return stringResource(R.string.ledger_day_header, date.monthValue, date.dayOfMonth, weekday)
}

/** 日期短标签（录入页 chip）：「11月30日」/「Nov 30」。 */
@Composable
fun formatShortDate(date: LocalDate): String = stringResource(R.string.ledger_date_short, date.monthValue, date.dayOfMonth)
