package hunoia.luno.records.record

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryDailyAggregate
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryFieldStats
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.EntrySample
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.dailyTotalsOf
import hunoia.luno.config.model.records.entryFieldStats
import hunoia.luno.config.model.records.eventValueFor
import hunoia.luno.config.model.records.formatValue
import hunoia.luno.config.model.records.inputMode
import hunoia.luno.config.model.records.samplesFor
import hunoia.luno.config.model.records.todayValueOf
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.trend.EntrySeriesChart
import hunoia.luno.records.trend.TrendRange
import hunoia.luno.records.trend.TrendSeries
import hunoia.luno.records.trend.entryFieldLabel
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.records.trend.trendBandGeometry
import hunoia.luno.records.trend.trendDayTitle
import hunoia.luno.records.trend.trendDeltaArrow
import hunoia.luno.records.trend.trendDeltaColor
import hunoia.luno.records.trend.trendMomentLabel
import hunoia.luno.records.trend.trendRangeLabel
import hunoia.luno.records.trend.trendSeriesColor
import hunoia.luno.records.trend.trendWindow
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.rememberLunoUndoState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** 详情页首次渲染多少条记录；「加载更多」每次追加这么多。 */
private const val EntryRecordPageSize = 200

/** 记录表的时间列宽：补录空心态 + 时刻，表头与数据行共用。 */
private val EntryRecordTimeColumn = 64.dp

/** 分析卡折线高度：详情页固定视口，图表自己按宽度算比例。 */
private val EntryAnalysisChartHeight = 200.dp

private val EntryLegendDotSize = 8.dp
private val EntryLegendRowGap = 4.dp
private val EntryBackfillDotSize = 6.dp
private val EntryBackfillStroke = 1.dp
private val EntryRecordLineGap = 2.dp
private val EntryRecordHeaderGap = 4.dp
private val EntryBandHeight = 14.dp
private val EntryBandTrackStroke = 3.dp
private val EntryBandAvgHalf = 3.dp
private val EntryBandAvgStroke = 1.5.dp
private val EntryBandTargetHalf = 4.dp
private val EntryBandTargetStroke = 2.dp
private val EntryBandLatestRadius = 4.dp

private data class EntryRecordDayGroup(
    val day: LocalDate,
    val events: List<EntryEvent>,
)

private fun entryRecordDayGroups(
    events: List<EntryEvent>,
    limit: Int,
    zone: ZoneId = ZoneId.systemDefault(),
): List<EntryRecordDayGroup> {
    if (events.isEmpty() || limit <= 0) return emptyList()
    val recent = if (events.size <= limit) events else events.takeLast(limit)
    val grouped = LinkedHashMap<LocalDate, MutableList<EntryEvent>>()
    recent.forEach { event ->
        val day = LocalDate.ofEpochDay(event.day)
        grouped.getOrPut(day) { mutableListOf() } += event
    }
    return grouped.entries
        .sortedByDescending { it.key }
        .map { (day, dayEvents) -> EntryRecordDayGroup(day, dayEvents.sortedBy { it.ts }) }
}

/**
 * 计数型详情：计数项共用一套 IA（`EntryForm.COUNT`），步进录入与直接录入只是「怎么记」。
 *
 * 结构固定为「分析卡（今日值 / 曲线）→ 范围条 → 按天分组的记录表」：
 * - **步进计数**：曲线画每天的累计值（增量求和，负向修正抵扣）；记录表逐条显示本次增量
 *   （`+10` / `-10`），当天小结在分组标题上。步进值是增量，编辑一条只改增量不改当日合计口径。
 * - **记数**：曲线画测量序列；记录表按字段分列，支持编辑 / 删除单条与补录时间。
 *
 * 支持新增 / 编辑 / 删除单条记录与加载更多。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryQuantityDetail(
    entry: Entry,
    config: EntryConfig,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenCompare: (() -> Unit)? = null,
    openRecord: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val todayEpochDay = rememberTodayEpochDay()
    val today = remember(todayEpochDay) { LocalDate.ofEpochDay(todayEpochDay) }
    val events = remember(config, entry.id) { config.eventsOf(entry.id) }
    // 步进没有多字段：一个标量字段，值语义是「本次增量」。
    val isStep = entry.inputMode == hunoia.luno.config.model.records.EntryInputMode.Step
    val fields = if (isStep) listOf(EntryField(id = "f1")) else entry.effectiveFields
    val measuredFields = fields.filter { it.isMeasured }.ifEmpty { listOf(EntryField(id = "f1")) }

    var range by remember(entry.id) { mutableStateOf(TrendRange.DEFAULT) }
    // 日聚合口径（直接录入才用得上）：切换即写回，与步进档位同一口径。
    var aggregate by remember(entry.id) { mutableStateOf(entry.dailyAggregate) }
    var showRecord by remember(entry.id) { mutableStateOf(openRecord) }
    LaunchedEffect(entry.id, openRecord) {
        if (openRecord) showRecord = true
    }
    var editingEventId by remember(entry.id) { mutableStateOf<String?>(null) }
    var recordLimit by remember(entry.id) { mutableIntStateOf(EntryRecordPageSize) }

    val now = remember(events, range) { System.currentTimeMillis() }
    val baseColor = entry.colorSpec.toColor()
    val dark = isSystemInDarkTheme()

    // 口径切换后的视图投影：曲线 / 范围条 / 今日值都按当前口径算。
    val viewEntry = remember(entry, aggregate) { entry.copy(dailyAggregate = aggregate) }

    // 步进：每天累计值（增量求和）；直接录入：按口径取每天一个值。
    val stepSamples = remember(viewEntry, events, zone) {
        viewEntry.dailyTotalsOf(events).map { (day, value) ->
            EntrySample(
                atMillis = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli(),
                value = value,
            )
        }
    }
    val samplesByField = remember(viewEntry, events, fields) {
        if (fields.size > 1) {
            // 多字段：逐次测量序列（每个字段一条线）。
            fields.associate { field -> field.id to viewEntry.samplesFor(events, field) }
        } else {
            // 单字段：一天一个点（步进 = 当天增量求和，直接录入 = 按口径取值）。
            mapOf("f1" to stepSamples)
        }
    }
    val allSamples = remember(samplesByField) { samplesByField.values.flatten() }
    val window = remember(allSamples, range, now) { trendWindow(allSamples, range, now) }
    // 单字段计数项的目标线取「每日目标」（与达标判定同源）；多字段各用自己的字段目标。
    val entryTarget = entry.safeDailyTarget.takeIf { entry.target == EntryTarget.TARGET }
    val targetOf: (EntryField) -> Double? = { field ->
        if (isStep || fields.size == 1) entryTarget else field.target
    }
    val statsByField = remember(entry, samplesByField, window, todayEpochDay, entryTarget) {
        fields.associate { field ->
            field.id to entryFieldStats(
                samples = samplesByField[field.id].orEmpty().filter { it.atMillis in window.first..window.last },
                target = targetOf(field),
                direction = if (isStep) entry.goalDirection else field.goalDirection,
                todayEpochDay = todayEpochDay,
                zone = zone,
            )
        }
    }
    var visibleFieldIds by remember(entry.id, entry.fields) {
        mutableStateOf(
            fields.filter { it.visible }.map { it.id }.toSet().ifEmpty { fields.map { it.id }.toSet() },
        )
    }
    val fieldColors = remember(entry, baseColor, dark, fields) {
        fields.associate { field ->
            field.id to trendSeriesColor(baseColor, fields.indexOf(field), fields.size, dark)
        }
    }
    val visibleFields = fields.filter { it.id in visibleFieldIds }
    val series = remember(visibleFields, samplesByField, fieldColors) {
        visibleFields.map { field ->
            TrendSeries(
                samples = samplesByField[field.id].orEmpty(),
                color = fieldColors.getValue(field.id),
                label = field.name.trim().ifEmpty { if (field.isDerived) "" else entry.name },
                target = targetOf(field),
            )
        }
    }
    val primaryField = measuredFields.firstOrNull() ?: fields.firstOrNull()
    val primaryStats = primaryField?.let { statsByField[it.id] }
    // 范围条的目标线：步进用每日目标（曲线的目标线同源），记数用字段自己的目标。
    val bandTargets = remember(entry, fields, isStep, entryTarget) {
        fields.associate { field -> field.id to targetOf(field) }
    }
    val latestEvent = primaryStats?.latestAtMillis?.let { at -> events.lastOrNull { it.ts == at } }
    val dayGroups = remember(events, recordLimit) { entryRecordDayGroups(events, recordLimit, zone) }
    val editingEvent = editingEventId?.let { id -> events.firstOrNull { it.id == id } }
    // 步进：今日累计（增量求和，负向修正抵扣）。
    val todayTotal = remember(config, viewEntry, todayEpochDay) { config.todayValueOf(viewEntry, todayEpochDay) }
    val todayRecorded = remember(config, entry.id, todayEpochDay) { config.hasEventOn(entry.id, todayEpochDay) }
    val undo = rememberLunoUndoState<EntryEvent>()

    fun deleteEvent(ev: EntryEvent) {
        scope.launch {
            EntryCenter.removeEvent(ev.id)
            undo.offer(ev)
        }
    }

    fun undoDeleteEvent(ev: EntryEvent) {
        scope.launch { EntryCenter.addEvent(ev) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                    LunoActionBarItem(
                        onClick = {
                            editingEventId = null
                            showRecord = true
                        },
                        icon = LunoIcons.Add,
                        contentDescription = stringResource(R.string.trend_record_add),
                        contentColor = baseColor,
                    )
                }
            },
        ) {
            column(bottomContentPadding = ContentBottom) {
                block {
                    LunoGroupItem(shape = LargeShape) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
                            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        ) {
                            if (isStep) {
                                StepQuantityHeader(
                                    entry = entry,
                                    todayTotal = todayTotal,
                                    todayRecorded = todayRecorded,
                                    stats = primaryStats,
                                )
                            } else {
                                NumberQuantityHeader(
                                    entry = entry,
                                    stats = primaryStats,
                                    latestEvent = latestEvent,
                                    goalDirection = primaryField?.goalDirection ?: EntryGoalDirection.NEUTRAL,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                            ) {
                                TrendRange.entries.forEach { item ->
                                    PressFilterChip(
                                        selected = item == range,
                                        onClick = { range = item },
                                        label = { Text(trendRangeLabel(item)) },
                                    )
                                }
                            }
                            if (!isStep) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.entry_aggregate_mode),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    EntryDailyAggregate.entries.forEach { item ->
                                        PressFilterChip(
                                            selected = item == aggregate,
                                            onClick = {
                                                aggregate = item
                                                scope.launch {
                                                    EntryCenter.upsertEntry(entry.copy(dailyAggregate = item))
                                                }
                                            },
                                            label = { Text(stringResource(aggregateLabelRes(item))) },
                                        )
                                    }
                                }
                            }
                            if (!isStep && fields.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                                    verticalArrangement = Arrangement.spacedBy(EntryLegendRowGap),
                                ) {
                                    fields.forEachIndexed { index, field ->
                                        val visible = field.id in visibleFieldIds
                                        val shownLabel = stringResource(R.string.trend_field_shown)
                                        val hiddenLabel = stringResource(R.string.trend_field_hidden)
                                        Row(
                                            modifier = Modifier
                                                .heightIn(min = MinInteractiveSize)
                                                .pressClickable(
                                                    role = Role.Checkbox,
                                                    onClickLabel = if (visible) hiddenLabel else shownLabel,
                                                    onClick = {
                                                        visibleFieldIds = if (visible) {
                                                            visibleFieldIds - field.id
                                                        } else {
                                                            visibleFieldIds + field.id
                                                        }
                                                    },
                                                )
                                                .semantics {
                                                    stateDescription = if (visible) shownLabel else hiddenLabel
                                                }
                                                .padding(vertical = EntryLegendRowGap),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(EntryLegendRowGap),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(EntryLegendDotSize)
                                                    .clip(CircleShape)
                                                    .background(
                                                        fieldColors.getValue(field.id).copy(alpha = if (visible) 1f else 0.3f),
                                                    ),
                                            )
                                            Text(
                                                text = entryFieldLabel(entry, field, index),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = if (visible) 1f else 0.5f,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            EntrySeriesChart(
                                series = series,
                                decimals = entry.decimals,
                                unit = entry.unit,
                                range = range,
                                onShowAll = { range = TrendRange.ALL },
                                targetLabelRes = if (entry.goalDirection == EntryGoalDirection.LOWER_IS_BETTER) {
                                    R.string.entry_limit_label
                                } else {
                                    R.string.trend_chart_target
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(EntryAnalysisChartHeight),
                            )
                        }
                    }
                }

                val bandFields = fields.filter { field ->
                    field.id in visibleFieldIds && statsByField[field.id]?.hasData == true
                }
                if (bandFields.isNotEmpty()) {
                    block {
                        group {
                            bandFields.forEach { field ->
                                val stats = statsByField.getValue(field.id)
                                item(key = "band-${field.id}") { shape ->
                                    LunoGroupItem(shape = shape) {
                                        EntryFieldBandRow(
                                            name = entryFieldLabel(entry, field, fields.indexOf(field)),
                                            stats = stats,
                                            target = bandTargets[field.id],
                                            decimals = entry.decimals,
                                            unit = entry.unit,
                                            color = fieldColors.getValue(field.id),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                block {
                    LunoSectionTitle(
                        title = stringResource(R.string.trend_detail_records),
                        trailing = {
                            if (entry.unit.isNotBlank()) {
                                Text(
                                    text = entry.unit,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
                if (events.isEmpty()) {
                    block { EmptyState(message = stringResource(R.string.trend_detail_no_entries)) }
                } else {
                    if (!isStep && fields.size > 1) {
                        block { EntryRecordHeader(entry, fields) }
                    }
                    dayGroups.forEach { dayGroup ->
                        block {
                            group(title = dayGroupTitle(dayGroup, isStep, entry, today)) {
                                dayGroup.events.asReversed().forEach { ev ->
                                    item(key = ev.id) { shape ->
                                        LunoGroupItem(shape = shape) {
                                            if (isStep) {
                                                StepQuantityRecordRow(
                                                    entry = entry,
                                                    event = ev,
                                                    zone = zone,
                                                    onClick = {
                                                        editingEventId = ev.id
                                                        showRecord = true
                                                    },
                                                    onLongClick = { deleteEvent(ev) },
                                                )
                                            } else {
                                                EntryRecordRow(
                                                    entry = entry,
                                                    fields = fields,
                                                    event = ev,
                                                    zone = zone,
                                                    onClick = {
                                                        editingEventId = ev.id
                                                        showRecord = true
                                                    },
                                                    onLongClick = { deleteEvent(ev) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (events.size > recordLimit) {
                        block {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageGutter, vertical = CardInnerSpacing),
                                contentAlignment = Alignment.Center,
                            ) {
                                PressTextButton(onClick = { recordLimit += EntryRecordPageSize }) {
                                    Text(stringResource(R.string.trend_records_load_more))
                                }
                            }
                        }
                    }
                }
                if (onOpenCompare != null && !isStep && fields.size > 1) {
                    block {
                        PressTextButton(
                            onClick = onOpenCompare,
                            modifier = Modifier.padding(horizontal = PageGutter),
                        ) {
                            Text(stringResource(R.string.trend_compare_title))
                        }
                    }
                }
            }
        }

        LunoUndoHost(
            state = undo,
            actionLabel = stringResource(R.string.todo_undo_action),
            message = { stringResource(R.string.trend_record_deleted) },
            onUndo = ::undoDeleteEvent,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = PageGutter, end = PageGutter, bottom = ContentBottom),
        )
    }

    if (showRecord) {
        EntryRecordDialog(
            entry = entry,
            initialEvent = editingEvent,
            onDismiss = {
                showRecord = false
                editingEventId = null
            },
            onSave = { event ->
                scope.launch {
                    if (editingEvent == null) {
                        val ok = EntryCenter.addEvent(event)
                        if (!ok) showToast(R.string.trend_record_full)
                    } else {
                        EntryCenter.updateEvent(event)
                    }
                }
                showRecord = false
                editingEventId = null
            },
        )
    }
}

/**
 * 步进计数的分析卡头：今日累计 / 目标为主读数，附最近一日的对比。
 *
 * 步进的量纲是「当天累计」，不是「每次记了多少」——两者都出现会让用户对不上账。
 */
@Composable
private fun StepQuantityHeader(
    entry: Entry,
    todayTotal: Double,
    todayRecorded: Boolean,
    stats: EntryFieldStats?,
) {
    val target = entry.safeDailyTarget.takeIf { entry.target == EntryTarget.TARGET }
    // 越低越好的指标：超上限标红并给出上限值。
    val overLimit = target != null &&
        entry.goalDirection == EntryGoalDirection.LOWER_IS_BETTER &&
        todayRecorded && todayTotal > target
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = if (todayRecorded) entry.formatValue(todayTotal) else "—",
            style = MaterialTheme.typography.headlineMedium,
            color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        if (target != null) {
            Text(
                text = stringResource(R.string.entry_target_suffix, entry.formatValue(target)),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val latest = stats?.latest
    if (latest != null) {
        Text(
            text = stringResource(
                R.string.entry_quantity_recent_total,
                entry.formatValue(latest),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (overLimit && target != null) {
        Text(
            text = stringResource(R.string.entry_over_limit, entry.formatValue(target)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** 记数的分析卡头：最新值 + 与上一次 / 7 天前的差。 */
@Composable
private fun NumberQuantityHeader(
    entry: Entry,
    stats: EntryFieldStats?,
    latestEvent: EntryEvent?,
    goalDirection: EntryGoalDirection,
) {
    val limit = entry.safeDailyTarget.takeIf { entry.target == EntryTarget.TARGET }
    // 越低越好的指标：超上限标红并给出上限值。
    val overLimit = limit != null &&
        entry.goalDirection == EntryGoalDirection.LOWER_IS_BETTER &&
        (stats?.latest ?: 0.0) > limit
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = stats?.latest?.let {
                formatTrendValue(it, entry.decimals) + entry.unit
            } ?: "—",
            style = MaterialTheme.typography.headlineMedium,
            color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        stats?.deltaFromPrevious?.let { delta ->
            Text(
                text = trendDeltaArrow(delta, entry.decimals) + entry.unit,
                style = MaterialTheme.typography.titleSmall,
                color = trendDeltaColor(delta, goalDirection),
            )
        }
        stats?.deltaFromSevenDays?.let { delta ->
            Text(
                text = stringResource(R.string.trend_summary_seven_days_short) + " " +
                    trendDeltaArrow(delta, entry.decimals) + entry.unit,
                style = MaterialTheme.typography.labelMedium,
                color = trendDeltaColor(delta, goalDirection),
            )
        }
    }
    latestEvent?.let { ev ->
        Text(
            text = buildString {
                append(trendMomentLabel(ev.ts))
                if (ev.isBackfill) {
                    append(" · ")
                    append(stringResource(R.string.trend_backfilled))
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (overLimit && limit != null) {
        Text(
            text = stringResource(R.string.entry_over_limit, entry.formatValue(limit)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** 日聚合口径的中文标签。 */
private fun aggregateLabelRes(aggregate: EntryDailyAggregate): Int = when (aggregate) {
    EntryDailyAggregate.Last -> R.string.entry_aggregate_last
    EntryDailyAggregate.Mean -> R.string.entry_aggregate_mean
    EntryDailyAggregate.Sum -> R.string.entry_aggregate_sum
}

/** 分组标题：记数按天；步进额外带当天小结（增量求和）。 */
@Composable
private fun dayGroupTitle(
    dayGroup: EntryRecordDayGroup,
    isStep: Boolean,
    entry: Entry,
    today: LocalDate,
): String {
    val title = trendDayTitle(dayGroup.day, today)
    if (!isStep) return title
    val total = dayGroup.events.sumOf { it.value ?: 0.0 }
    return title + " · " + entry.formatValue(total)
}

@Composable
private fun EntryRecordHeader(entry: Entry, fields: List<EntryField>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = PageGutter + EntryRecordTimeColumn,
                end = PageGutter,
                bottom = EntryRecordHeaderGap,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        fields.forEach { field ->
            Text(
                text = entryFieldLabel(entry, field, fields.indexOf(field)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EntryRecordRow(
    entry: Entry,
    fields: List<EntryField>,
    event: EntryEvent,
    zone: ZoneId,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val backfillLabel = stringResource(R.string.trend_backfilled)
    val deleteLabel = stringResource(R.string.trend_entry_delete)
    val backfillColor = MaterialTheme.colorScheme.tertiary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressCombinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = deleteLabel,
            )
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(EntryRecordLineGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.width(EntryRecordTimeColumn),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EntryLegendRowGap),
            ) {
                if (event.isBackfill) {
                    Canvas(
                        modifier = Modifier
                            .size(EntryBackfillDotSize)
                            .semantics { contentDescription = backfillLabel },
                    ) {
                        drawCircle(
                            color = backfillColor,
                            radius = size.minDimension / 2f,
                            style = Stroke(width = EntryBackfillStroke.toPx()),
                        )
                    }
                }
                Text(
                    text = hunoia.luno.records.trend.trendTimeText(event.ts, zone),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            fields.forEach { field ->
                val value = entry.eventValueFor(event, field)
                Text(
                    text = value?.let { formatTrendValue(it, entry.decimals) } ?: "—",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (field.isDerived) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        val note = event.note
        if (!note.isNullOrBlank()) {
            Text(
                text = note,
                modifier = Modifier.padding(start = EntryRecordTimeColumn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 步进计数的记录行：一条 = 一次增量（`+10` / `-10`）。
 *
 * 负向修正原样保留（用户要看见修正历史），不把它折进别的口径。
 */
@Composable
private fun StepQuantityRecordRow(
    entry: Entry,
    event: EntryEvent,
    zone: ZoneId,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val backfillLabel = stringResource(R.string.trend_backfilled)
    val deleteLabel = stringResource(R.string.trend_entry_delete)
    val backfillColor = MaterialTheme.colorScheme.tertiary
    val value = event.value ?: 0.0
    val increment = if (value > 0) "+${entry.formatValue(value)}" else entry.formatValue(value)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressCombinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = deleteLabel,
            )
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(EntryRecordLineGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.width(EntryRecordTimeColumn),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(EntryLegendRowGap),
            ) {
                if (event.isBackfill) {
                    Canvas(
                        modifier = Modifier
                            .size(EntryBackfillDotSize)
                            .semantics { contentDescription = backfillLabel },
                    ) {
                        drawCircle(
                            color = backfillColor,
                            radius = size.minDimension / 2f,
                            style = Stroke(width = EntryBackfillStroke.toPx()),
                        )
                    }
                }
                Text(
                    text = hunoia.luno.records.trend.trendTimeText(event.ts, zone),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Text(
                text = increment,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
        val note = event.note
        if (!note.isNullOrBlank()) {
            Text(
                text = note,
                modifier = Modifier.padding(start = EntryRecordTimeColumn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EntryFieldBandRow(
    name: String,
    stats: EntryFieldStats,
    target: Double?,
    decimals: Int,
    unit: String,
    color: Color,
) {
    val min = stats.min
    val max = stats.max
    val avg = stats.average
    val latest = stats.latest
    if (min == null || max == null || avg == null || latest == null) return
    val geometry = trendBandGeometry(min, max, avg, latest, target)
    val targetLabel = target?.let {
        stringResource(R.string.trend_band_target_a11y, formatTrendValue(it, decimals) + unit)
    }.orEmpty()
    val description = stringResource(
        R.string.trend_band_a11y,
        name,
        formatTrendValue(min, decimals) + unit,
        formatTrendValue(avg, decimals) + unit,
        formatTrendValue(max, decimals) + unit,
        formatTrendValue(latest, decimals) + unit,
    ) + if (targetLabel.isNotEmpty()) " · $targetLabel" else ""
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(EntryLegendRowGap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(EntryLegendDotSize)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(EntryLegendRowGap))
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (target != null) {
                Text(
                    text = stringResource(R.string.trend_chart_target, formatTrendValue(target, decimals) + unit),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                )
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(EntryBandHeight),
        ) {
            val y = size.height / 2f
            drawLine(
                color = track,
                start = androidx.compose.ui.geometry.Offset(0f, y),
                end = androidx.compose.ui.geometry.Offset(size.width, y),
                strokeWidth = EntryBandTrackStroke.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
            val avgX = geometry.average * size.width
            drawLine(
                color = muted.copy(alpha = 0.7f),
                start = androidx.compose.ui.geometry.Offset(avgX, y - EntryBandAvgHalf.toPx()),
                end = androidx.compose.ui.geometry.Offset(avgX, y + EntryBandAvgHalf.toPx()),
                strokeWidth = EntryBandAvgStroke.toPx(),
            )
            geometry.target?.let { targetFraction ->
                val tx = targetFraction * size.width
                drawLine(
                    color = color.copy(alpha = 0.6f),
                    start = androidx.compose.ui.geometry.Offset(tx, y - EntryBandTargetHalf.toPx()),
                    end = androidx.compose.ui.geometry.Offset(tx, y + EntryBandTargetHalf.toPx()),
                    strokeWidth = EntryBandTargetStroke.toPx(),
                )
            }
            drawCircle(
                color = color,
                radius = EntryBandLatestRadius.toPx(),
                center = androidx.compose.ui.geometry.Offset(geometry.latest * size.width, y),
            )
        }
    }
}
