package hunoia.luno.records.trend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import hunoia.luno.config.model.records.TrendField
import hunoia.luno.config.model.records.TrendFormulaResult
import hunoia.luno.config.model.records.TrendMetric
import hunoia.luno.config.model.records.evaluateTrendFormula
import hunoia.luno.records.R
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.theme.ListSpacing

/**
 * 记录 / 编辑 / 批量记录共用的字段输入区。
 *
 * 与 v1 的「槽位前缀」不同：每个测量字段独立，允许只填一部分；派生字段只读预览。
 * 状态留在调用方（保存按钮要用解析结果），这里只负责呈现。
 */
@Composable
internal fun TrendReadingsForm(
    metric: TrendMetric,
    texts: List<String>,
    onTextChange: (index: Int, text: String) -> Unit,
    focusRequesters: List<FocusRequester>,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val measured = metric.measuredFields
    val parsed = parseTrendFieldValues(metric, texts)
    val derivedPreviews = rememberTrendDerivedPreviews(metric, parsed)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        texts.forEachIndexed { index, text ->
            val isLast = index == texts.lastIndex
            val field = measured.getOrNull(index) ?: return@forEachIndexed
            LunoDialogField(
                value = text,
                onValueChange = { newValue -> onTextChange(index, newValue) },
                label = trendMeasuredFieldLabel(metric, index, field),
                placeholder = stringResource(R.string.trend_record_hint),
                trailing = metric.unit.takeIf { it.isNotBlank() }?.let { unit -> { Text(unit) } },
                focusRequester = focusRequesters.getOrNull(index),
                isError = trendFieldInvalid(text),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onDone() },
                    onNext = {
                        if (!isLast) runCatching { focusRequesters.getOrNull(index + 1)?.requestFocus() }
                    },
                ),
            )
        }
        if (parsed.invalid) {
            Text(
                text = stringResource(R.string.trend_record_invalid_number),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        derivedPreviews.forEach { preview ->
            val text = preview.value?.let { formatTrendValue(it, metric.safeDecimals) + metric.unit } ?: "—"
            Text(
                text = stringResource(R.string.trend_formula_preview, preview.name, text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 测量字段的展示名：自定义名优先，空名按单字段 / 第 N 个字段兜底。 */
@Composable
internal fun trendMeasuredFieldLabel(metric: TrendMetric, index: Int, field: TrendField): String = field.name.trim().ifEmpty {
    if (metric.measuredFields.size == 1) metric.name else stringResource(R.string.trend_slot_value, index + 1)
}

/** 派生字段预览：名称已按兜底规则填好，值为 null 表示当前输入还不足以求值。 */
internal data class TrendDerivedPreview(val name: String, val value: Double?)

/** 记录 / 批量记录共用：按当前解析值计算各派生字段预览。 */
@Composable
internal fun rememberTrendDerivedPreviews(
    metric: TrendMetric,
    parsed: TrendParsedValues,
): List<TrendDerivedPreview> {
    val fallbackName = stringResource(R.string.trend_field_default_derived)
    return remember(metric, parsed, fallbackName) {
        val measuredIds = metric.measuredFields.map { it.id }
        metric.derivedFields.map { field ->
            val value = parsed.values?.let { values ->
                (evaluateTrendFormula(values, field.formula, measuredIds) as? TrendFormulaResult.Ok)?.value
            }
            TrendDerivedPreview(field.name.trim().ifEmpty { fallbackName }, value)
        }
    }
}

/** 单个测量字段的输入是否非法：非空且不是有限数字。 */
internal fun trendFieldInvalid(text: String): Boolean {
    val trimmed = text.trim().replace(',', '.')
    return trimmed.isNotEmpty() && trimmed.toDoubleOrNull()?.takeIf { it.isFinite() } == null
}

/** 解析结果：values = null 表示全空；invalid = 有非空但非法的输入。 */
internal data class TrendParsedValues(
    val values: Map<String, Double>?,
    val invalid: Boolean,
)

/**
 * 把按测量字段顺序排列的文本解析成 fieldId -> 值。
 *
 * 允许部分字段为空；空白字段跳过。非空但不是合法有限数字 → invalid。
 */
internal fun parseTrendFieldValues(
    metric: TrendMetric,
    texts: List<String>,
): TrendParsedValues {
    val measured = metric.measuredFields
    val values = LinkedHashMap<String, Double>()
    var invalid = false
    texts.forEachIndexed { index, text ->
        val field = measured.getOrNull(index) ?: return@forEachIndexed
        val trimmed = text.trim().replace(',', '.')
        if (trimmed.isEmpty()) return@forEachIndexed
        val parsed = trimmed.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (parsed == null) {
            invalid = true
            return@forEachIndexed
        }
        values[field.id] = roundTrendValue(parsed, metric.safeDecimals)
    }
    return TrendParsedValues(values = values.takeIf { it.isNotEmpty() }, invalid = invalid)
}
