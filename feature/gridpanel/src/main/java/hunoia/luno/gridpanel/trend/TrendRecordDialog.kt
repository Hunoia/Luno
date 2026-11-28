package hunoia.luno.gridpanel.trend

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.TrendMetric
import hunoia.luno.gridpanel.R
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.component.sheet.SheetActionButtons
import hunoia.luno.ui.theme.ListSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * 快速记录：只输数值，时间固定为「点保存那一刻」。
 *
 * 不提供日期 / 时间选择器 —— 趋势记录是「此刻的实测值」，补录会让曲线失真；
 * 录错只能编辑数值，时间不可改。
 *
 * 一条记录是一组读数（见 [TrendMetric.valueNames]）：读数必须是槽位的**前缀**，
 * 中间留空而后面有值时不可保存（否则 `#2` 这种占位符会指错槽位）。
 *
 * [onSave] 回传的 [atMillis] 由本面板在**打开时**捕获，与顶部显示的时间标签同源：
 * 调用方不得自己再取一次 `System.currentTimeMillis()`，否则面板开着慢慢输的几分钟
 * 会让「显示 09:00、落盘 09:07」，图表上的点也偏到真实记录时间之后。
 *
 * 形态是 **AnchoredDialog 输入弹窗**（N 槽位数值表单不是 sheet）：居中卡片、
 * 打开即弹键盘、IME Done 等同保存。
 */
@Composable
fun TrendRecordDialog(
    metric: TrendMetric,
    onDismiss: () -> Unit,
    onSave: (readings: List<Double>, atMillis: Long) -> Unit,
) {
    val slotCount = metric.valueCount
    val atMillis = remember { System.currentTimeMillis() }
    val texts = remember(metric.id, slotCount) {
        mutableStateOf(List(slotCount) { "" })
    }
    val focusRequesters = remember(slotCount) { List(slotCount) { FocusRequester() } }
    val timeLabel = remember(atMillis) {
        Instant.ofEpochMilli(atMillis)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()))
    }
    val readings = parseTrendReadings(texts.value, metric.safeDecimals)

    AnchoredDialog(
        onDismiss = onDismiss,
        imeAutoShow = true,
    ) { dismiss ->
        fun submitAndClose() {
            if (readings == null) return
            onSave(readings, atMillis)
            dismiss()
        }

        LaunchedEffect(Unit) {
            runCatching { focusRequesters.first().requestFocus() }
        }

        Text(
            text = stringResource(R.string.trend_record_title, metric.name),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.trend_record_now, timeLabel),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TrendReadingsForm(
            metric = metric,
            texts = texts.value,
            onTextChange = { index, newValue ->
                texts.value = texts.value.toMutableList().also { it[index] = newValue }
            },
            focusRequesters = focusRequesters,
            onDone = ::submitAndClose,
            // 键盘弹起后可用高度只剩半屏：槽位多时表单自己滚，动作区始终留在卡片内。
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        )
        SheetActionButtons(
            onDismiss = dismiss,
            onConfirm = ::submitAndClose,
            confirmLabel = stringResource(R.string.trend_record_save),
            confirmEnabled = readings != null,
        )
    }
}

/** 第 [index] 个读数槽位的展示名；未命名时回落「值 N」。调用方已有行数 / 槽位判断，这里不再按单值指标返回空串。 */
@Composable
fun trendSlotLabel(metric: TrendMetric, index: Int): String = metric.valueNames.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() }
    ?: stringResource(R.string.trend_slot_value, index + 1)

/**
 * 把各槽位文本解析成**前缀**读数。
 *
 * - 全空 → null（没有可保存的内容）。
 * - 末尾连续空槽位 → 裁掉，返回更短的读数列表。
 * - 中间空、后面有值 → null（不可保存：`#n` 占位符会指错槽位）。
 *
 * 解析成功的读数一律按指标小数位四舍五入，与保存口径一致。
 */
fun parseTrendReadings(texts: List<String>, decimals: Int): List<Double>? {
    val parsed = texts.map { text ->
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    }
    val lastNonNull = parsed.indexOfLast { it != null }
    if (lastNonNull < 0) return null
    for (i in 0..lastNonNull) {
        if (parsed[i] == null) return null
    }
    return parsed.take(lastNonNull + 1).map { roundTrendValue(it!!, decimals) }
}
