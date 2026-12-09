package hunoia.luno.records.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.records.R
import hunoia.luno.records.todo.TodoUndoBar
import kotlinx.coroutines.delay

private const val LedgerUndoMillis = 4_000L

/**
 * 删流水的 4 秒撤销窗：主页、账户详情、搜索共用（architecture §1 单一实现）。
 *
 * 只存「最近删除的一条」：[offer] 新动作会顶掉旧动作并重新计时，[consume] 表示撤销 / 超时。
 * 计时归 [LedgerUndoHost]，状态本身不持有协程作用域。
 */
@Stable
internal class LedgerUndoState {
    var pending: LedgerEntry? by mutableStateOf(null)
        private set

    fun offer(entry: LedgerEntry) {
        pending = entry
    }

    fun consume() {
        pending = null
    }
}

@Composable
internal fun rememberLedgerUndoState(): LedgerUndoState = remember { LedgerUndoState() }

/**
 * 撤销条 + 计时：放在页面底部让位由调用方的 [modifier] 决定
 * （主页让开 dock，详情 / 搜索让开导航栏）。超时自动收起。
 */
@Composable
internal fun LedgerUndoHost(
    state: LedgerUndoState,
    onUndo: (LedgerEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pending = state.pending
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        delay(LedgerUndoMillis)
        if (state.pending === pending) state.consume()
    }
    AnimatedVisibility(
        visible = pending != null,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
        modifier = modifier,
    ) {
        if (pending != null) {
            TodoUndoBar(
                message = stringResource(R.string.ledger_deleted),
                onUndo = { onUndo(pending) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
