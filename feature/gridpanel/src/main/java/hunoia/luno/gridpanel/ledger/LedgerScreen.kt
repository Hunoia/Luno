package hunoia.luno.gridpanel.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.LedgerCategoryShare
import hunoia.luno.config.model.LedgerConfig
import hunoia.luno.config.model.LedgerDirection
import hunoia.luno.config.model.LedgerEntry
import hunoia.luno.config.model.categoryShares
import hunoia.luno.config.model.ledgerMonthRange
import hunoia.luno.config.model.monthSummary
import hunoia.luno.domain.gridpanel.LedgerCenter
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.todo.TodoUndoBar
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberIconVector
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private const val UndoBarMillis = 4_000L

/**
 * 记账页：月切换 + 汇总头 + 分类占比 + 按天分组流水；主操作「记一笔」挂动作底栏胶囊。
 *
 * 数据走 [LedgerCenter] 门面；统计是 `:core:domain` 纯函数（monthSummary / categoryShares）。
 * 删除 = 行长按，底部撤销条按原值插回（待办页同款语义）。
 */
@Composable
fun LedgerScreen(
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier,
    undoBarBottomInset: androidx.compose.ui.unit.Dp = 12.dp,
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
    var showEntrySheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var undo by remember { mutableStateOf<Pair<String, LedgerEntry>?>(null) }

    // 撤销计时归页面：同一键的新动作会重置 LaunchedEffect 重新计时。
    LaunchedEffect(undo) {
        val action = undo ?: return@LaunchedEffect
        delay(UndoBarMillis)
        if (undo === action) undo = null
    }

    val summary = remember(config, month) { config.monthSummary(month) }
    val shares = remember(config, month) { config.categoryShares(month, LedgerDirection.EXPENSE) }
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

    fun deleteWithUndo(entry: LedgerEntry) {
        scope.launch {
            LedgerCenter.deleteEntry(entry.id)
            undo = entry.id to entry
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LunoPage(
            title = "${month.year}年${month.monthValue}月",
            onBack = onBack,
            actions = {
                PressIconButton(onClick = onOpenCategories) {
                    Icon(
                        imageVector = LunoIcons.Category.vector,
                        contentDescription = stringResource(R.string.ledger_categories_title),
                    )
                }
            },
            bottomBar = { hazeState ->
                LunoActionBar(hazeState = hazeState) {
                    LunoActionBarItem(
                        onClick = {
                            editingEntry = null
                            showEntrySheet = true
                        },
                        icon = LunoIcons.Add,
                        contentDescription = stringResource(R.string.ledger_add_entry),
                    )
                }
            },
        ) {
            list {
                section {
                    item(key = "ledger_summary") { shape ->
                        LedgerSummaryCard(
                            month = month,
                            expenseMinor = summary.totalExpenseMinor,
                            incomeMinor = summary.totalIncomeMinor,
                            balanceMinor = summary.balanceMinor,
                            onMonthChange = { month = it },
                        )
                    }
                }
                if (shares.isNotEmpty()) {
                    section(stringResource(R.string.ledger_expense)) {
                        shares.take(6).forEach { share ->
                            item(key = "share-${share.definition.id}") { shape ->
                                LedgerShareRow(share = share)
                            }
                        }
                    }
                }
                if (entriesByDay.isEmpty()) {
                    item(key = "ledger_empty") {
                        EmptyState(message = stringResource(R.string.ledger_entries_empty))
                    }
                } else {
                    entriesByDay.forEach { (day, dayEntries) ->
                        section(title = formatDayHeader(LocalDate.ofEpochDay(day))) {
                            dayEntries.forEach { entry ->
                                item(key = "entry-${entry.id}") { shape ->
                                    LedgerEntryRow(
                                        entry = entry,
                                        config = config,
                                        onClick = {
                                            editingEntry = entry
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
            month = month,
            editing = editingEntry,
            onDismissRequest = {
                showEntrySheet = false
                editingEntry = null
            },
        )
    }
}

/** YearMonth 的 rememberSaveable saver（存 "2026-11" 字符串）。 */

/** 月汇总卡：月份左右切换 + 支出 / 收入 / 结余三个数字。 */
@Composable
private fun LedgerSummaryCard(
    month: YearMonth,
    expenseMinor: Long,
    incomeMinor: Long,
    balanceMinor: Long,
    onMonthChange: (YearMonth) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = CardInnerSpacing),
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
                text = "${month.year}年${month.monthValue}月",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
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
                modifier = Modifier.weight(1f),
            )
            LedgerAmount(
                label = stringResource(R.string.ledger_income),
                minor = incomeMinor,
                modifier = Modifier.weight(1f),
            )
            LedgerAmount(
                label = stringResource(R.string.ledger_balance),
                minor = balanceMinor,
                modifier = Modifier.weight(1f),
                emphasized = true,
            )
        }
    }
}

@Composable
private fun LedgerAmount(
    label: String,
    minor: Long,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Text(
            text = formatMinorAmount(minor),
            style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            color = if (minor < 0) scheme.error else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 分类占比行：图标 + 名称 + 金额 + 占比条（形状语义：占比条不是交互组件，无点击）。 */
@Composable
private fun LedgerShareRow(share: LedgerCategoryShare) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = CardInnerSpacing),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = rememberIconVector(ledgerIcon(share.definition)),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = share.definition.name,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatMinorAmount(share.amountMinor),
                style = MaterialTheme.typography.bodyMedium,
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
                    .fillMaxWidth(share.fraction.coerceIn(0.02f, 1f))
                    .height(4.dp)
                    .clip(CapsuleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** 一条流水：分类图标 + 「分类 · 备注 · 支付」+ 带方向符号的金额。点按编辑，长按删除。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LedgerEntryRow(
    entry: LedgerEntry,
    config: LedgerConfig,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val category = config.categoryById(entry.categoryId)
    val payment = config.paymentById(entry.paymentMethodId)
    val line = buildString {
        append(category?.name ?: stringResource(R.string.ledger_category))
        entry.note.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
        payment?.name?.let { append(" · ").append(it) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = PageGutter, vertical = CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = rememberIconVector(category?.let { ledgerIcon(it) } ?: LunoIcons.Category),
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
            text = (if (entry.direction == LedgerDirection.EXPENSE) "−" else "+") +
                formatMinorAmount(entry.amountMinor),
            style = MaterialTheme.typography.titleSmall,
            color = if (entry.direction == LedgerDirection.EXPENSE) scheme.onSurface else scheme.primary,
        )
    }
}

/** 分 → 「1,234.56」亿元内不加千分位（个人记账量级），保留两位小数。 */
fun formatMinorAmount(minor: Long): String {
    val negative = minor < 0
    val abs = if (negative) -minor else minor
    val text = "%d.%02d".format(abs / 100, abs % 100)
    return if (negative) "-$text" else text
}

/** 日期分组头（@Composable：「今天」需要 stringResource）。 */
@Composable
fun formatDayHeader(date: LocalDate): String {
    val todayLabel = stringResource(R.string.ledger_today)
    return if (date == LocalDate.now()) {
        todayLabel
    } else {
        val weekday = when (date.dayOfWeek) {
            java.time.DayOfWeek.MONDAY -> "周一"
            java.time.DayOfWeek.TUESDAY -> "周二"
            java.time.DayOfWeek.WEDNESDAY -> "周三"
            java.time.DayOfWeek.THURSDAY -> "周四"
            java.time.DayOfWeek.FRIDAY -> "周五"
            java.time.DayOfWeek.SATURDAY -> "周六"
            java.time.DayOfWeek.SUNDAY -> "周日"
        }
        "${date.monthValue}月${date.dayOfMonth}日 $weekday"
    }
}
