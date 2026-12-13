package hunoia.luno.ui.component.feedback

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ElevationMedium
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.TileInnerPadding
import kotlinx.coroutines.delay

/** 撤销条停留时长：动作已即时生效，撤销窗只负责兜底。 */
const val UndoBarTimeoutMillis = 4_000L

/** 撤销条左内边距：比右端（按钮内边距已够）宽一点，文案不贴边。 */
private val UndoBarStartPadding = 20.dp

/**
 * 撤销条状态：只保存「最近一次可撤销动作」，新动作顶掉旧动作并重新计时。
 *
 * 计时归 [LunoUndoHost]：状态本身不持有协程作用域，页面销毁即随之丢弃。
 * 同一时刻只有一条撤销条，所以状态只存单个值而不是队列。
 */
@Stable
class LunoUndoState<T> internal constructor() {
    var pending: T? by mutableStateOf(null)
        private set

    fun offer(action: T) {
        pending = action
    }

    fun consume() {
        pending = null
    }
}

/** 记住一份撤销状态；[T] 是动作载荷（文案 + 恢复回调由调用方自己带）。 */
@Composable
fun <T> rememberLunoUndoState(): LunoUndoState<T> = remember { LunoUndoState() }

/**
 * 撤销条宿主：计时、出入场与「最后一条内容」保留都收在这里。
 *
 * 动作执行后调用 [LunoUndoState.offer]，超时自动收起；[onUndo] 只负责恢复数据，
 * 收起状态由本组件做（避免每个页面各写一遍 `undo = null`）。
 *
 * 退出动画期间状态已经清空，必须用 `shown` 留住最后一条：否则读 `pending` 会得到 null，
 * 退场变成「空盒子滑出」（笔记 / 记账页曾各有一份这样的实现）。
 */
@Composable
fun <T> LunoUndoHost(
    state: LunoUndoState<T>,
    actionLabel: String,
    message: @Composable (T) -> String,
    onUndo: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pending = state.pending
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        delay(UndoBarTimeoutMillis)
        if (state.pending === pending) state.consume()
    }
    AnimatedVisibility(
        visible = pending != null,
        enter = fadeIn(tween(MotionSubtle)) + slideInVertically(tween(MotionSubtle)) { it / 2 },
        exit = fadeOut(tween(MotionSubtle)) + slideOutVertically(tween(MotionSubtle)) { it / 2 },
        modifier = modifier,
    ) {
        var shown by remember { mutableStateOf(pending) }
        LaunchedEffect(pending) {
            if (pending != null) shown = pending
        }
        shown?.let { action ->
            LunoUndoBar(
                message = message(action),
                actionLabel = actionLabel,
                onAction = {
                    onUndo(action)
                    if (state.pending === action) state.consume()
                },
            )
        }
    }
}

/**
 * 撤销条本体：一行结果文案 + [撤销] 动作，浮在内容层底部（对齐与让位由调用方 modifier 决定）。
 *
 * 只做呈现，不持有计时；需要「4 秒后自动消失」的页面用 [LunoUndoHost]。
 */
@Composable
fun LunoUndoBar(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CapsuleShape,
        color = scheme.inverseSurface,
        shadowElevation = ElevationMedium,
    ) {
        Row(
            modifier = Modifier.padding(
                start = UndoBarStartPadding,
                end = CardInnerSpacing,
                top = TileInnerPadding,
                bottom = TileInnerPadding,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.inverseOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(CardInnerSpacing))
            PressTextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = RowLeadingGap, vertical = CardInnerSpacing),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.inversePrimary,
                )
            }
        }
    }
}
