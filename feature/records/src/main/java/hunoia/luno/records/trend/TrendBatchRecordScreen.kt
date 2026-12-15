package hunoia.luno.records.trend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.TrendMetric
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.trendEntry
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.TrendCenter
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.sheet.LunoDateTimePickerDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * 批量记录：一屏填多个指标，一次保存只写一次盘。
 *
 * 默认只列今天还没记录的指标；可切到全部。时间整页共用一个，默认现在，可补录。
 */
@Composable
fun TrendBatchRecordScreen(
    onBack: () -> Unit,
) {
    val config by TrendCenter.trendConfig.collectAsStateWithLifecycle(initialValue = TrendCenter.latestTrendConfig())
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val today = rememberTodayEpochDay()
    var onlyPending by remember { mutableStateOf(true) }
    var atMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showTimePicker by remember { mutableStateOf(false) }
    var inputs by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }

    val metrics = remember(config, onlyPending, today, zone) {
        config.metrics.filter { metric ->
            if (!onlyPending) {
                true
            } else {
                config.entriesOf(metric.id).none { epochDayOf(it.atMillis, zone) == today }
            }
        }
    }

    fun textsFor(metric: TrendMetric): List<String> = inputs[metric.id] ?: List(metric.measuredFields.size) { "" }

    fun save() {
        val recordedAt = System.currentTimeMillis()
        if (atMillis > recordedAt + 5 * 60 * 1000L) {
            showToast(R.string.trend_record_future_time)
            return
        }
        var invalid = false
        val items = metrics.mapNotNull { metric ->
            val parsed = parseTrendFieldValues(metric, textsFor(metric))
            if (parsed.invalid) {
                invalid = true
                return@mapNotNull null
            }
            val values = parsed.values ?: return@mapNotNull null
            metric.id to trendEntry(atMillis, values, recordedAt = recordedAt)
        }
        if (invalid) {
            showToast(R.string.trend_record_invalid_number)
            return
        }
        if (items.isEmpty()) {
            showToast(R.string.trend_batch_empty)
            return
        }
        scope.launch {
            val added = TrendCenter.addEntries(items)
            showToast(if (added > 0) R.string.trend_batch_saved else R.string.trend_record_full)
            onBack()
        }
    }

    LunoPage(
        title = stringResource(R.string.trend_batch_title),
        onBack = onBack,
        actions = {
            LunoIconButton(
                icon = LunoIcons.Check,
                contentDescription = stringResource(R.string.trend_save),
                onClick = ::save,
            )
        },
    ) {
        column(bottomContentPadding = ContentBottom) {
            section {
                switchRow(
                    title = stringResource(R.string.trend_batch_only_pending),
                    checked = onlyPending,
                    onCheckedChange = { onlyPending = it },
                )
                row(
                    title = stringResource(R.string.trend_batch_time),
                    subtitle = trendDateTimeLabel(atMillis),
                    onClick = { showTimePicker = true },
                )
            }
            if (metrics.isEmpty()) {
                block {
                    EmptyState(message = stringResource(R.string.trend_batch_empty))
                }
            }
            metrics.forEach { metric ->
                section(title = metric.name) {
                    BatchMetricRows(
                        metric = metric,
                        texts = textsFor(metric),
                        onTextsChange = { inputs = inputs + (metric.id to it) },
                    )
                }
            }
        }
    }

    if (showTimePicker) {
        LunoDateTimePickerDialog(
            title = stringResource(R.string.trend_record_time_title),
            initialMillis = atMillis,
            onDismiss = { showTimePicker = false },
            onConfirm = {
                atMillis = it
                showTimePicker = false
            },
        )
    }
}

/** 单个指标的批量输入行：测量字段走页面输入行，派生字段预览留在同组说明块里。 */
@Composable
private fun LunoGroupScope.BatchMetricRows(
    metric: TrendMetric,
    texts: List<String>,
    onTextsChange: (List<String>) -> Unit,
) {
    val focusRequesters = remember(metric.id, metric.fields) {
        List(metric.measuredFields.size) { FocusRequester() }
    }
    val parsed = parseTrendFieldValues(metric, texts)
    val derivedPreviews = rememberTrendDerivedPreviews(metric, parsed)
    val measured = metric.measuredFields
    texts.forEachIndexed { index, text ->
        val isLast = index == texts.lastIndex
        val field = measured.getOrNull(index) ?: return@forEachIndexed
        val invalid = trendFieldInvalid(text)
        inputRow(
            label = trendMeasuredFieldLabel(metric, index, field),
            value = text,
            onValueChange = { value ->
                onTextsChange(texts.toMutableList().also { it[index] = value })
            },
            placeholder = stringResource(R.string.trend_record_hint),
            subtitle = if (invalid) stringResource(R.string.trend_record_invalid_number) else "",
            isError = invalid,
            focusRequester = focusRequesters.getOrNull(index),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onDone = {},
                onNext = {
                    if (!isLast) runCatching { focusRequesters.getOrNull(index + 1)?.requestFocus() }
                },
            ),
            trailing = metric.unit.takeIf { it.isNotBlank() }?.let { unit -> { Text(unit) } },
        )
    }
    if (derivedPreviews.isNotEmpty()) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter, vertical = ListItemVerticalPadding),
                    verticalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    derivedPreviews.forEach { preview ->
                        val valueText = preview.value?.let {
                            formatTrendValue(it, metric.safeDecimals) + metric.unit
                        } ?: "—"
                        Text(
                            text = stringResource(R.string.trend_formula_preview, preview.name, valueText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
