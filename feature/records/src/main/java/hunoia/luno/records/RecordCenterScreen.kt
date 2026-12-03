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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.TrendGoalDirection
import hunoia.luno.config.model.epochDayOf
import hunoia.luno.config.model.samplesFor
import hunoia.luno.config.model.trendEntry
import hunoia.luno.config.model.trendFieldStats
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.HabitCenter
import hunoia.luno.records.domain.TodoCenter
import hunoia.luno.records.domain.TrendCenter
import hunoia.luno.records.habit.HabitTodayRow
import hunoia.luno.records.habit.PendingHabitCheck
import hunoia.luno.records.habit.groupHabitsToday
import hunoia.luno.records.habit.habitStatusText
import hunoia.luno.records.habit.toPendingCheck
import hunoia.luno.records.ledger.LedgerSummarySection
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
import hunoia.luno.ui.component.row.chunkedGroup
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

private const val CenterPreviewCount = 5
private const val CenterUndoMillis = 4_000L

private enum class CenterUndoKind { Complete }

private class CenterUndo(
    val text: String,
    val kind: CenterUndoKind,
    val onUndo: () -> Unit,
)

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
    onOpenLedger: () -> Unit = {},
    onQuickAddLedger: () -> Unit = onOpenLedger,
    modifier: Modifier = Modifier,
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

    fun complete(todo: hunoia.luno.config.model.TodoItem) {
        scope.launch {
            TodoCenter.toggleTodo(todo.id, true)
            undo = CenterUndo(text = todo.text, kind = CenterUndoKind.Complete) {
                scope.launch { TodoCenter.toggleTodo(todo.id, false) }
            }
        }
    }

    val recordingMetric = recordingMetricId?.let { trendConfig.metricById(it) }
    val hasAny = habitTotal > 0 || pendingTodos.isNotEmpty() || trendConfig.metrics.isNotEmpty()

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
                // 记账聚合卡：本月支出/结余一行摘要 + 快记入口；完整流水在记账 tab。
                item(key = "record_ledger") {
                    LedgerSummarySection(
                        onOpen = onOpenLedger,
                        onQuickAdd = onQuickAddLedger,
                    )
                }
                if (habitCount > 0) {
                    item(key = "record_habits") {
                        group(title = stringResource(R.string.habit_list_title)) {
                            habitGroups.due.take(CenterPreviewCount).forEach { row ->
                                item(key = "habit-${row.habitId}") { shape ->
                                    HabitTodayRow(
                                        row = row,
                                        subtitle = habitStatusText(row),
                                        shape = shape,
                                        onOpen = { onOpenHabit(row.habitId) },
                                        onCheck = {
                                            if (row.target == 1 && !row.checkedToday) {
                                                scope.launch { HabitCenter.incrementHabit(row.habitId, today) }
                                            } else {
                                                pendingHabit = row.toPendingCheck()
                                            }
                                        },
                                    )
                                }
                            }
                            // 习惯不再占一级 tab：整条入口恒在，回滑 / 全部完成时也能进完整列表。
                            item(key = "habit-more") { shape ->
                                LunoGroupItem(shape = shape) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = PageGutter, vertical = CardInnerSpacing),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        PressTextButton(onClick = onOpenHabitList) {
                                            Text(
                                                stringResource(
                                                    R.string.record_center_view_all,
                                                    habitCount,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (pendingTodos.isNotEmpty()) {
                    item(key = "record_todos_header") {
                        LunoSectionTitle(stringResource(R.string.todo_list_title))
                    }
                    items(pendingTodos.take(CenterPreviewCount), key = { "todo-${it.id}" }) { todo ->
                        TodoCard(
                            todo = todo,
                            nowMillis = now,
                            onToggle = { complete(todo) },
                            onEdit = { editingTodoId = todo.id },
                        )
                    }
                    if (pendingTodos.size > CenterPreviewCount) {
                        item(key = "record_todos_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageGutter, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                PressTextButton(onClick = onOpenTodosTab) {
                                    Text(stringResource(R.string.record_center_view_all, pendingTodos.size))
                                }
                            }
                        }
                    }
                }
                if (trendConfig.metrics.isNotEmpty()) {
                    item(key = "record_trends_header") {
                        LunoSectionTitle(stringResource(R.string.trend_list_title))
                    }
                    val categories = trendConfig.metrics
                        .map { it.category.trim() }
                        .distinct()
                    categories.forEach { category ->
                        val metrics = trendRows
                            .filter { it.first.category.trim() == category }
                            .sortedBy { it.second }
                            .map { it.first }
                        if (metrics.isEmpty()) return@forEach
                        chunkedGroup(
                            items = metrics,
                            keyPrefix = "record-metric-${category.ifBlank { "_" }}",
                            title = {
                                category.ifBlank { stringResource(R.string.trend_category_uncategorized) }
                            },
                        ) { shape, _, metric ->
                            TrendMetricCard(
                                metric = metric,
                                entries = trendConfig.entriesOf(metric.id),
                                recordedToday = recordedTodayByMetric[metric.id] == true,
                                today = today,
                                zone = zone,
                                shape = shape,
                                onOpen = { onOpenMetric(metric.id) },
                                onRecord = { recordingMetricId = metric.id },
                            )
                        }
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
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PageGutter, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (habitTotal > 0) {
                GaugeTile(
                    modifier = Modifier.weight(1f),
                    progress = trendGaugeProgress(habitDone, habitTotal),
                    label = stringResource(R.string.record_gauge_habits),
                    value = "$habitDone/$habitTotal",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (todoTotal > 0) {
                GaugeTile(
                    modifier = Modifier.weight(1f),
                    progress = trendGaugeProgress(todoDone, todoTotal),
                    label = stringResource(R.string.record_gauge_todos),
                    value = "$todoDone/$todoTotal",
                    color = MaterialTheme.colorScheme.tertiary,
                    overdue = todoOverdue,
                )
            }
            if (metricTotal > 0) {
                GaugeTile(
                    modifier = Modifier.weight(1f),
                    progress = trendGaugeProgress(metricDone, metricTotal),
                    label = stringResource(R.string.record_gauge_metrics),
                    value = "$metricDone/$metricTotal",
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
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
    val track = trackSurfaceColor()
    val error = MaterialTheme.colorScheme.error
    val overdueText = if (overdue > 0) stringResource(R.string.record_gauge_overdue_a11y, overdue) else null
    val description = stringResource(R.string.record_gauge_a11y, label, value) +
        (overdueText?.let { " · $it" } ?: "")
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 4.dp.toPx()
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    color = track,
                    radius = radius,
                    style = Stroke(width = stroke),
                )
                if (progress > 0f) {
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
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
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
    metric: hunoia.luno.config.model.TrendMetric,
    entries: List<hunoia.luno.config.model.TrendEntry>,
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
                .padding(horizontal = PageGutter, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Spacer(Modifier.width(6.dp))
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
                            .size(10.dp)
                            .semantics { contentDescription = unrecordedLabel },
                    ) {
                        drawCircle(
                            color = tertiary,
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                } else {
                    Spacer(Modifier.width(4.dp))
                    Canvas(
                        modifier = Modifier
                            .size(6.dp)
                            .semantics { contentDescription = recordedLabel },
                    ) {
                        drawCircle(color = color, radius = size.minDimension / 2f)
                    }
                    Spacer(Modifier.width(4.dp))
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                        .height(84.dp),
                    contentDescription = sparklineDescription,
                )
            }
            if (metric.fields.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    metric.fields.filter { it.id != primary?.id }.take(4).forEach { field ->
                        val index = metric.fields.indexOf(field)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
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
