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
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryFieldStats
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.entryFieldStats
import hunoia.luno.config.model.records.eventValueFor
import hunoia.luno.config.model.records.samplesFor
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
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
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
 * 记数记录项详情：分析卡（最新值 + 范围 + 图例 + 折线）+ 字段范围条 + 按天分组的记录表。
 * 支持新增 / 编辑 / 删除单条记录与加载更多。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NumberDetailScreen(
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
    val fields = entry.effectiveFields
    val measuredFields = fields.filter { it.isMeasured }.ifEmpty { listOf(EntryField(id = "f1")) }

    var range by remember(entry.id) { mutableStateOf(TrendRange.DEFAULT) }
    var showRecord by remember(entry.id) { mutableStateOf(openRecord) }
    LaunchedEffect(entry.id, openRecord) {
        if (openRecord) showRecord = true
    }
    var editingEventId by remember(entry.id) { mutableStateOf<String?>(null) }
    var recordLimit by remember(entry.id) { mutableIntStateOf(EntryRecordPageSize) }

    val now = remember(events, range) { System.currentTimeMillis() }
    val samplesByField = remember(entry, events) {
        fields.associate { field -> field.id to entry.samplesFor(events, field) }
    }
    val allSamples = remember(samplesByField) { samplesByField.values.flatten() }
    val window = remember(allSamples, range, now) { trendWindow(allSamples, range, now) }
    val statsByField = remember(entry, samplesByField, window, todayEpochDay) {
        fields.associate { field ->
            field.id to entryFieldStats(
                samples = samplesByField[field.id].orEmpty().filter { it.atMillis in window.first..window.last },
                target = field.target,
                direction = field.goalDirection,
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
    val baseColor = entry.colorSpec.toColor()
    val dark = isSystemInDarkTheme()
    val fieldColors = remember(entry, baseColor, dark) {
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
                target = field.target,
            )
        }
    }
    val primaryField = measuredFields.firstOrNull() ?: fields.firstOrNull()
    val primaryStats = primaryField?.let { statsByField[it.id] }
    val latestEvent = primaryStats?.latestAtMillis?.let { at -> events.lastOrNull { it.ts == at } }
    val dayGroups = remember(events, recordLimit) { entryRecordDayGroups(events, recordLimit, zone) }
    val editingEvent = editingEventId?.let { id -> events.firstOrNull { it.id == id } }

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
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        ) {
                            Text(
                                text = primaryStats?.latest?.let {
                                    formatTrendValue(it, entry.decimals) + entry.unit
                                } ?: "—",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            primaryStats?.deltaFromPrevious?.let { delta ->
                                Text(
                                    text = trendDeltaArrow(delta, entry.decimals) + entry.unit,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = trendDeltaColor(delta, primaryField?.goalDirection ?: EntryGoalDirection.NEUTRAL),
                                )
                            }
                            primaryStats?.deltaFromSevenDays?.let { delta ->
                                Text(
                                    text = stringResource(R.string.trend_summary_seven_days_short) + " " +
                                        trendDeltaArrow(delta, entry.decimals) + entry.unit,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = trendDeltaColor(delta, primaryField?.goalDirection ?: EntryGoalDirection.NEUTRAL),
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
                        if (fields.size > 1) {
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
                                        target = field.target,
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
                if (fields.size > 1) {
                    block { EntryRecordHeader(entry, fields) }
                }
                dayGroups.forEach { dayGroup ->
                    block {
                        group(title = trendDayTitle(dayGroup.day, today)) {
                            dayGroup.events.asReversed().forEach { ev ->
                                item(key = ev.id) { shape ->
                                    LunoGroupItem(shape = shape) {
                                        EntryRecordRow(
                                            entry = entry,
                                            fields = fields,
                                            event = ev,
                                            zone = zone,
                                            onClick = {
                                                editingEventId = ev.id
                                                showRecord = true
                                            },
                                        )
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
            if (onOpenCompare != null && fields.size > 1) {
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
            onDelete = editingEvent?.let { ev ->
                {
                    scope.launch { EntryCenter.removeEvent(ev.id) }
                }
            },
        )
    }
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
) {
    val backfillLabel = stringResource(R.string.trend_backfilled)
    val backfillColor = MaterialTheme.colorScheme.tertiary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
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
