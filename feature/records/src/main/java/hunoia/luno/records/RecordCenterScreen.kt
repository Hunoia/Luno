package hunoia.luno.records

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.hapticTick
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.TrendGoalDirection
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.samplesFor
import hunoia.luno.config.model.records.trendEntry
import hunoia.luno.config.model.records.trendFieldStats
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.HabitCenter
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.domain.TrendCenter
import hunoia.luno.records.habit.HabitTodayTile
import hunoia.luno.records.habit.PendingHabitCheck
import hunoia.luno.records.habit.groupHabitsToday
import hunoia.luno.records.habit.toPendingCheck
import hunoia.luno.records.ledger.LedgerSummaryTile
import hunoia.luno.records.note.NotesSummaryTile
import hunoia.luno.records.todo.TodoCard
import hunoia.luno.records.todo.TodoEditDialog
import hunoia.luno.records.todo.TodoUndoBar
import hunoia.luno.records.todo.TodoUrgency
import hunoia.luno.records.todo.groupPending
import hunoia.luno.records.todo.rememberNow
import hunoia.luno.records.trend.TrendRecordDialog
import hunoia.luno.records.trend.TrendSparkline
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.records.trend.trendDeltaArrow
import hunoia.luno.records.trend.trendDeltaColor
import hunoia.luno.records.trend.trendFieldLabel
import hunoia.luno.records.trend.trendGaugeProgress
import hunoia.luno.records.trend.trendSeriesColor
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.SectionBadge
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

private const val CenterPreviewCount = 5

/** 趋势卡自绘元素：主色点、今日记录状态点与全宽 sparkline。 */
private val TrendCardVerticalPadding = 10.dp
private val TrendCardSpacing = 4.dp
private val TrendCardDotSize = 9.dp
private val TrendCardSmallDotSize = 6.dp
private val TrendCardStatusDotSize = 10.dp
private val TrendCardDotGap = 6.dp
private val TrendCardInlineGap = 4.dp
private val TrendCardStatusStroke = 1.dp
private val TrendCardStatusRingStroke = 1.5.dp
private val TrendSparklineHeight = 84.dp
private val TrendLegendGap = 10.dp
private val TrendLegendDotGap = 3.dp

/**
 * 记录中心：替换原趋势 tab 的跨域执行面。
 *
 * 习惯/待办只展示「今天」的摘要与轻操作：习惯「查看全部」进二级列表页，待办切到待办 tab；
 * 趋势是主内容。摘要用三个环替代整句统计，趋势卡用全宽 sparkline 替代文字串；所有写入
 * 走各自 domain 门面。
 */
@Composable
fun RecordCenterScreen(
    onOpenHabit: (String) -> Unit,
    onOpenMetric: (String) -> Unit,
    onOpenHabitList: () -> Unit,
    onOpenTodosTab: () -> Unit,
    onNewHabit: () -> Unit,
    onNewMetric: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLedger: () -> Unit = {},
    onQuickAddLedger: () -> Unit = onOpenLedger,
    onOpenNotes: () -> Unit = {},
    state: LazyListState = rememberLazyListState(),
    bottomContentPadding: Dp = ContentBottom,
    undoBarBottomInset: Dp = 12.dp,
) {
    val habitConfig by HabitCenter.habitConfig.collectAsStateWithLifecycle(initialValue = HabitCenter.latestHabitConfig())
    val todoConfig by TodoCenter.todoConfig.collectAsStateWithLifecycle(initialValue = TodoCenter.latestTodoConfig())
    val trendConfig by TrendCenter.trendConfig.collectAsStateWithLifecycle(initialValue = TrendCenter.latestTrendConfig())
    val today = rememberTodayEpochDay()
    val now = rememberNow()
    val zone = remember { ZoneId.systemDefault() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    val habitGroups = remember(habitConfig, today) { groupHabitsToday(habitConfig, today) }
    val pendingTodos = remember(todoConfig.todos, now) {
        groupPending(todoConfig.todos.filterNot { it.done }, now)
            .filter { it.urgency == TodoUrgency.Overdue || it.urgency == TodoUrgency.Today }
            .flatMap { it.todos }
    }
    val overdueTodos = remember(pendingTodos) {
        pendingTodos.filter { todo ->
            groupPending(listOf(todo), now).any { it.urgency == TodoUrgency.Overdue }
        }
    }
    val trendRows = remember(trendConfig, today, zone) {
        trendConfig.metrics.map { metric ->
            val entries = trendConfig.entriesOf(metric.id)
            val recordedToday = entries.any { epochDayOf(it.atMillis, zone) == today }
            metric to recordedToday
        }
    }
    val recordedTodayByMetric = remember(trendRows) { trendRows.associate { it.first.id to it.second } }
    val habitDone = habitGroups.done.size
    val habitTotal = habitDone + habitGroups.due.size
    // 今天没有应打卡的习惯时也要留入口：判据用「有没有习惯」，不是「今天有没有事」。
    val habitCount = remember(habitConfig) { habitConfig.habits.size }
    val todoDoneToday = remember(todoConfig.todos, today, zone) {
        todoConfig.todos.count { todo ->
            todo.done && todo.completedAt?.let { epochDayOf(it, zone) == today } == true
        }
    }
    val metricDone = trendRows.count { it.second }

    var pendingHabit by remember { mutableStateOf<PendingHabitCheck?>(null) }
    var editingTodoId by remember { mutableStateOf<String?>(null) }
    var recordingMetricId by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<CenterUndo?>(null) }

    LaunchedEffect(undo) {
        val action = undo ?: return@LaunchedEffect
        delay(CenterUndoMillis)
        if (undo === action) undo = null
    }

    fun complete(todo: hunoia.luno.config.model.records.TodoItem) {
        scope.launch {
            TodoCenter.toggleTodo(todo.id, true)
            undo = CenterUndo(text = todo.text, kind = CenterUndoKind.Complete) {
                scope.launch { TodoCenter.toggleTodo(todo.id, false) }
            }
        }
    }

    val recordingMetric = recordingMetricId?.let { trendConfig.metricById(it) }
    val hasAny = habitTotal > 0 || pendingTodos.isNotEmpty() || trendConfig.metrics.isNotEmpty()
    // 方形卡列数：常规两列，大字号单列（判据见 recordGridColumns）。
    val gridColumns = recordGridColumns(LocalDensity.current.fontScale)

    Box(modifier = modifier.fillMaxSize()) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
        ) {
            lazy {
                if (hasAny) {
                    item(key = "record_summary") {
                        group {
                            item { shape ->
                                RecordSummaryGauges(
                                    shape = shape,
                                    habitDone = habitDone,
                                    habitTotal = habitTotal,
                                    todoDone = todoDoneToday,
                                    todoTotal = pendingTodos.size + todoDoneToday,
                                    todoOverdue = overdueTodos.size,
                                    metricDone = metricDone,
                                    metricTotal = trendConfig.metrics.size,
                                )
                            }
                        }
                    }
                } else {
                    item(key = "record_empty") {
                        EmptyState(
                            message = stringResource(R.string.record_center_empty),
                            action = {
                                PressTextButton(onClick = onNewMetric) {
                                    Text(stringResource(R.string.trend_add))
                                }
                            },
                        )
                    }
                }
                // 记账 + 笔记聚合：同组两张双列卡；完整流水 / 列表在各自 tab。
                item(key = "record_ledger_notes") {
                    RecordTilePair(
                        columns = gridColumns,
                        first = { modifier ->
                            LedgerSummaryTile(
                                onOpen = onOpenLedger,
                                onQuickAdd = onQuickAddLedger,
                                modifier = modifier.heightIn(min = RecordTileMinHeight),
                            )
                        },
                        second = { modifier ->
                            NotesSummaryTile(
                                onOpen = onOpenNotes,
                                modifier = modifier.heightIn(min = RecordTileMinHeight),
                            )
                        },
                    )
                }
                if (habitCount > 0) {
                    item(key = "record_habits_header") {
                        // 习惯不再占一级 tab：整页入口恒在（回滑 / 全部完成时也能进完整列表）。
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, habitCount)
                        LunoSectionTitle(
                            title = stringResource(R.string.habit_list_title),
                            trailing = {
                                Box(
                                    modifier = Modifier.pressClickable(
                                        onClickLabel = viewAllLabel,
                                        onClick = onOpenHabitList,
                                    ),
                                ) {
                                    SectionBadge(text = viewAllLabel)
                                }
                            },
                        )
                    }
                    if (habitGroups.due.isNotEmpty()) {
                        item(key = "record_habits_grid") {
                            RecordTileGrid(
                                items = habitGroups.due.take(CenterPreviewCount),
                                columns = gridColumns,
                            ) { row, tileModifier ->
                                HabitTodayTile(
                                    row = row,
                                    onOpen = { onOpenHabit(row.habitId) },
                                    onCheck = {
                                        if (row.target == 1 && !row.checkedToday) {
                                            view.hapticTick()
                                            scope.launch { HabitCenter.incrementHabit(row.habitId, today) }
                                        } else {
                                            pendingHabit = row.toPendingCheck()
                                        }
                                    },
                                    modifier = tileModifier.heightIn(min = RecordHabitTileMinHeight),
                                )
                            }
                        }
                    }
                }
                if (pendingTodos.isNotEmpty()) {
                    item(key = "record_todos_header") {
                        val viewAllLabel = stringResource(R.string.record_center_view_all_badge, pendingTodos.size)
                        LunoSectionTitle(
                            title = stringResource(R.string.todo_list_title),
                            trailing = {
                                Box(
                                    modifier = Modifier.pressClickable(
                                        onClickLabel = viewAllLabel,
                                        onClick = onOpenTodosTab,
                                    ),
                                ) {
                                    SectionBadge(text = viewAllLabel)
                                }
                            },
                        )
                    }
                    item(key = "record_todos_grid") {
                        RecordTileGrid(
                            items = pendingTodos.take(CenterPreviewCount),
                            columns = gridColumns,
                        ) { todo, tileModifier ->
                            TodoCard(
                                todo = todo,
                                nowMillis = now,
                                onToggle = { complete(todo) },
                                onEdit = { editingTodoId = todo.id },
                                modifier = tileModifier.heightIn(min = RecordTileMinHeight),
                            )
                        }
                    }
                }
                if (trendConfig.metrics.isNotEmpty()) {
                    item(key = "record_trends_header") {
                        LunoSectionTitle(stringResource(R.string.trend_list_title))
                    }
                    val metrics = trendRows
                        .sortedBy { it.second }
                        .map { it.first }
                    // 趋势是主内容：每张卡独立成卡、sparkline 保持全宽，不并入两列网格。
                    items(metrics, key = { "record-metric-${it.id}" }) { metric ->
                        TrendMetricCard(
                            metric = metric,
                            entries = trendConfig.entriesOf(metric.id),
                            recordedToday = recordedTodayByMetric[metric.id] == true,
                            today = today,
                            zone = zone,
                            shape = LargeShape,
                            onOpen = { onOpenMetric(metric.id) },
                            onRecord = { recordingMetricId = metric.id },
                        )
                    }
                }
            }
        }

        val undoAction = undo
        AnimatedVisibility(
            visible = undoAction != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = PageGutter, end = PageGutter, bottom = undoBarBottomInset),
            enter = fadeIn(tween(MotionSubtle)) + slideInVertically(tween(MotionSubtle)) { it / 2 },
            exit = fadeOut(tween(MotionSubtle)) + slideOutVertically(tween(MotionSubtle)) { it / 2 },
        ) {
            var shown by remember { mutableStateOf(undoAction) }
            LaunchedEffect(undoAction) {
                if (undoAction != null) shown = undoAction
            }
            shown?.let { action ->
                TodoUndoBar(
                    message = stringResource(
                        when (action.kind) {
                            CenterUndoKind.Complete -> R.string.todo_undo_complete
                        },
                        action.text,
                    ),
                    onUndo = {
                        action.onUndo()
                        undo = null
                    },
                )
            }
        }
    }

    pendingHabit?.let { action ->
        ConfirmDialog(
            title = stringResource(
                if (action.checked) R.string.habit_today_check_confirm_title else R.string.habit_today_uncheck_confirm_title,
            ),
            text = stringResource(
                if (action.checked) {
                    R.string.habit_today_check_confirm_text
                } else {
                    R.string.habit_today_uncheck_confirm_text
                },
                action.name,
                action.nextCount,
                action.target,
            ),
            confirmLabel = stringResource(
                if (action.checked) R.string.habit_today_check_confirm_action else R.string.habit_today_uncheck_confirm_action,
            ),
            destructive = !action.checked,
            onDismissRequest = { pendingHabit = null },
            onConfirm = {
                if (action.checked) {
                    scope.launch { HabitCenter.incrementHabit(action.habitId, today) }
                } else {
                    scope.launch { HabitCenter.setHabitCheck(action.habitId, today, false) }
                }
                pendingHabit = null
            },
        )
    }

    editingTodoId?.let { id ->
        TodoEditDialog(
            todoId = id,
            onDismiss = { editingTodoId = null },
        )
    }

    recordingMetric?.let { metric ->
        TrendRecordDialog(
            metric = metric,
            onDismiss = { recordingMetricId = null },
            onSave = { values, atMillis, note, recordedAt ->
                scope.launch {
                    val added = TrendCenter.addEntry(
                        metric.id,
                        trendEntry(atMillis, values, note = note, recordedAt = recordedAt),
                    )
                    if (!added) showToast(R.string.trend_record_full)
                    recordingMetricId = null
                }
            },
        )
    }
}

/** 今日摘要：三个环替代「X 个习惯待打卡 · Y 项待办 · Z/W 个指标未记录」。 */
@Composable
private fun RecordSummaryGauges(
    shape: Shape,
    habitDone: Int,
    habitTotal: Int,
    todoDone: Int,
    todoTotal: Int,
    todoOverdue: Int,
    metricDone: Int,
    metricTotal: Int,
) {
    val totalDone = habitDone + todoDone + metricDone
    val totalAll = habitTotal + todoTotal + metricTotal
    val percent = if (totalAll > 0) totalDone * 100 / totalAll else 0
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummaryHeader(percent = percent)
            SummaryRings(
                habitDone = habitDone,
                habitTotal = habitTotal,
                todoDone = todoDone,
                todoTotal = todoTotal,
                todoOverdue = todoOverdue,
                metricDone = metricDone,
                metricTotal = metricTotal,
            )
        }
    }
}

/** 统计卡头部：「今天 · 12月3日 周四」+ 总体完成度。 */
@Composable
private fun SummaryHeader(percent: Int) {
    val locale = LocalLocale.current.platformLocale
    val date = remember { LocalDate.now() }
    val weekday = remember(date, locale) { date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.record_summary_date, date.monthValue, date.dayOfMonth, weekday),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A：三个环。 */
@Composable
private fun SummaryRings(
    habitDone: Int,
    habitTotal: Int,
    todoDone: Int,
    todoTotal: Int,
    todoOverdue: Int,
    metricDone: Int,
    metricTotal: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var shown = 0
        if (habitTotal > 0) {
            GaugeTile(
                modifier = Modifier.weight(1f),
                progress = trendGaugeProgress(habitDone, habitTotal),
                label = stringResource(R.string.record_gauge_habits),
                value = "$habitDone/$habitTotal",
                color = MaterialTheme.colorScheme.primary,
            )
            shown++
        }
        if (todoTotal > 0) {
            if (shown > 0) SummaryDivider()
            GaugeTile(
                modifier = Modifier.weight(1f),
                progress = trendGaugeProgress(todoDone, todoTotal),
                label = stringResource(R.string.record_gauge_todos),
                value = "$todoDone/$todoTotal",
                color = MaterialTheme.colorScheme.tertiary,
                overdue = todoOverdue,
            )
            shown++
        }
        if (metricTotal > 0) {
            if (shown > 0) SummaryDivider()
            GaugeTile(
                modifier = Modifier.weight(1f),
                progress = trendGaugeProgress(metricDone, metricTotal),
                label = stringResource(R.string.record_gauge_metrics),
                value = "$metricDone/$metricTotal",
                color = MaterialTheme.colorScheme.secondary,
            )
            shown++
        }
    }
}

@Composable
private fun SummaryDivider() {
    Box(
        modifier =
        Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(40.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

/** 环形进度画布：底轨 + 彩色进度弧（圆头）；100% 时整圈填满。 */
@Composable
private fun ProgressRing(
    progress: Float,
    color: Color,
    stroke: Dp,
    modifier: Modifier = Modifier,
) {
    val track = trackSurfaceColor()
    Canvas(modifier = modifier.fillMaxSize()) {
        val sw = stroke.toPx()
        val radius = (size.minDimension - sw) / 2f
        drawCircle(color = track, radius = radius, style = Stroke(width = sw))
        val p = progress.coerceIn(0f, 1f)
        if (p > 0f) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(sw / 2f, sw / 2f),
                size = Size(size.width - sw, size.height - sw),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun GaugeTile(
    progress: Float,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    overdue: Int = 0,
) {
    val error = MaterialTheme.colorScheme.error
    val overdueText = if (overdue > 0) androidx.compose.ui.res.pluralStringResource(R.plurals.record_gauge_overdue_a11y, overdue, overdue) else null
    val description = stringResource(R.string.record_gauge_a11y, label, value) +
        (overdueText?.let { " · $it" } ?: "")
    val done = progress >= 1f
    val track = trackSurfaceColor()
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(56.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 5.dp.toPx()
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    color = if (done) color else track,
                    radius = radius,
                    style = Stroke(width = stroke),
                )
                if (!done && progress > 0f) {
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                if (overdue > 0) {
                    drawCircle(
                        color = error,
                        radius = 2.5.dp.toPx(),
                        center = Offset(size.width - 2.dp.toPx(), 2.dp.toPx()),
                    )
                }
            }
            Text(
                text = if (done) "✓" else value,
                style = MaterialTheme.typography.labelMedium,
                color = if (done) color else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * 趋势卡片：名称 + 主值 + 涨跌箭头 + 全宽 sparkline；派生字段只留图例点。
 * 今天未记录用空心点表示，不再写「今天未记录」。
 */
@Composable
private fun TrendMetricCard(
    metric: hunoia.luno.config.model.records.TrendMetric,
    entries: List<hunoia.luno.config.model.records.TrendEntry>,
    recordedToday: Boolean,
    today: Long,
    zone: ZoneId,
    shape: Shape,
    onOpen: () -> Unit,
    onRecord: () -> Unit,
) {
    val primary = metric.primaryField
    val samples = primary?.let { metric.samplesFor(entries, it) }.orEmpty()
    val stats = remember(metric, samples, today, zone) {
        primary?.let {
            trendFieldStats(
                samples = samples,
                target = it.target,
                direction = it.goalDirection,
                todayEpochDay = today,
                zone = zone,
            )
        }
    }
    val color = metric.colorSpec.toColor()
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val latest = stats?.latest
    val delta = stats?.deltaFromPrevious
    val direction = primary?.goalDirection ?: TrendGoalDirection.NEUTRAL
    val latestText = when {
        latest != null -> formatTrendValue(latest, metric.safeDecimals) + metric.unit
        entries.isEmpty() -> stringResource(R.string.trend_detail_no_entries)
        else -> "—"
    }
    val recordedLabel = stringResource(R.string.trend_today_recorded)
    val unrecordedLabel = stringResource(R.string.trend_not_recorded_today)
    val tertiary = MaterialTheme.colorScheme.tertiary
    val targetA11y = primary?.target?.let {
        stringResource(R.string.trend_card_target_a11y, formatTrendValue(it, metric.safeDecimals) + metric.unit)
    }.orEmpty()
    val sparklineDescription = stringResource(
        R.string.trend_card_chart_a11y,
        metric.name,
        latestText,
        targetA11y,
    )

    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClick = onOpen)
                .padding(horizontal = PageGutter, vertical = TrendCardVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(TrendCardSpacing),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(TrendCardDotSize)
                        .clip(CircleShape)
                        .background(color),
                )
                Spacer(Modifier.width(TrendCardDotGap))
                Text(
                    text = metric.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!recordedToday) {
                    Canvas(
                        modifier = Modifier
                            .size(TrendCardStatusDotSize)
                            .semantics { contentDescription = unrecordedLabel },
                    ) {
                        drawCircle(
                            color = tertiary,
                            radius = size.minDimension / 2f - TrendCardStatusStroke.toPx(),
                            style = Stroke(width = TrendCardStatusRingStroke.toPx()),
                        )
                    }
                    Spacer(Modifier.width(TrendCardInlineGap))
                } else {
                    Spacer(Modifier.width(TrendCardInlineGap))
                    Canvas(
                        modifier = Modifier
                            .size(TrendCardSmallDotSize)
                            .semantics { contentDescription = recordedLabel },
                    ) {
                        drawCircle(color = color, radius = size.minDimension / 2f)
                    }
                    Spacer(Modifier.width(TrendCardInlineGap))
                }
                PressIconButton(onClick = onRecord) {
                    Icon(
                        imageVector = LunoIcons.Add.vector,
                        contentDescription = stringResource(R.string.trend_record_add),
                        tint = color,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(TrendCardDotGap),
            ) {
                Text(
                    text = latestText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (delta != null) {
                    Text(
                        text = trendDeltaArrow(delta, metric.safeDecimals) + metric.unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = trendDeltaColor(delta, direction),
                    )
                }
            }
            if (samples.isNotEmpty()) {
                TrendSparkline(
                    samples = samples,
                    color = color,
                    target = primary?.target,
                    decimals = metric.safeDecimals,
                    unit = metric.unit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TrendSparklineHeight),
                    contentDescription = sparklineDescription,
                )
            }
            if (metric.fields.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TrendLegendGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    metric.fields.filter { it.id != primary?.id }.take(4).forEach { field ->
                        val index = metric.fields.indexOf(field)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TrendLegendDotGap),
                        ) {
                            Box(
                                Modifier
                                    .size(TrendCardSmallDotSize)
                                    .clip(CircleShape)
                                    .background(trendSeriesColor(color, index, metric.fields.size, dark)),
                            )
                            Text(
                                text = trendFieldLabel(metric, field, index),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
