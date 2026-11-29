package hunoia.luno.gridpanel.trend

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.TrendEntry
import hunoia.luno.config.model.TrendFieldStats
import hunoia.luno.config.model.TrendGoalDirection
import hunoia.luno.config.model.TrendMetric
import hunoia.luno.config.model.samplesFor
import hunoia.luno.config.model.trendEntry
import hunoia.luno.config.model.trendFieldStats
import hunoia.luno.config.model.valueFor
import hunoia.luno.domain.gridpanel.TrendCenter
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.internal.rememberTodayEpochDay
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
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.pageSurfaceColor
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** 详情页首次渲染多少条记录；「加载更多」每次追加这么多。 */
private const val TrendRecordPageSize = 200

/** 记录表的时间列宽：补录空心态 + 时刻，表头与数据行共用。 */
private val TrendRecordTimeColumn = 64.dp

/**
 * 趋势详情：一张分析卡（最新值 + 范围 chip + 图例 + 折线）+ 每个字段的分布条 + 记录表。
 *
 * 统计不再用一排文字胶囊：范围条用位置表达 min / avg / max / 最新 / 目标，
 * 斜率与达标率各用一个短符号，读数交给 TalkBack 文案与记录表。
 *
 * [openRecord] 来自面板部件主体点击 / 提醒通知：首次进入自动弹快速记录，
 * 用户关掉后不再重开（局部状态消费一次）。
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TrendDetailScreen(
    metricId: String,
    openRecord: Boolean,
    onBack: () -> Unit,
    onEditMetric: (metricId: String) -> Unit,
) {
    val config by TrendCenter.trendConfig.collectAsStateWithLifecycle(initialValue = TrendCenter.latestTrendConfig())
    val metric = config.metricById(metricId)
    if (metric == null) {
        LunoPage(
            title = stringResource(R.string.trend_list_title),
            onBack = onBack,
        ) {
            list {
                lazy {
                    item {
                        EmptyState(message = stringResource(R.string.trend_metric_missing))
                    }
                }
            }
        }
        return
    }
    val entries = config.entriesOf(metricId)
    val scope = rememberCoroutineScope()
    val range by TrendViewState.range.collectAsStateWithLifecycle()
    var showRecord by remember(metricId) { mutableStateOf(openRecord) }
    var editingEntryId by remember(metricId) { mutableStateOf<String?>(null) }
    val editingEntry = editingEntryId?.let { id -> entries.firstOrNull { it.id == id } }
    val zone = remember { ZoneId.systemDefault() }
    val todayEpochDay = rememberTodayEpochDay()
    val today = remember(todayEpochDay) { LocalDate.ofEpochDay(todayEpochDay) }
    val now = remember(entries, range, todayEpochDay) { System.currentTimeMillis() }

    val samplesByField = remember(metric, entries) {
        metric.fields.associate { field -> field.id to metric.samplesFor(entries, field) }
    }
    val allSamples = remember(samplesByField) { samplesByField.values.flatten() }
    val window = remember(allSamples, range, now) { trendWindow(allSamples, range, now) }
    val statsByField = remember(metric, samplesByField, window, todayEpochDay) {
        metric.fields.associate { field ->
            field.id to trendFieldStats(
                samples = samplesByField[field.id].orEmpty().filter { it.atMillis in window.first..window.last },
                target = field.target,
                direction = field.goalDirection,
                todayEpochDay = todayEpochDay,
                zone = zone,
            )
        }
    }
    var visibleFieldIds by remember(metric.id, metric.fields) {
        mutableStateOf(metric.fields.filter { it.visible }.map { it.id }.toSet().ifEmpty { metric.fields.map { it.id }.toSet() })
    }
    val baseColor = metric.colorSpec.toColor()
    val dark = isSystemInDarkTheme()
    // 字段颜色按指标内固定下标分配：开关某个字段时其余颜色不跟着漂移。
    val fieldColors = remember(metric, baseColor, dark) {
        metric.fields.associate { field ->
            field.id to trendSeriesColor(baseColor, metric.fields.indexOf(field), metric.fields.size, dark)
        }
    }
    val visibleFields = metric.fields.filter { it.id in visibleFieldIds }
    val series = remember(visibleFields, samplesByField, fieldColors) {
        visibleFields.map { field ->
            TrendSeries(
                samples = samplesByField[field.id].orEmpty(),
                color = fieldColors.getValue(field.id),
                label = field.name.ifBlank { if (field.isDerived) "" else metric.name },
                target = field.target,
            )
        }
    }
    val primaryField = metric.primaryField
    val primaryStats = primaryField?.let { statsByField[it.id] }
    val latestEntry = primaryStats?.latestAtMillis?.let { at -> entries.lastOrNull { it.atMillis == at } }
    var recordLimit by remember(metric.id) { mutableIntStateOf(TrendRecordPageSize) }
    val dayGroups = remember(entries, zone, recordLimit) { trendDayGroups(entries, recordLimit, zone) }

    LunoPage(
        title = metric.name,
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { onEditMetric(metric.id) },
                    icon = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.trend_edit_title),
                )
                LunoActionBarItem(
                    onClick = { showRecord = true },
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.trend_record_add),
                    contentColor = baseColor,
                )
            }
        },
        sheets = {
            if (showRecord) {
                TrendRecordDialog(
                    metric = metric,
                    onDismiss = { showRecord = false },
                    onSave = { values, atMillis, note, recordedAt ->
                        scope.launch {
                            val added = TrendCenter.addEntry(
                                metric.id,
                                trendEntry(atMillis, values, note = note, recordedAt = recordedAt),
                            )
                            if (!added) showToast(R.string.trend_record_full)
                        }
                    },
                )
            }
            editingEntry?.let { entry ->
                TrendEntryEditDialog(
                    metric = metric,
                    entry = entry,
                    onDismiss = { editingEntryId = null },
                    onSave = { updated -> scope.launch { TrendCenter.updateEntry(metric.id, updated) } },
                    onDelete = { scope.launch { TrendCenter.deleteEntry(metric.id, entry.id) } },
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "trend_analysis") {
                    TrendAnalysisGroup(
                        metric = metric,
                        series = series,
                        visibleFieldIds = visibleFieldIds,
                        fieldColors = fieldColors,
                        onToggleField = { fieldId ->
                            visibleFieldIds = if (fieldId in visibleFieldIds) {
                                visibleFieldIds - fieldId
                            } else {
                                visibleFieldIds + fieldId
                            }
                        },
                        range = range,
                        primaryStats = primaryStats,
                        backfilled = latestEntry?.isBackfilled == true,
                    )
                }
                val bandFields = metric.fields.filter { field ->
                    field.id in visibleFieldIds && statsByField[field.id]?.hasData == true
                }
                if (bandFields.isNotEmpty()) {
                    item(key = "trend_bands") {
                        group {
                            bandFields.forEach { field ->
                                item(key = "band-${field.id}") { shape ->
                                    LunoGroupItem(shape = shape) {
                                        TrendFieldBandRow(
                                            name = trendFieldLabel(metric, field, metric.fields.indexOf(field)),
                                            stats = statsByField.getValue(field.id),
                                            target = field.target,
                                            direction = field.goalDirection,
                                            decimals = metric.safeDecimals,
                                            unit = metric.unit,
                                            color = fieldColors.getValue(field.id),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                stickyHeader(key = "trend_records_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(pageSurfaceColor()),
                    ) {
                        LunoSectionTitle(
                            title = stringResource(R.string.trend_detail_records),
                            trailing = {
                                if (metric.unit.isNotBlank()) {
                                    Text(
                                        text = metric.unit,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                        if (entries.isNotEmpty()) {
                            TrendRecordHeader(metric = metric)
                        }
                    }
                }
                if (entries.isEmpty()) {
                    item(key = "trend_records_empty") {
                        group {
                            item { shape ->
                                LunoGroupItem(shape = shape) {
                                    Text(
                                        text = stringResource(R.string.trend_detail_no_entries),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = PageGutter, vertical = 12.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    dayGroups.forEach { dayGroup ->
                        item(key = "trend-day-${dayGroup.day}") {
                            group(title = trendDayTitle(dayGroup.day, today)) {
                                dayGroup.entries.asReversed().forEach { entry ->
                                    item(key = "trend-entry-${entry.id}") { shape ->
                                        LunoGroupItem(shape = shape) {
                                            TrendRecordRow(
                                                metric = metric,
                                                entry = entry,
                                                zone = zone,
                                                onClick = { editingEntryId = entry.id },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (entries.size > recordLimit) {
                        item(key = "trend_records_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PageGutter, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                PressTextButton(onClick = { recordLimit += TrendRecordPageSize }) {
                                    Text(stringResource(R.string.trend_records_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrendAnalysisGroup(
    metric: TrendMetric,
    series: List<TrendSeries>,
    visibleFieldIds: Set<String>,
    fieldColors: Map<String, Color>,
    onToggleField: (fieldId: String) -> Unit,
    range: TrendRange,
    primaryStats: TrendFieldStats?,
    backfilled: Boolean,
) {
    val direction = metric.primaryField?.goalDirection ?: TrendGoalDirection.NEUTRAL
    val shownLabel = stringResource(R.string.trend_field_shown)
    val hiddenLabel = stringResource(R.string.trend_field_hidden)
    val backfilledLabel = stringResource(R.string.trend_backfilled)
    group {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = primaryStats?.latest?.let { formatTrendValue(it, metric.safeDecimals) + metric.unit } ?: "—",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        primaryStats?.deltaFromPrevious?.let { delta ->
                            Text(
                                text = trendDeltaArrow(delta, metric.safeDecimals) + metric.unit,
                                style = MaterialTheme.typography.titleSmall,
                                color = trendDeltaColor(delta, direction),
                            )
                        }
                        primaryStats?.deltaFromSevenDays?.let { delta ->
                            Text(
                                text = stringResource(R.string.trend_summary_seven_days_short) + " " +
                                    trendDeltaArrow(delta, metric.safeDecimals) + metric.unit,
                                style = MaterialTheme.typography.labelMedium,
                                color = trendDeltaColor(delta, direction),
                            )
                        }
                    }
                    val latestAt = primaryStats?.latestAtMillis
                    if (latestAt != null) {
                        Text(
                            text = buildString {
                                append(trendMomentLabel(latestAt))
                                if (backfilled) append(" · ").append(backfilledLabel)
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
                                onClick = { TrendViewState.selectRange(item) },
                                label = { Text(trendRangeLabel(item)) },
                            )
                        }
                    }
                    if (metric.fields.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            metric.fields.forEachIndexed { index, field ->
                                val visible = field.id in visibleFieldIds
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 32.dp)
                                        .pressClickable(
                                            role = Role.Checkbox,
                                            onClickLabel = if (visible) hiddenLabel else shownLabel,
                                            onClick = { onToggleField(field.id) },
                                        )
                                        .semantics {
                                            stateDescription = if (visible) shownLabel else hiddenLabel
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                fieldColors.getValue(field.id).copy(alpha = if (visible) 1f else 0.3f),
                                            ),
                                    )
                                    Text(
                                        text = trendFieldLabel(metric, field, index),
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
                    TrendSeriesChart(
                        series = series,
                        decimals = metric.safeDecimals,
                        unit = metric.unit,
                        range = range,
                        onShowAll = { TrendViewState.selectRange(TrendRange.ALL) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                    )
                }
            }
        }
    }
}

/** 记录表头：字段名只出现这一次，数据行只放数字。 */
@Composable
private fun TrendRecordHeader(metric: TrendMetric) {
    if (metric.fields.size <= 1) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PageGutter + TrendRecordTimeColumn, end = PageGutter, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        metric.fields.forEach { field ->
            Text(
                text = trendFieldLabel(metric, field, metric.fields.indexOf(field)),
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

/** 一条记录：时间 + 各字段数值列对齐；备注有内容时才占第二行。 */
@Composable
private fun TrendRecordRow(
    metric: TrendMetric,
    entry: TrendEntry,
    zone: ZoneId,
    onClick: () -> Unit,
) {
    val backfillLabel = stringResource(R.string.trend_backfilled)
    val backfillColor = MaterialTheme.colorScheme.tertiary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressClickable(onClick = onClick)
            .padding(horizontal = PageGutter, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.width(TrendRecordTimeColumn),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (entry.isBackfilled) {
                    Canvas(
                        modifier = Modifier
                            .size(6.dp)
                            .semantics { contentDescription = backfillLabel },
                    ) {
                        drawCircle(
                            color = backfillColor,
                            radius = size.minDimension / 2f,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }
                Text(
                    text = trendTimeText(entry.atMillis, zone),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            metric.fields.forEach { field ->
                val value = metric.valueFor(entry, field)
                Text(
                    text = value?.let { formatTrendValue(it, metric.safeDecimals) } ?: "—",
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
        if (entry.note.isNotBlank()) {
            Text(
                text = entry.note,
                modifier = Modifier.padding(start = TrendRecordTimeColumn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
