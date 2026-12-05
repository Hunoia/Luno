package hunoia.luno.records.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.ledgerMonthRange
import hunoia.luno.config.model.records.monthSummary
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.records.todo.TodoUndoBar
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LedgerSwipeToAssetsThreshold
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private const val UndoBarMillis = 4_000L

/** 汇总卡横滑切月的提交阈值（px，沿用既有手感）。 */
private const val MonthSwipeThresholdPx = 72f

/**
 * 记账一级 tab 的内容：月切换 + 精简汇总 + 按天分组流水。
 *
 * 主页只留执行面：统计明细在 `LedgerStats`，搜索是页内展开态（顶栏由外壳隐藏），
 * 资产入口是页面左滑（卡片自己的横滑仍只负责切月）。
 * 数据走 [LedgerCenter] 门面；统计是 `:core:domain` 纯函数。
 */
@Composable
fun LedgerTabContent(
    modifier: Modifier = Modifier,
    /** 功能球 / 记录中心快记触发：+1 后这里消费一次并归零，避免重进 tab 又弹窗。 */
    addRequest: Int = 0,
    onAddRequestHandled: () -> Unit = {},
    /** 顶栏搜索按钮触发：+1 后展开页内搜索态并归零。 */
    searchRequest: Int = 0,
    onSearchRequestHandled: () -> Unit = {},
    searchActive: Boolean = false,
    onSearchActiveChange: (Boolean) -> Unit = {},
    onOpenStats: (YearMonth) -> Unit = {},
    onOpenAssets: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = 12.dp,
) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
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
    var showMonthPicker by remember { mutableStateOf(false) }

    fun closeSearch() {
        // 只收键盘，不主动清焦点：IME 翻转为隐藏后由 ClearFocusOnImeHidden 统一清
        // （ui-guidelines §3.2 第 7 条，焦点门禁只允许这一处实现）。
        keyboard?.hide()
        onSearchActiveChange(false)
    }

    // 功能球 / 记录中心快记：调用方把请求数 +1，这里消费一次后归零。
    LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            editingEntry = null
            pendingDraft = null
            showEntrySheet = true
            onAddRequestHandled()
        }
    }

    // 顶栏搜索按钮：进入搜索态（内容层接管，顶栏由外壳隐藏）。
    LaunchedEffect(searchRequest) {
        if (searchRequest > 0) {
            onSearchActiveChange(true)
            onSearchRequestHandled()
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

    if (searchActive) {
        BackHandler { closeSearch() }
        LedgerSearchContent(
            month = month,
            modifier = modifier,
            onDismiss = ::closeSearch,
            onEditEntry = { entry ->
                editingEntry = entry
                pendingDraft = null
                showEntrySheet = true
            },
        )
    } else {
        LedgerHomeContent(
            modifier = modifier,
            state = state,
            config = config,
            month = month,
            summary = summary,
            entriesByDay = entriesByDay,
            bottomContentPadding = bottomContentPadding,
            undoBarBottomInset = undoBarBottomInset,
            undo = undo,
            onMonthChange = { month = it },
            onPickMonth = { showMonthPicker = true },
            onOpenStats = { onOpenStats(month) },
            onOpenAssets = onOpenAssets,
            onEntryClick = { entry ->
                editingEntry = entry
                pendingDraft = null
                showEntrySheet = true
            },
            onEntryLongClick = ::deleteWithUndo,
            onUndo = {
                undo?.let { (_, entry) ->
                    scope.launch {
                        LedgerCenter.addEntry(entry)
                        if (undo?.first == entry.id) undo = null
                    }
                }
            },
        )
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
}

/** 常态主页：汇总卡 + 按天流水 + 撤销条 + 左滑进资产。 */
@Composable
private fun LedgerHomeContent(
    modifier: Modifier,
    state: LazyListState,
    config: LedgerConfig,
    month: YearMonth,
    summary: hunoia.luno.config.model.records.LedgerMonthSummary,
    entriesByDay: Map<Long, List<LedgerEntry>>,
    bottomContentPadding: Dp,
    undoBarBottomInset: Dp,
    undo: Pair<String, LedgerEntry>?,
    onMonthChange: (YearMonth) -> Unit,
    onPickMonth: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenAssets: () -> Unit,
    onEntryClick: (LedgerEntry) -> Unit,
    onEntryLongClick: (LedgerEntry) -> Unit,
    onUndo: () -> Unit,
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { LedgerSwipeToAssetsThreshold.toPx() }
    var dragAmount by remember { mutableFloatStateOf(0f) }
    val assetsLabel = stringResource(R.string.ledger_open_assets)
    val progress = (-dragAmount / thresholdPx).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(assetsLabel) {
                        onOpenAssets()
                        true
                    },
                )
            }
            .pointerInput(thresholdPx, onOpenAssets) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAmount = 0f },
                    onDragCancel = { dragAmount = 0f },
                    onDragEnd = {
                        if (dragAmount <= -thresholdPx) onOpenAssets()
                        dragAmount = 0f
                    },
                    onHorizontalDrag = { change, amount ->
                        // 只接管左滑；右滑留给卡片 / 其他横向组件。
                        if (amount < 0f) {
                            change.consume()
                            dragAmount += amount
                        }
                    },
                )
            },
    ) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
            bottomContentPadding = bottomContentPadding,
        ) {
            section {
                item(key = "ledger_summary") { shape ->
                    LedgerSummaryCard(
                        shape = shape,
                        month = month,
                        expenseMinor = summary.totalExpenseMinor,
                        incomeMinor = summary.totalIncomeMinor,
                        balanceMinor = summary.balanceMinor,
                        onPickMonth = onPickMonth,
                        onMonthChange = onMonthChange,
                        onOpenStats = onOpenStats,
                    )
                }
            }
            if (entriesByDay.isEmpty()) {
                block(key = "ledger_empty") {
                    EmptyState(message = stringResource(R.string.ledger_entries_empty))
                }
            } else {
                entriesByDay.forEach { (day, dayEntries) ->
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
                                    onClick = { onEntryClick(entry) },
                                    onLongClick = { onEntryLongClick(entry) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 左滑提示：跟手浮现，松手达阈值才提交（未达阈值回落）。
        if (progress > 0.01f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = PageGutter)
                    .graphicsLayer {
                        alpha = progress
                        translationX = (1f - progress) * 48.dp.toPx()
                    }
                    .clip(CapsuleShape)
                    .background(cardSurfaceColor())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = LunoIcons.AccountBalanceWallet.vector,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = assetsLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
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
            if (undo != null) {
                TodoUndoBar(
                    message = stringResource(R.string.ledger_deleted),
                    onUndo = onUndo,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 月汇总卡：月份左右切换（箭头 / 点标题 / 卡内横滑）+ 支出 / 收入 / 结余，点卡片进统计。
 *
 * 月份头控件自己消费点击（选月 / 切月），其余区域点按进 `LedgerStats`；卡内横滑仍只切月。
 * 统计明细（较上月 / 日均 / 预算 / 分类占比 / 趋势）不在这里。
 */
@Composable
private fun LedgerSummaryCard(
    shape: androidx.compose.ui.graphics.Shape,
    month: YearMonth,
    expenseMinor: Long,
    incomeMinor: Long,
    balanceMinor: Long,
    onPickMonth: () -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onOpenStats: () -> Unit,
) {
    var dragAccum by remember { mutableFloatStateOf(0f) }
    val statsLabel = stringResource(R.string.ledger_view_stats)
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClickLabel = statsLabel, onClick = onOpenStats)
                .pointerInput(month) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragAccum > MonthSwipeThresholdPx) {
                                onMonthChange(month.minusMonths(1))
                            } else if (dragAccum < -MonthSwipeThresholdPx) {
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
            LedgerMonthHeader(
                month = month,
                onPrev = { onMonthChange(month.minusMonths(1)) },
                onNext = { onMonthChange(month.plusMonths(1)) },
                onPick = onPickMonth,
            )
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
        }
    }
}
