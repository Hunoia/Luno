package hunoia.luno.records.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hunoia.luno.records.R
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.cardSurfaceColor

/** 数字键盘单键最小高度：大字体下跟着 fontScale 长高。 */
private val AmountPadKeyMinHeight = 40.dp

/**
 * 记一笔的自绘数字键盘：4x4。
 *
 * 左三列：`1 2 3` / `4 5 6` / `7 8 9` / `再记 0 .`；右列：`⌫` / `+` / `−` / `完成`。
 * 不弹系统 IME；金额由 [LedgerEntryDraft.press] 纯 reducer 维护。
 * 长按 ⌫ 清空（与输入法习惯一致）。
 *
 * 高度随字体缩放（钳到 1.2）：键高压到 40dp，记一笔弹层底部更紧凑；
 * 键内数字用 `titleMedium`，仍放得下单行。
 */
@Composable
fun LedgerAmountPad(
    onKey: (LedgerAmountKey) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    doneEnabled: Boolean = true,
    onAgain: () -> Unit = {},
    againEnabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 1.2f)
    val keyHeight = (AmountPadKeyMinHeight * fontScale).coerceAtLeast(AmountPadKeyMinHeight)
    val gap = TileInnerPadding
    val press: (LedgerAmountKey) -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onKey(it)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(keyHeight * 4 + gap * 3),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        Column(
            modifier = Modifier.weight(3f),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            KeyRow {
                DigitKey("1", LedgerAmountKey.D1, press)
                DigitKey("2", LedgerAmountKey.D2, press)
                DigitKey("3", LedgerAmountKey.D3, press)
            }
            KeyRow {
                DigitKey("4", LedgerAmountKey.D4, press)
                DigitKey("5", LedgerAmountKey.D5, press)
                DigitKey("6", LedgerAmountKey.D6, press)
            }
            KeyRow {
                DigitKey("7", LedgerAmountKey.D7, press)
                DigitKey("8", LedgerAmountKey.D8, press)
                DigitKey("9", LedgerAmountKey.D9, press)
            }
            KeyRow {
                PadKey(
                    label = stringResource(R.string.ledger_again),
                    description = stringResource(R.string.ledger_again),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAgain()
                    },
                    enabled = againEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                DigitKey("0", LedgerAmountKey.D0, press)
                DigitKey(".", LedgerAmountKey.Dot, press, description = stringResource(R.string.ledger_key_dot))
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            PadKey(
                label = "⌫",
                description = stringResource(R.string.ledger_key_backspace),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onKey(LedgerAmountKey.Backspace)
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onKey(LedgerAmountKey.Clear)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(keyHeight),
            )
            PadKey(
                label = "+",
                description = stringResource(R.string.ledger_key_plus),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onKey(LedgerAmountKey.Plus)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(keyHeight),
            )
            PadKey(
                label = "−",
                description = stringResource(R.string.ledger_key_minus),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onKey(LedgerAmountKey.Minus)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(keyHeight),
            )
            PadKey(
                label = stringResource(R.string.ledger_done),
                description = stringResource(R.string.ledger_save),
                onClick = onDone,
                enabled = doneEnabled,
                primary = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(keyHeight),
            )
        }
    }
}

@Composable
private fun ColumnScope.KeyRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        horizontalArrangement = Arrangement.spacedBy(RowTrailingGap),
        content = content,
    )
}

@Composable
private fun RowScope.DigitKey(
    label: String,
    key: LedgerAmountKey,
    onKey: (LedgerAmountKey) -> Unit,
    description: String? = null,
) {
    PadKey(
        label = label,
        description = description ?: label,
        onClick = { onKey(key) },
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight(),
    )
}

@Composable
private fun PadKey(
    label: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(SmallShape)
            .background(if (primary) scheme.primaryContainer else cardSurfaceColor())
            .pressCombinedClickable(
                enabled = enabled,
                onClickLabel = description,
                onLongClickLabel = if (onLongClick != null) description else null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { contentDescription = description }
            .padding(horizontal = TileInnerPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = if (primary) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            // 禁用键（编辑态不可用的「再记」）降透明度，别让人以为按了没反应。
            color = (if (primary) scheme.onPrimaryContainer else scheme.onSurface)
                .copy(alpha = if (enabled) 1f else 0.38f),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
