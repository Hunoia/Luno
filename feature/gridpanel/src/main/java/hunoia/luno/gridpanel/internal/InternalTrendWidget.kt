package hunoia.luno.gridpanel.internal

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryWidgetParams
import hunoia.luno.config.model.records.entryFieldStats
import hunoia.luno.config.model.records.samplesFor
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.gridpanel.LocalGridPanelClose
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.geometry.ItemCorner
import hunoia.luno.gridpanel.ui.gridPanelOnCardColor
import hunoia.luno.records.EntryExtras
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.records.trend.TrendMiniChart
import hunoia.luno.records.trend.formatTrendDelta
import hunoia.luno.records.trend.formatTrendValue
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.theme.containerShape
import hunoia.luno.ui.theme.toColor
import hunoia.luno.records.R as RecordsR

internal fun parseTrendWidgetParams(params: String?): EntryWidgetParams? {
    if (params.isNullOrBlank()) return null
    return runCatching { JsonSerializer.decodeFromString<EntryWidgetParams>(params) }.getOrNull()
}

/**
 * 记数记录项面板部件：标题进详情，主体直接快速记录。
 *
 * 一个实例绑定一个记数记录项（params 存 [EntryWidgetParams]）；被删 / 未配置时
 * 显示空态，面板里还有其他记录项则可点击原位重选。
 */
@Composable
internal fun TrendWidgetCell(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    params: String? = null,
    onReconfigure: (() -> Unit)? = null,
) {
    val config by EntryCenter.config.collectAsState(initial = EntryCenter.latestConfig())
    val entry = config.entryById(parseTrendWidgetParams(params)?.entryId.orEmpty())?.takeIf { it.form == EntryForm.NUMBER }
    val onCard = gridPanelOnCardColor
    if (entry == null) {
        EmptyTrendCell(
            modifier = modifier,
            configHasMetrics = config.entries.any { it.form == EntryForm.NUMBER },
            enabled = enabled,
            onReconfigure = onReconfigure,
        )
        return
    }
    val events = config.eventsOf(entry.id)
    val primary = entry.effectiveFields.firstOrNull { it.isMeasured }
    val samples = primary?.let { entry.samplesFor(events, it) }.orEmpty()
    val stats = primary?.let {
        entryFieldStats(
            samples = samples,
            target = it.target,
            direction = it.goalDirection,
            todayEpochDay = java.time.LocalDate.now().toEpochDay(),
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
 * 空态：无记数记录项或指向记录项被删。
 */
@Composable
private fun EmptyTrendCell(
    modifier: Modifier,
    configHasMetrics: Boolean,
    enabled: Boolean,
    onReconfigure: (() -> Unit)?,
) {
    val onCard = gridPanelOnCardColor
    val clickable = enabled && configHasMetrics && onReconfigure != null
    val hint = stringResource(R.string.grid_panel_trend_missing_reselect)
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
                    clickable -> R.string.grid_panel_trend_missing_reselect
                    configHasMetrics -> R.string.grid_panel_trend_missing
                    else -> R.string.grid_panel_trend_empty
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = onCard,
            textAlign = TextAlign.Center,
        )
    }
}
