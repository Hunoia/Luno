package hunoia.luno.records

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import hunoia.luno.records.habit.HabitTodayRow
import hunoia.luno.records.habit.PendingHabitCheck
import hunoia.luno.records.habit.groupHabitsToday
import hunoia.luno.records.habit.habitStatusText
import hunoia.luno.records.habit.toPendingCheck
import hunoia.luno.records.ledger.LedgerSummarySection
import hunoia.luno.records.note.NotesSummarySection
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
import hunoia.luno.ui.component.row.chunkedGroup
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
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
    // 统计卡样式：点击卡片在 A/B/C 三套之间轮换（saveable：转屏 / 进程重建保留）。
    var summaryStyle by rememberSaveable { mutableIntStateOf(0) }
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
                                    style = summaryStyle,
                                    onCycle = { summaryStyle = (summaryStyle + 1) % 3 },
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
                // 笔记聚合卡：条数 + 最近更新；完整列表与编辑在笔记 tab。
                item(key = "record_notes") {
                    NotesSummarySection(onOpen = onOpenNotes)
                }
                if (habitCount > 0) {
                    item(key = "record_habits") {
                        // 习惯不再占一级 tab：整页入口恒在（回滑 / 全部完成时也能进完整列表）。
                        // 这次把底部「查看全部」整行改为组标题右侧的小徽标，省一行高度。
                        group(
                            title = stringResource(R.string.habit_list_title),
                            titleTrailing = {
                                Box(
                                    modifier = Modifier.pressClickable(
                                        onClickLabel = stringResource(R.string.record_center_view_all_badge, habitCount),
                                        onClick = onOpenHabitList,
                                    ),
                                ) {
                                    SectionBadge(text = stringResource(R.string.record_center_view_all_badge, habitCount))
                                }
                            },
                        ) {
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
                    val metrics = trendRows
                        .sortedBy { it.second }
                        .map { it.first }
                    chunkedGroup(
                        items = metrics,
                        keyPrefix = "record-metric",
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
    style: Int,
    onCycle: () -> Unit,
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
            modifier =
            Modifier
                .fillMaxWidth()
                .pressClickable(
                    onClickLabel = stringResource(R.string.record_summary_switch_a11y),
                    onClick = onCycle,
                )
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummaryHeader(percent = percent, showPercent = style != 2)
            // 切换 A/B/C 时淡入淡出，不再硬切；高度变化由 AnimatedContent 自带 size 过渡。
            AnimatedContent(
                targetState = style,
                transitionSpec = {
                    fadeIn(tween(MotionSubtle)) togetherWith fadeOut(tween(MotionSubtle))
                },
                label = "summaryStyle",
            ) { s ->
                when (s) {
                    1 ->
                        SummaryBars(
                            habitDone = habitDone,
                            habitTotal = habitTotal,
                            todoDone = todoDone,
                            todoTotal = todoTotal,
                            todoOverdue = todoOverdue,
                            metricDone = metricDone,
                            metricTotal = metricTotal,
                        )

                    2 ->
                        SummaryHero(
                            percent = percent,
                            habitDone = habitDone,
                            habitTotal = habitTotal,
                            todoDone = todoDone,
                            todoTotal = todoTotal,
                        )

                    else ->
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
    }
}

/** 统计卡头部：「今天 · 12月3日 周四」+ 总体完成度（C 版把百分比放进大环，不再重复）。 */
@Composable
private fun SummaryHeader(
    percent: Int,
    showPercent: Boolean,
) {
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
        if (showPercent) {
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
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

/** B：三行「标签 + 细进度条 + 完成/总数」。 */
@Composable
private fun SummaryBars(
    habitDone: Int,
    habitTotal: Int,
    todoDone: Int,
    todoTotal: Int,
    todoOverdue: Int,
    metricDone: Int,
    metricTotal: Int,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (habitTotal > 0) {
            SummaryBarRow(stringResource(R.string.record_gauge_habits), habitDone, habitTotal, MaterialTheme.colorScheme.primary, 0)
        }
        if (todoTotal > 0) {
            SummaryBarRow(stringResource(R.string.record_gauge_todos), todoDone, todoTotal, MaterialTheme.colorScheme.tertiary, todoOverdue)
        }
        if (metricTotal > 0) {
            SummaryBarRow(stringResource(R.string.record_gauge_metrics), metricDone, metricTotal, MaterialTheme.colorScheme.secondary, 0)
        }
    }
}

@Composable
private fun SummaryBarRow(
    label: String,
    done: Int,
    total: Int,
    color: Color,
    overdue: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 36.dp),
            maxLines = 1,
        )
        Box(
            modifier =
            Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(trackSurfaceColor()),
        ) {
            Box(
                modifier =
                Modifier
                    .fillMaxWidth(trendGaugeProgress(done, total))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
        if (overdue > 0) {
            Text(
                text = "$overdue",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onError,
                modifier =
                Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                maxLines = 1,
            )
        }
        Text(
            text = "$done/$total",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** C：一个大环看总体完成度 + 两行小指标。 */
@Composable
private fun SummaryHero(
    percent: Int,
    habitDone: Int,
    habitTotal: Int,
    todoDone: Int,
    todoTotal: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            ProgressRing(progress = percent / 100f, color = MaterialTheme.colorScheme.primary, stroke = 8.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (percent >= 100) {
                    Text(
                        text = "✓",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Text(text = "$percent%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    text = stringResource(R.string.record_summary_overall),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (todoTotal > 0) {
                SummaryMiniRow(stringResource(R.string.record_gauge_todos), todoDone, todoTotal, MaterialTheme.colorScheme.tertiary)
            }
            if (habitTotal > 0) {
                SummaryMiniRow(stringResource(R.string.record_gauge_habits), habitDone, habitTotal, MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun SummaryMiniRow(
    label: String,
    done: Int,
    total: Int,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            ProgressRing(progress = trendGaugeProgress(done, total), color = color, stroke = 3.5.dp)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Text(text = "$done/$total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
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
