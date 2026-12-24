package hunoia.luno.gridpanel.internal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntrySample
import hunoia.luno.config.model.records.EntryWidgetParams
import hunoia.luno.config.model.records.HabitDayState
import hunoia.luno.config.model.records.canCheck
import hunoia.luno.config.model.records.currentStreakOf
import hunoia.luno.config.model.records.dailyTotalsOf
import hunoia.luno.config.model.records.dayLedger
import hunoia.luno.config.model.records.entryFieldStats
import hunoia.luno.config.model.records.hasCalendarSemantics
import hunoia.luno.config.model.records.lastNDaysDots
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.gridpanel.LocalGridPanelClose
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.geometry.ItemCorner
import hunoia.luno.gridpanel.ui.gridPanelOnCardColor
import hunoia.luno.records.EntryExtras
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.habit.HabitDayMarkIcon
import hunoia.luno.records.habit.HabitDayPalette
import hunoia.luno.records.habit.HabitProgressArc
import hunoia.luno.records.habit.HabitTitleGap
import hunoia.luno.records.habit.borderColor
import hunoia.luno.records.habit.dotSize
import hunoia.luno.records.habit.fillColor
import hunoia.luno.records.habit.habitDayPalette
import hunoia.luno.records.habit.habitGridGeometry
import hunoia.luno.records.habit.label
import hunoia.luno.records.habit.markTint
import hunoia.luno.records.habit.visual
import hunoia.luno.records.trend.TrendMiniChart
import hunoia.luno.records.trend.formatTrendDelta
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.theme.HabitDayDotStroke
import hunoia.luno.ui.theme.containerShape
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import hunoia.luno.records.R as RecordsR

/** 每实例子部件参数（JSON）：记录项 id。面板部件与桌面部件共用同一形状。 */
internal fun parseEntryWidgetParams(params: String?): EntryWidgetParams? {
    if (params.isNullOrBlank()) return null
    return runCatching { JsonSerializer.decodeFromString<EntryWidgetParams>(params) }.getOrNull()
}

/** 记录项能否作为部件目标：随记不参与；计数始终可绑，其余需要打卡 / 目标语义。 */
internal fun Entry.supportsEntryWidget(): Boolean = !archived && form != EntryForm.NOTE && (form == EntryForm.COUNT || hasCalendarSemantics)

/**
 * 记录项面板部件统一入口：按绑定的 [Entry.form] 分派到历史点阵 / 数值卡渲染。
 *
 * 旧 id `internal.habitHistory` / `internal.trend` 仍走这里（不迁移已保存的面板配置），
 * 新选择只露出 `internal.entry`；热力图另有 `internal.entryHeatmap` 形态。
 */
@Composable
internal fun EntryWidgetCell(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    params: String? = null,
    /** 指向的记录项被删 / 未配置且面板里有可用记录项时，点击空态 → 打开选择页原位重选。 */
    onReconfigure: (() -> Unit)? = null,
) {
    val config by EntryCenter.config.collectAsState(initial = EntryCenter.latestConfig())
    val entry = config.entryById(parseEntryWidgetParams(params)?.entryId.orEmpty())
        ?.takeIf { it.supportsEntryWidget() }
    if (entry == null) {
        EmptyEntryWidgetCell(
            modifier = modifier,
            configHasEntries = config.entries.any { it.supportsEntryWidget() },
            enabled = enabled,
            onReconfigure = onReconfigure,
        )
        return
    }
    when (entry.form) {
        EntryForm.COUNT -> EntryNumberWidgetContent(
            entry = entry,
            config = config,
            modifier = modifier,
            enabled = enabled,
        )

        else -> EntryHistoryWidgetContent(
            entry = entry,
            config = config,
            modifier = modifier,
            enabled = enabled,
        )
    }
}

/**
 * 打卡 / 步进型记录项面板部件：近 N 天点阵 + 连续天数。
 *
 * 数据源 [EntryCenter.config]（Room 事件仓库），经 domain 门面订阅。
 * 写回走 [EntryCenter.addEvent]——应用内状态变更，不走 Dispatcher（architecture §1.3）。
 * 交互：标题点击拉起主应用对应编辑页；点阵区点击进入打卡确认（确认态隐藏点阵、
 * 只留中央倒计时环，窗口内再点打卡）。
 */
@Composable
private fun EntryHistoryWidgetContent(
    entry: Entry,
    config: EntryConfig,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val onCard = gridPanelOnCardColor
    val today = rememberTodayEpochDay()
    val ledger = config.dayLedger(entry)
    val checks = ledger.checks
    val streak = config.currentStreakOf(entry, today)
    val habitColor = entry.colorSpec.toColor()
    val palette = habitDayPalette(primary = habitColor, neutral = onCard)
    val context = LocalContext.current
    // 点标题进编辑页后把面板一起关掉（镜像 InternalRecentsWidget 的 closePanel）。
    val closePanel = LocalGridPanelClose.current
    // 点阵区：今天可打卡 → 内联倒计时环确认；已打 / 跳过 → 打开详情页（与桌面部件同口径）。
    val canCheckToday = canCheck(
        checks,
        today,
        entry.interval,
        today,
        entry.frequencyKind,
        entry.timesPerWeek,
        entry.weekdays,
        ledger.skips,
    )
    var pending by remember { mutableStateOf(false) }
    val progress = rememberConfirmProgress(
        key = true.takeIf { pending },
        onTimeout = { pending = false },
    )
    // 进入编辑态（enabled=false）时取消未完成的确认。
    LaunchedEffect(enabled) {
        if (!enabled) pending = false
    }
    val scope = rememberCoroutineScope()
    val confirmHint = stringResource(
        if (canCheckToday) R.string.grid_panel_habit_confirm_hint else R.string.grid_panel_habit_edit_hint,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(containerShape(ItemCorner)),
    ) {
        // 与动作项同一档内边距：扣 WidgetInnerPadding × 2，再扣固定标题行高得到网格区。
        val contentW = (maxWidth - WidgetInnerPadding * 2).coerceAtLeast(24.dp)
        val contentH = (maxHeight - WidgetInnerPadding * 2).coerceAtLeast(24.dp)
        val grid = habitGridGeometry(contentW, contentH)
        val target = entry.safeDailyTarget
        val dots = lastNDaysDots(
            checks = checks,
            today = today,
            interval = entry.interval,
            n = grid.cols * grid.rows,
            counts = ledger.counts,
            target = target,
            frequencyKind = entry.frequencyKind,
            timesPerWeek = entry.timesPerWeek,
            weekdays = entry.weekdays,
            skipDays = ledger.skips,
        )
        // sp → dp 需要 fontScale；圆点高度限制用实际日期文本高度，避免大字体下裁剪。
        val dateTextHeight = with(LocalDensity.current) { grid.dateSizeSp.sp.toDp() }
        val dotSize = grid.dotSize(dateTextHeight)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(WidgetInnerPadding),
        ) {
            // 标题行：主色点 + 「名 · streak 天」；点击打开主应用对应详情页（并关面板）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (enabled) {
                            Modifier.pressClickable {
                                context.startActivity(EntryExtras.detailIntent(context, entry.id))
                                closePanel()
                            }
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(habitColor),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = pluralStringResource(
                        if (entry.frequencyKind == hunoia.luno.config.model.records.EntryFrequencyKind.WEEKLY) {
                            R.plurals.grid_panel_habit_title_weeks
                        } else {
                            R.plurals.grid_panel_habit_title
                        },
                        streak.toInt(),
                        entry.name,
                        streak,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = onCard,
                    fontSize = (contentW.value * 0.11f).coerceIn(10f, 14f).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(HabitTitleGap))
            // 点阵区域：点击进入打卡确认（倒计时环浮中央）；倒计时内再点打卡今天。
            // 确认态隐藏点阵、不加遮罩背景，只留中央进度环（与桌面部件同口径）。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .semantics { contentDescription = confirmHint }
                    .then(
                        if (enabled) {
                            Modifier.pressClickable {
                                when {
                                    !canCheckToday -> {
                                        context.startActivity(EntryExtras.detailIntent(context, entry.id))
                                        closePanel()
                                    }

                                    pending -> {
                                        pending = false
                                        scope.launch { EntryCenter.record(entry.id) }
                                    }

                                    else -> pending = true
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!pending) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        for (row in 0 until grid.rows) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                for (col in 0 until grid.cols) {
                                    val dot = dots.getOrNull(row * grid.cols + col)
                                    if (dot != null) {
                                        HabitDotView(
                                            state = dot.state,
                                            count = dot.count,
                                            target = dot.target,
                                            palette = palette,
                                            day = LocalDate.ofEpochDay(dot.day).dayOfMonth,
                                            dateSizeSp = grid.dateSizeSp,
                                            dotSize = dotSize,
                                            modifier = Modifier.weight(1f),
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                // 倒计时：隐藏点阵、不加遮罩，只留中央进度环（弱色轨道 + 主色进度弧，从 -90° 扫）。
                if (pending) {
                    val ring = (minOf(contentW, contentH) * 0.5f).coerceIn(40.dp, 64.dp)
                    val stroke = (ring.value * 0.07f).dp.coerceIn(3.dp, 5.dp)
                    Canvas(Modifier.size(ring)) {
                        drawConfirmRing(
                            progress = progress,
                            accent = habitColor,
                            track = onCard.copy(alpha = 0.25f),
                            strokeWidth = stroke.toPx(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitDotView(
    state: HabitDayState,
    count: Double,
    target: Double,
    palette: HabitDayPalette,
    day: Int,
    dateSizeSp: Float,
    dotSize: Dp,
    modifier: Modifier = Modifier,
) {
    val visual = state.visual()
    val stateLabel = state.label()
    val dayDescription = stringResource(R.string.grid_panel_habit_day_description, day, stateLabel)
    val partial = target > 1.0 && count > 0.0 && count < target
    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // 日期文本在上、点在下（与近 30 天网格一致）。
        Text(
            text = day.toString(),
            fontSize = dateSizeSp.sp,
            lineHeight = dateSizeSp.sp,
            color = palette.neutral.copy(alpha = 0.5f),
            maxLines = 1,
        )
        Spacer(Modifier.height(1.dp))
        Box(
            Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(visual.fillColor(palette))
                .border(width = HabitDayDotStroke, color = visual.borderColor(palette), shape = CircleShape)
                .semantics { contentDescription = dayDescription },
            contentAlignment = Alignment.Center,
        ) {
            // 点阵与打卡圆、编辑页日历共用同一套「勾 / 横杠」标记。
            HabitDayMarkIcon(
                mark = visual.mark,
                color = visual.markTint(palette),
                modifier = Modifier.size(dotSize * 0.7f),
            )
            if (partial) {
                HabitProgressArc(
                    progress = (count / target).toFloat(),
                    color = palette.primary,
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = (dotSize.value * 0.12f).dp.coerceIn(1.5.dp, 3.dp),
                )
            }
        }
    }
}

/**
 * 计数型记录项面板部件：最新值 + 迷你曲线。
 *
 * 一个实例绑定一个计数记录项（params 存 [EntryWidgetParams]）；标题进详情，主体直接快速记录。
 * 步进录入按「当天合计」取点，直接录入按逐次测量取点（与应用内曲线同口径）。
 */
@Composable
private fun EntryNumberWidgetContent(
    entry: Entry,
    config: EntryConfig,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val onCard = gridPanelOnCardColor
    val events = config.eventsOf(entry.id)
    val primary = entry.effectiveFields.firstOrNull { it.isMeasured }
    val zone = remember { ZoneId.systemDefault() }
    val samples = entry.dailyTotalsOf(events).map { (day, value) ->
        EntrySample(
            atMillis = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli(),
            value = value,
        )
    }
    val stats = primary?.let {
        entryFieldStats(
            samples = samples,
            target = it.target,
            direction = it.goalDirection,
            todayEpochDay = LocalDate.now().toEpochDay(),
        )
    }
    val color = entry.colorSpec.toColor()
    val context = LocalContext.current
    val closePanel = LocalGridPanelClose.current
    val recordHint = stringResource(R.string.grid_panel_trend_record_hint)

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(containerShape(ItemCorner))
            .padding(WidgetInnerPadding),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (enabled) {
                        Modifier.pressClickable {
                            context.startActivity(
                                EntryExtras.detailIntent(context, entry.id, openRecord = false),
                            )
                            closePanel()
                        }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = onCard,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics {
                    contentDescription = recordHint
                }
                .then(
                    if (enabled) {
                        Modifier.pressClickable {
                            context.startActivity(
                                EntryExtras.detailIntent(context, entry.id, openRecord = true),
                            )
                            closePanel()
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            Column(Modifier.fillMaxSize()) {
                val latest = stats?.latest
                if (latest == null) {
                    Text(
                        text = stringResource(RecordsR.string.trend_detail_no_entries),
                        style = MaterialTheme.typography.bodySmall,
                        color = onCard.copy(alpha = 0.7f),
                    )
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = formatTrendValue(latest, entry.decimals),
                            style = MaterialTheme.typography.headlineSmall,
                            color = onCard,
                            maxLines = 1,
                        )
                        if (entry.unit.isNotBlank()) {
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = entry.unit,
                                style = MaterialTheme.typography.bodySmall,
                                color = onCard.copy(alpha = 0.75f),
                            )
                        }
                    }
                    stats?.deltaFromPrevious?.let { delta ->
                        Text(
                            text = stringResource(
                                RecordsR.string.trend_delta_from_previous,
                                formatTrendDelta(delta, entry.decimals) + entry.unit,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = onCard.copy(alpha = 0.65f),
                            maxLines = 1,
                        )
                    }
                }
                if (samples.isNotEmpty()) {
                    TrendMiniChart(
                        samples = samples,
                        color = color,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * 空态：无可用记录项或指向记录项被删 / 未配置。
 *
 * 指向记录项被删但面板里还有其他可用记录项、且非编辑态时**可点击**：走面板层「原位重选」——
 * 打开选择页重新添加，新部件替换本项（位置不变）。
 */
@Composable
internal fun EmptyEntryWidgetCell(
    modifier: Modifier,
    configHasEntries: Boolean,
    enabled: Boolean,
    onReconfigure: (() -> Unit)?,
) {
    val onCard = gridPanelOnCardColor
    val clickable = enabled && configHasEntries && onReconfigure != null
    val hint = stringResource(RecordsR.string.grid_panel_habit_missing_reselect)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(containerShape(ItemCorner))
            .alpha(if (clickable) 0.65f else 0.5f)
            .then(
                if (clickable) {
                    Modifier
                        .pressClickable { onReconfigure?.invoke() }
                        .semantics { contentDescription = hint }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(
                when {
                    clickable -> RecordsR.string.grid_panel_habit_missing_reselect
                    configHasEntries -> RecordsR.string.grid_panel_habit_missing
                    else -> R.string.grid_panel_habit_empty
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = onCard,
            textAlign = TextAlign.Center,
        )
    }
}
