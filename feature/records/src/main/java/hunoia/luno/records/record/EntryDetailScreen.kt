package hunoia.luno.records.record

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.hapticTick
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryFrequencyKind
import hunoia.luno.config.model.records.EntryMaxNoteLength
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.HabitScoreLevel
import hunoia.luno.config.model.records.HabitStats
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.formatValue
import hunoia.luno.config.model.records.habitDayState
import hunoia.luno.config.model.records.habitScoreLevel
import hunoia.luno.config.model.records.hasCalendarSemantics
import hunoia.luno.config.model.records.scoreDropIfMissed
import hunoia.luno.config.model.records.scoreHistoryOf
import hunoia.luno.config.model.records.scoreOf
import hunoia.luno.config.model.records.statsOf
import hunoia.luno.records.R
import hunoia.luno.records.RecordStatTileMinHeight
import hunoia.luno.records.RecordTileGrid
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.domain.EntryDayStateTarget
import hunoia.luno.records.habit.HabitDayMarkIcon
import hunoia.luno.records.habit.HabitDayPalette
import hunoia.luno.records.habit.HabitDayVisual
import hunoia.luno.records.habit.HabitHeatmapGrid
import hunoia.luno.records.habit.HabitProgressArc
import hunoia.luno.records.habit.borderColor
import hunoia.luno.records.habit.fillColor
import hunoia.luno.records.habit.habitDayPalette
import hunoia.luno.records.habit.habitHeatmapGeometryFillWidth
import hunoia.luno.records.habit.markTint
import hunoia.luno.records.habit.visual
import hunoia.luno.records.trend.trendDayTitle
import hunoia.luno.records.trend.trendTimeText
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoPageColumnScope
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.HabitCalendarCellGap
import hunoia.luno.ui.theme.HabitCalendarHeaderGap
import hunoia.luno.ui.theme.HabitCalendarPaddingVertical
import hunoia.luno.ui.theme.HabitDayCellMinHeight
import hunoia.luno.ui.theme.HabitDayCellPaddingVertical
import hunoia.luno.ui.theme.HabitDayCheckIconSize
import hunoia.luno.ui.theme.HabitDayDotSize
import hunoia.luno.ui.theme.HabitDayDotStroke
import hunoia.luno.ui.theme.HabitDayTextAlpha
import hunoia.luno.ui.theme.HabitDayTextDotGap
import hunoia.luno.ui.theme.HabitWeekdayAlpha
import hunoia.luno.ui.theme.HairlineBorderWidth
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.toColor
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * 记录项详情页：按**记录语义**分派三套 IA（不是按 `EntryForm` 四套各写一套）。
 *
 * - 打卡（`CHECK`）：完成型 —— 强度分 / 连击 / 完成率 / 星期分布 / 热力图 / 补卡日历。
 * - 计数（`COUNT`）：数量型 —— 今日值 + 曲线 + 范围条 + 记录表（见 `EntryQuantityDetail.kt`）。
 *   步进录入与直接录入共用这一套，只是「怎么记」不同。
 * - 随记（`NOTE`）：文本型 —— 时间轴 + 标签过滤 + 笔记互转（见 `EntryNoteDetail.kt`）。
 *
 * 三套页面的主操作都走底部动作栏（编辑 + 记一笔），顶栏不再各挂一套图标。
 */
@Composable
fun EntryDetailScreen(
    entryId: String,
    onBack: () -> Unit,
    onEdit: (entryId: String) -> Unit,
    onOpenCompare: (() -> Unit)? = null,
    openRecord: Boolean = false,
) {
    val config by EntryCenter.config.collectAsStateWithLifecycle(initialValue = EntryCenter.latestConfig())
    val entry: Entry? = config.entryById(entryId)

    if (entry == null) {
        LunoPage(
            title = stringResource(R.string.entry_list_title),
            onBack = onBack,
        ) {
            column { block { EmptyStateText(stringResource(R.string.entry_missing)) } }
        }
        return
    }

    when (entry.form) {
        EntryForm.NOTE -> EntryNoteDetailScreen(entry = entry, config = config, onBack = onBack, onEdit = onEdit, openRecord = openRecord)

        EntryForm.COUNT -> EntryQuantityDetail(
            entry = entry,
            config = config,
            onBack = onBack,
            onEdit = onEdit,
            onOpenCompare = onOpenCompare,
            openRecord = openRecord,
        )

        EntryForm.CHECK -> CompleteDetailScreen(
            entry = entry,
            config = config,
            onBack = onBack,
            onEdit = onEdit,
            openRecord = openRecord,
        )
    }
}

/**
 * 完成型详情（打卡）：统计 + 补卡网格 + 热力图。
 *
 * 动作栏统一为「编辑 + 记一笔」；「记一笔」= 今天补一次完成（与列表 / 中心页同一写入路径）。
 */
@Composable
private fun CompleteDetailScreen(
    entry: Entry,
    config: EntryConfig,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    openRecord: Boolean,
) {
    val today = rememberTodayEpochDay()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val ledger = remember(config, entry) { config.dayLedger(entry) }
    var pendingDay by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    // 「记一笔」与外部拉起的快速记录（面板 / 部件 / 通知）走同一条写入路径。
    var checkTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(openRecord) {
        if (openRecord) checkTrigger++
    }
    LaunchedEffect(checkTrigger) {
        if (checkTrigger > 0) {
            view.hapticTick()
            val ok = EntryCenter.record(entry.id)
            if (!ok) showToast(R.string.trend_record_full)
        }
    }

    LunoPage(
        title = entry.name,
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { onEdit(entry.id) },
                    icon = LunoIcons.Edit,
                    contentDescription = stringResource(R.string.entry_edit_title),
                )
                if (!entry.archived) {
                    LunoActionBarItem(
                        onClick = { checkTrigger++ },
                        icon = LunoIcons.Add,
                        contentDescription = stringResource(R.string.entry_today_check_confirm_action),
                        contentColor = entry.colorSpec.toColor(),
                    )
                }
            }
        },
        dialogs = {
            pendingDay?.let { (day, targetChecked) ->
                val date = LocalDate.ofEpochDay(day)
                val dayEvents = config.eventsOfDay(entry.id, day)
                val skipped = day in ledger.skips
                CheckDayDialog(
                    month = date.monthValue,
                    dayOfMonth = date.dayOfMonth,
                    checked = targetChecked,
                    skipped = skipped,
                    initialNote =
                    dayEvents.lastOrNull { it.text == null && it.value != null }?.note.orEmpty(),
                    onDismiss = { pendingDay = null },
                    onSetChecked = { note ->
                        scope.launch {
                            EntryCenter.setDayState(
                                entry.id,
                                day,
                                EntryDayStateTarget.CHECKED,
                                note = note.trim().ifBlank { null },
                            )
                        }
                        pendingDay = null
                    },
                    onClear = {
                        scope.launch { EntryCenter.setDayState(entry.id, day, EntryDayStateTarget.CLEARED) }
                        pendingDay = null
                    },
                    onSkip = {
                        scope.launch { EntryCenter.setDayState(entry.id, day, EntryDayStateTarget.SKIPPED) }
                        pendingDay = null
                    },
                )
            }
        },
    ) {
        column {
            if (entry.hasCalendarSemantics) {
                block {
                    Column(verticalArrangement = Arrangement.spacedBy(ListSpacing)) {
                        HabitDetailContent(
                            entry = entry,
                            config = config,
                            today = today,
                            onDayClick = { day, checked -> if (!entry.archived) pendingDay = day to checked },
                        )
                    }
                }
            } else {
                EntryLogOnlyDetailContent(
                    entry = entry,
                    config = config,
                    today = today,
                )
            }
        }
    }
}

/**
 * 只记录型（如步进关闭目标）：不展示完成率 / 强度 / 热力图等日历语义，
 * 只按天列出已记录事件，避免出现满是 0 的统计与写了 0 事件的补卡日历。
 */
@Composable
private fun LunoPageColumnScope.EntryLogOnlyDetailContent(
    entry: Entry,
    config: EntryConfig,
    today: Long,
) {
    val zone = remember { ZoneId.systemDefault() }
    val events = remember(config, entry.id) {
        config.eventsOf(entry.id).filter { it.text == null && it.value != null }
    }
    if (events.isEmpty()) {
        block { EmptyStateText(stringResource(R.string.trend_detail_no_entries)) }
        return
    }
    block { LunoSectionTitle(stringResource(R.string.trend_detail_records)) }
    val todayDate = remember(today) { LocalDate.ofEpochDay(today) }
    events.groupBy { it.day }.entries.sortedByDescending { it.key }.forEach { (day, dayEvents) ->
        block { LunoSectionTitle(trendDayTitle(LocalDate.ofEpochDay(day), todayDate)) }
        block {
            group {
                dayEvents.asReversed().forEach { ev ->
                    item(key = ev.id) { shape ->
                        LunoGroupItem(shape = shape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = trendTimeText(ev.ts, zone),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = entry.formatValue(ev.value ?: 0.0),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateText(message: String) {
    hunoia.luno.ui.component.feedback.EmptyState(message = message)
}

/** 某天的打卡弹窗：查看 / 编辑备注；未打卡 = 补卡（+备注），已打卡 = 保存备注 / 撤销打卡。 */
@Composable
private fun CheckDayDialog(
    month: Int,
    dayOfMonth: Int,
    checked: Boolean,
    skipped: Boolean,
    initialNote: String,
    onDismiss: () -> Unit,
    onSetChecked: (String) -> Unit,
    onClear: () -> Unit,
    onSkip: () -> Unit,
) {
    var note by remember(month, dayOfMonth, checked) { mutableStateOf(initialNote) }
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.entry_check_day_title, month, dayOfMonth),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LunoDialogField(
            value = note,
            onValueChange = { note = it.take(EntryMaxNoteLength) },
            label = stringResource(R.string.entry_check_note),
            placeholder = stringResource(R.string.entry_check_note_hint),
            singleLine = false,
            minLines = 2,
        )
        if (checked) {
            PressTextButton(
                onClick = {
                    onClear()
                    dismiss()
                },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text(
                    text = stringResource(R.string.entry_check_uncheck),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            PressTextButton(
                onClick = {
                    onSkip()
                    dismiss()
                },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text(
                    text = stringResource(R.string.entry_check_skip),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            // 跳过日 / 待打卡日：可直接改为打卡，或取消跳过 / 标为跳过。
            PressTextButton(
                onClick = {
                    if (skipped) onClear() else onSkip()
                    dismiss()
                },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text(
                    text = stringResource(
                        if (skipped) R.string.entry_check_unskip else R.string.entry_check_skip,
                    ),
                    color = if (skipped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = {
                onSetChecked(note)
                dismiss()
            },
            confirmLabel = stringResource(
                when {
                    checked -> R.string.trend_save
                    skipped -> R.string.entry_check_check_in
                    else -> R.string.habit_check_confirm_action
                },
            ),
        )
    }
}

/** 打卡 / 步进 / 目标详情：统计 + 补卡网格 + 热力图。 */
@Composable
private fun HabitDetailContent(
    entry: Entry,
    config: EntryConfig,
    today: Long,
    onDayClick: (day: Long, targetChecked: Boolean) -> Unit,
) {
    val color = entry.colorSpec.toColor()
    val stats = remember(config, entry, today) { config.statsOf(entry, today) }
    val score = remember(config, entry, today) { config.scoreOf(entry, today) }
    val scoreHistory = remember(config, entry, today) { config.scoreHistoryOf(entry, today) }
    val scoreDrop = remember(config, entry, today) { config.scoreDropIfMissed(entry, today) }
    val last30 = remember(config, entry, today) {
        config.statsOf(entry, today, windowDays = 30).completionRate
    }
    val prev30 = remember(config, entry, today) {
        config.statsOf(entry, today - 30, windowDays = 30).completionRate
    }
    val ledger = remember(config, entry) { config.dayLedger(entry) }
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget

    LunoSectionTitle(stringResource(R.string.habit_stats_title))
    if (entry.hasCalendarSemantics) {
        EntryScoreCard(score = score, dropIfMissed = scoreDrop, history = scoreHistory, color = color)
    }
    EntryStatsOverview(
        stats = stats,
        weekly = entry.frequencyKind == EntryFrequencyKind.WEEKLY,
        modifier = Modifier.fillMaxWidth(),
    )
    if (last30 != null && prev30 != null) {
        EntryRateChange(current = last30, previous = prev30)
    }
    EntryWeekdayDistribution(counts = stats.weekdayCounts, bestWeekday = stats.bestWeekday, color = color)
    group(title = stringResource(R.string.habit_heatmap)) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = HabitCalendarPaddingVertical),
                    contentAlignment = Alignment.Center,
                ) {
                    val description = stringResource(R.string.habit_heatmap_desc)
                    HabitHeatmapGrid(
                        geometry = habitHeatmapGeometryFillWidth(maxWidth),
                        today = today,
                        checks = ledger.checks,
                        counts = ledger.counts,
                        target = target,
                        habitColor = color,
                        baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        modifier = Modifier.semantics { contentDescription = description },
                    )
                }
            }
        }
    }
    EntryRecentGrid(
        entry = entry,
        config = config,
        today = today,
        onDayClick = onDayClick,
    )
}

private data class EntryStatItem(val label: String, val value: String)

@Composable
private fun EntryStatsOverview(
    stats: HabitStats,
    modifier: Modifier = Modifier,
    weekly: Boolean = false,
) {
    val percent = stats.completionRate?.let { "${(it * 100).roundToInt()}%" }
        ?: stringResource(R.string.habit_stat_empty_value)
    val streakPlural = if (weekly) R.plurals.habit_stat_weeks else R.plurals.habit_stat_days
    val items = listOf(
        EntryStatItem(
            label = stringResource(R.string.habit_stat_current_streak),
            value = pluralStringResource(streakPlural, stats.currentStreak.toInt(), stats.currentStreak),
        ),
        EntryStatItem(
            label = stringResource(R.string.habit_stat_longest_streak),
            value = pluralStringResource(streakPlural, stats.longestStreak.toInt(), stats.longestStreak),
        ),
        EntryStatItem(
            label = stringResource(R.string.habit_stat_completion),
            value = percent,
        ),
        EntryStatItem(
            label = stringResource(R.string.habit_stat_checks),
            value = pluralStringResource(R.plurals.habit_stat_times, stats.checkCount, stats.checkCount),
        ),
    )
    RecordTileGrid(
        items = items,
        columns = 2,
        modifier = modifier,
    ) { item, tileModifier ->
        EntryStatTile(item = item, modifier = tileModifier.heightIn(min = RecordStatTileMinHeight))
    }
}

@Composable
private fun EntryStatTile(
    item: EntryStatItem,
    modifier: Modifier = Modifier,
) {
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = RowLeadingGap, vertical = ListItemVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
        ) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 星期分布：一~日 7 根柱，打卡次数按最大值归一化；最高的一天用记录项色实心，其余半透明。
 * 图形不是唯一载体：整块带一句包含全部次数与星期名的 contentDescription。
 */
@Composable
private fun EntryWeekdayDistribution(
    counts: List<Int>,
    bestWeekday: Int?,
    color: Color,
) {
    val weekdays = stringArrayResource(R.array.habit_weekdays)
    val description = weekdays.mapIndexed { index, weekday ->
        stringResource(R.string.habit_weekday_bar_desc, weekday, counts.getOrElse(index) { 0 })
    }.joinToString("；")
    val max = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    val maxBarHeight = RowIconBadgeSize
    group(title = stringResource(R.string.habit_weekday_distribution)) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = HabitCalendarPaddingVertical)
                        .semantics(mergeDescendants = true) { contentDescription = description },
                    horizontalArrangement = Arrangement.spacedBy(HabitCalendarCellGap),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    weekdays.forEachIndexed { index, weekday ->
                        val count = counts.getOrElse(index) { 0 }
                        val best = count > 0 && index == bestWeekday
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
                        ) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (best) color else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(maxBarHeight),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height((maxBarHeight * (count.toFloat() / max)).coerceAtLeast(SegmentedGap))
                                        .clip(SmallShape)
                                        .background(if (best) color else color.copy(alpha = 0.35f)),
                                )
                            }
                            Text(
                                text = weekday,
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

/**
 * 近 30 天补 / 改打卡：标准日历网格（星期头固定一~日，today 落真实星期列、前导空格对齐首日）。
 */
@Composable
private fun EntryRecentGrid(
    entry: Entry,
    config: EntryConfig,
    today: Long,
    onDayClick: (day: Long, targetChecked: Boolean) -> Unit,
) {
    val color = entry.colorSpec.toColor()
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    val palette = habitDayPalette(primary = color, neutral = outline)
    val ledger = remember(config, entry) { config.dayLedger(entry) }
    val target = if (entry.target == EntryTarget.DONE) 1.0 else entry.safeDailyTarget
    val weekdays = stringArrayResource(R.array.habit_weekdays)
    // 标准日历：today 在真实星期列（一=0…日=6）；窗口 today-29..today，
    // 前导空格按首日对齐（周一 today 需要 6 行，其余 5 行）。
    val todayDow = LocalDate.ofEpochDay(today).dayOfWeek.value - 1
    val todayPos = ((todayDow - 29) % 7 + 7) % 7 + 29
    val gridRows = todayPos / 7 + 1
    group(title = stringResource(R.string.habit_recent_checks)) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = HabitCalendarPaddingVertical),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = HabitCalendarHeaderGap),
                        horizontalArrangement = Arrangement.spacedBy(HabitCalendarCellGap),
                    ) {
                        weekdays.forEach { label ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = outline.copy(alpha = HabitWeekdayAlpha),
                            )
                        }
                    }
                    for (row in 0 until gridRows) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = HabitCalendarCellGap),
                            horizontalArrangement = Arrangement.spacedBy(HabitCalendarCellGap),
                        ) {
                            for (col in 0 until 7) {
                                val pos = row * 7 + col
                                if (pos > todayPos || pos < 0) {
                                    Spacer(
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = HabitDayCellMinHeight),
                                    )
                                } else {
                                    val dayOffset = todayPos - pos
                                    val day = today - dayOffset
                                    val state = habitDayState(
                                        ledger.checks,
                                        day,
                                        entry.interval,
                                        today,
                                        entry.frequencyKind,
                                        entry.timesPerWeek,
                                        entry.weekdays,
                                        ledger.skips,
                                    )
                                    val userSkipped = day in ledger.skips
                                    val count = ledger.countOf(day, target)
                                    DayDotCell(
                                        month = LocalDate.ofEpochDay(day).monthValue,
                                        day = LocalDate.ofEpochDay(day).dayOfMonth,
                                        visual = state.visual(),
                                        stateLabel = stateLabel(state),
                                        isToday = dayOffset == 0,
                                        palette = palette,
                                        count = count,
                                        target = target,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (state != HabitDayState.SKIPPED || userSkipped) {
                                                onDayClick(day, state == HabitDayState.CHECKED)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun stateLabel(state: HabitDayState): String = stringResource(
    when (state) {
        HabitDayState.CHECKED -> R.string.habit_day_checked
        HabitDayState.DUE -> R.string.habit_day_due
        HabitDayState.SKIPPED -> R.string.habit_day_skipped
        HabitDayState.OVERDUE -> R.string.habit_day_overdue
        HabitDayState.INACTIVE -> R.string.habit_day_inactive
    },
)

/**
 * 日历格子：视觉语义由 [HabitDayVisual] 统一派生，与面板部件的四态口径一致
 * （跳过日 = 半透明主色 + 横杠）。多次习惯在圆点内画进度弧；点击只发事件，
 * 写盘在确认弹层之后。
 */
@Composable
private fun DayDotCell(
    month: Int,
    day: Int,
    visual: HabitDayVisual,
    stateLabel: String,
    isToday: Boolean,
    palette: HabitDayPalette,
    count: Double,
    target: Double,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cellDesc = stringResource(R.string.habit_day_cell_desc, month, day, stateLabel)
    Column(
        modifier = modifier
            .heightIn(min = HabitDayCellMinHeight)
            .clip(SmallShape)
            .then(
                if (isToday) {
                    Modifier.border(HabitDayDotStroke, palette.primary, SmallShape)
                } else {
                    Modifier
                },
            )
            .pressClickable(onClick = onClick)
            .semantics { contentDescription = cellDesc }
            .padding(vertical = HabitDayCellPaddingVertical),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = day.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = if (isToday) palette.primary else palette.neutral.copy(alpha = HabitDayTextAlpha),
        )
        Spacer(Modifier.height(HabitDayTextDotGap))
        Box(
            modifier = Modifier
                .size(HabitDayDotSize)
                .clip(CircleShape)
                .background(visual.fillColor(palette))
                .border(HabitDayDotStroke, visual.borderColor(palette), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            HabitDayMarkIcon(
                mark = visual.mark,
                color = visual.markTint(palette),
                modifier = Modifier.size(HabitDayCheckIconSize),
            )
            // 多次习惯的部分完成：与面板点阵 / 桌面部件同一套进度弧语义。
            if (target > 1.0 && count > 0.0 && count < target) {
                HabitProgressArc(
                    progress = (count / target).toFloat(),
                    color = palette.primary,
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = CanvasStrokeWidth,
                )
            }
        }
    }
}

/** 评分曲线高度：卡片内一眼能看出走势，不抢占统计卡的位置。 */
private val EntryScoreChartHeight = 56.dp

/**
 * 习惯强度卡：当前分 + 分档 + 「再漏一天掉多少」+ 近 90 天曲线。
 *
 * 图形不是唯一载体：整块带百分比与窗口的 contentDescription（ui-guidelines §4.1.1）。
 */
@Composable
private fun EntryScoreCard(
    score: Double,
    dropIfMissed: Double,
    history: List<Pair<Long, Double>>,
    color: Color,
) {
    val percent = (score * 100).roundToInt().coerceIn(0, 100)
    val a11y = stringResource(R.string.habit_score_a11y, percent)
    group(title = stringResource(R.string.habit_score)) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = HabitCalendarPaddingVertical)
                        .semantics(mergeDescendants = true) { contentDescription = a11y },
                    verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SegmentedGap),
                    ) {
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.titleLarge,
                            color = color,
                        )
                        Text(
                            text = scoreLevelLabel(hunoia.luno.config.model.records.habitScoreLevel(score)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (dropIfMissed > 0.005) {
                            Text(
                                text = stringResource(R.string.habit_score_drop, (dropIfMissed * 100).roundToInt()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    EntryScoreChart(
                        history = history,
                        color = color,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(EntryScoreChartHeight),
                    )
                }
            }
        }
    }
}

@Composable
private fun scoreLevelLabel(level: HabitScoreLevel): String = stringResource(
    when (level) {
        HabitScoreLevel.Starting -> R.string.habit_score_level_starting
        HabitScoreLevel.Building -> R.string.habit_score_level_building
        HabitScoreLevel.Stable -> R.string.habit_score_level_stable
        HabitScoreLevel.Solid -> R.string.habit_score_level_solid
        HabitScoreLevel.Automatic -> R.string.habit_score_level_automatic
    },
)

@Composable
private fun EntryScoreChart(
    history: List<Pair<Long, Double>>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val baseline = trackSurfaceColor()
    Canvas(modifier = modifier) {
        if (history.size < 2) return@Canvas
        val maxScore = 1f
        val stepX = size.width / (history.size - 1).toFloat()
        val points = history.mapIndexed { index, (_, value) ->
            Offset(
                x = index * stepX,
                y = size.height * (1f - (value.toFloat() / maxScore).coerceIn(0f, 1f)),
            )
        }
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        // 零线：一眼看出当前分与 0 / 1 的位置。
        drawLine(
            color = baseline,
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = HairlineBorderWidth.toPx(),
        )
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = CanvasStrokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 近 30 天 vs 前 30 天完成率：涨跌同时有文字方向，不只靠颜色。 */
@Composable
private fun EntryRateChange(current: Float, previous: Float) {
    val delta = ((current - previous) * 100).roundToInt()
    val text = when {
        delta > 0 -> pluralStringResource(R.plurals.habit_rate_up, delta, delta)
        delta < 0 -> pluralStringResource(R.plurals.habit_rate_down, -delta, -delta)
        else -> stringResource(R.string.habit_rate_same)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (delta >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = PageGutter),
    )
}
