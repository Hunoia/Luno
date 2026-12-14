package hunoia.luno.records.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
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
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.theme.CardContentHorizontalPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LedgerSwipeToAssetsThreshold
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MotionSettle
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.tnum
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** 汇总卡横滑切月的提交阈值（px，沿用既有手感）。 */
private const val MonthSwipeThresholdPx = 72f

/**
 * 记账一级 tab 的内容：月切换 + 精简汇总 + 按天分组流水。
 *
 * 主页只留执行面：统计明细在 `LedgerStats`，搜索是页内展开态（顶栏由外壳隐藏），
 * 资产入口是页内全宽覆盖面板（左滑跟手滑入，ui-guidelines §5.1；卡片自己的横滑仍只切月）。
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
    /** 面板内点账户行：进账户详情（真二级页，由宿主走导航）。 */
    onOpenAccount: (String) -> Unit = {},
    /** 资产面板编排器：宿主创建并持有（面板画在 LunoPage 之外的层），这里只驱动。 */
    panel: LedgerAssetsPanelController,
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = ListItemVerticalPadding,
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
    // 「自动记账失败 → 手动记一笔」/「打开记一笔」：页面自己消费收件箱，
    // 失败重试与预填录入不依赖组装根传参。
    val inboxRequest by LedgerDraftInbox.request.collectAsStateWithLifecycle()
    var showEntrySheet by remember { mutableStateOf(false) }
    var pendingDraft by remember { mutableStateOf<LedgerEntryDraft?>(null) }
    var editingEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    val undo = rememberLedgerUndoState()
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

    LaunchedEffect(inboxRequest) {
        val request = inboxRequest ?: return@LaunchedEffect
        LedgerDraftInbox.consume()
        editingEntry = null
        pendingDraft = when (request) {
            is LedgerDraftRequest.Retry -> LedgerEntryDraft.fromEntry(request.entry)
            is LedgerDraftRequest.Open -> LedgerEntryDraft.fromPrefill(request.prefill)
        }
        showEntrySheet = true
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
            undo.offer(entry)
        }
    }

    fun undoDelete(entry: LedgerEntry) {
        scope.launch {
            LedgerCenter.addEntry(entry)
            if (undo.pending === entry) undo.consume()
        }
    }

    // 资产面板（页内覆盖层，不进导航栈）：进度 0..1 跟手驱动，编排收在 controller 里
    // （宿主创建并传进来，面板层画在 LunoPage 之外，盖过顶栏 / dock）。
    // 搜索态展开时面板强制归零（两层覆盖不同时在场）。
    val panelController = panel
    val density = LocalDensity.current
    val panelWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    LaunchedEffect(searchActive) {
        if (searchActive && panelController.progress > 0f) panelController.close(instant = true)
    }

    // 主页与搜索共用同一条删除撤销：底栏（dock）始终在场，撤销条让开同一段底部高度。
    Box(modifier = modifier.fillMaxSize()) {
        if (searchActive) {
            BackHandler { closeSearch() }
            LedgerSearchContent(
                modifier = Modifier.fillMaxSize(),
                onDismiss = ::closeSearch,
                onEditEntry = { entry ->
                    editingEntry = entry
                    pendingDraft = null
                    showEntrySheet = true
                },
                onDeleteEntry = ::deleteWithUndo,
            )
        } else {
            LedgerHomeContent(
                modifier = Modifier.fillMaxSize(),
                state = state,
                config = config,
                month = month,
                summary = summary,
                entriesByDay = entriesByDay,
                bottomContentPadding = bottomContentPadding,
                onMonthChange = { month = it },
                onPickMonth = { showMonthPicker = true },
                onOpenStats = { onOpenStats(month) },
                onEntryClick = { entry ->
                    editingEntry = entry
                    pendingDraft = null
                    showEntrySheet = true
                },
                onEntryLongClick = ::deleteWithUndo,
                onOpenSearch = { onSearchActiveChange(true) },
                // 左滑跟手开面板：拖动逐帧写进度，松手按阈值落位 / 回落。
                onAssetsDrag = { delta -> panelController.drag(delta, panelWidthPx) },
                onAssetsSettle = { open -> panelController.settle(open, scope) },
            )
        }
        LedgerUndoHost(
            state = undo,
            onUndo = ::undoDelete,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = PageGutter, end = PageGutter, bottom = undoBarBottomInset),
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

/** 常态主页：汇总卡 + 按天流水 + 撤销条 + 左滑跟手进资产面板。 */
@Composable
private fun LedgerHomeContent(
    modifier: Modifier,
    state: LazyListState,
    config: LedgerConfig,
    month: YearMonth,
    summary: hunoia.luno.config.model.records.LedgerMonthSummary,
    entriesByDay: Map<Long, List<LedgerEntry>>,
    bottomContentPadding: Dp,
    onMonthChange: (YearMonth) -> Unit,
    onPickMonth: () -> Unit,
    onOpenStats: () -> Unit,
    /** 拖动回调：delta 为本帧横移（px，左滑为负）；宿主写进面板进度。 */
    onAssetsDrag: (Float) -> Unit,
    /** 松手结算：true = 拖过阈值落位全开，false = 弹回。 */
    onAssetsSettle: (Boolean) -> Unit,
    onEntryClick: (LedgerEntry) -> Unit,
    onEntryLongClick: (LedgerEntry) -> Unit,
    onOpenSearch: () -> Unit,
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { LedgerSwipeToAssetsThreshold.toPx() }
    val widthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    var dragAmount by remember { mutableFloatStateOf(0f) }
    val assetsLabel = stringResource(R.string.ledger_open_assets)
    // 回调用 rememberUpdatedState 包一层：pointerInput 的 key 只放稳定值，
    // 否则拖动中一次重组（新 lambda 实例）就会重启手势、把进行中的拖动取消掉。
    val currentDrag by rememberUpdatedState(onAssetsDrag)
    val currentSettle by rememberUpdatedState(onAssetsSettle)

    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(assetsLabel) {
                        currentSettle(true)
                        true
                    },
                )
            }
            .pointerInput(thresholdPx, widthPx) {
                // 面板开着时它整层在上面、自己接管手势，这里不会收到事件；
                // 因此无条件挂检测器即可，不需要按面板状态切 key（切 key 会取消进行中的拖动）。
                detectHorizontalDragGestures(
                    onDragStart = { dragAmount = 0f },
                    onDragCancel = {
                        dragAmount = 0f
                        currentSettle(false)
                    },
                    onDragEnd = {
                        currentSettle(dragAmount <= -thresholdPx)
                        dragAmount = 0f
                    },
                    onHorizontalDrag = { change, amount ->
                        // 只接管左滑；右滑留给卡片 / 其他横向组件。
                        if (amount < 0f) {
                            change.consume()
                            dragAmount += amount
                            currentDrag(amount)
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
                    EmptyState(
                        message = stringResource(R.string.ledger_entries_empty),
                        action = {
                            PressTextButton(onClick = onOpenSearch) {
                                Text(stringResource(R.string.ledger_empty_search))
                            }
                        },
                    )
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
                .padding(horizontal = CardContentHorizontalPadding, vertical = CardInnerSpacing),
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

/**
 * 资产面板的编排器：进度跟手写、松手按阈值落位 / 回落（`MotionSettle`）。
 *
 * [progress] 是快照状态，面板层与 scrim 读它逐帧重绘；[open] 只是镜像（back / 自愈判断用），
 * 不驱动进度——真值永远是 [progress]。
 *
 * 账户详情是导航栈里的二级页：进详情时 Home 的组合被销毁，返回时若编排器只靠普通
 * `remember` 会重建成「已关闭」，面板就丢了。所以暴露 [Saver]，由宿主用
 * `rememberSaveable` 持有（见 `HomeScreen`），返回 / 旋转都按原进度恢复。
 */
class LedgerAssetsPanelController(
    initialProgress: Float = 0f,
    initiallyVisible: Boolean = false,
) {
    private val progressState = mutableFloatStateOf(initialProgress)
    private var animJob: kotlinx.coroutines.Job? = null

    /** 当前面板进度 0..1（0 = 全关）。只在 `graphicsLayer` 等绘制期读取，避免逐帧重组。 */
    val progress: Float get() = progressState.floatValue

    /** 面板层是否在组合里（拉开到首帧后为 true，收回播完才置 false）。 */
    var visible: Boolean by mutableStateOf(initiallyVisible)
        private set

    /** 跟手写进度：交付 [delta] px（开=左滑负，关=右滑正）；先停掉在跑的动画。 */
    fun drag(delta: Float, panelWidthPx: Float) {
        if (panelWidthPx <= 0f) return
        cancelAnim()
        visible = true
        progressState.floatValue = (progressState.floatValue - delta / panelWidthPx).coerceIn(0f, 1f)
    }

    /** 松手结算：[open]=true 落位全开，否则收回；拖动标记一并清。 */
    fun settle(open: Boolean, scope: CoroutineScope) {
        if (open) visible = true
        animateTo(if (open) 1f else 0f, scope)
    }

    /** 程序化关闭（返回键 / scrim 点击 / 搜索态接管）：[instant] 直接归零不播动画。 */
    fun close(instant: Boolean = false, scope: CoroutineScope? = null) {
        when {
            instant || scope == null -> {
                cancelAnim()
                progressState.floatValue = 0f
                visible = false
            }

            else -> animateTo(0f, scope)
        }
    }

    private fun cancelAnim() {
        animJob?.cancel()
        animJob = null
    }

    /** 逐帧 `animate` 写进度（本版 Animatable 没有可用的 cancel，改用 suspend animate）。 */
    private fun animateTo(target: Float, scope: CoroutineScope) {
        cancelAnim()
        animJob = scope.launch {
            androidx.compose.animation.core.animate(
                initialValue = progressState.floatValue,
                targetValue = target,
                animationSpec = tween(MotionSettle),
            ) { value, _ ->
                progressState.floatValue = value
            }
            // 播完才收层：target == 0 时整层（含 scrim）退出组合。
            if (target == 0f) visible = false
        }
    }

    companion object {
        /** 跨导航 / 配置变更保存开合状态：面板回到原进度，动画 job 不跨进程保存。 */
        val Saver = listSaver<LedgerAssetsPanelController, Any>(
            save = { listOf(it.visible, it.progress) },
            restore = {
                LedgerAssetsPanelController(
                    initialProgress = it[1] as Float,
                    initiallyVisible = it[0] as Boolean,
                )
            },
        )
    }
}
