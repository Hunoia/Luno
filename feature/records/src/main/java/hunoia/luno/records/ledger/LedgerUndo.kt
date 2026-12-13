package hunoia.luno.records.ledger

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.records.R
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.LunoUndoState
import hunoia.luno.ui.component.feedback.rememberLunoUndoState

/**
 * 删流水的 4 秒撤销窗：主页、账户详情、搜索共用（architecture §1 单一实现）。
 *
 * 只存「最近删除的一条」：[LunoUndoState.offer] 新动作会顶掉旧动作并重新计时，
 * [LunoUndoState.consume] 表示撤销 / 超时。计时与出入场归 [LunoUndoHost]。
 */
@Composable
internal fun rememberLedgerUndoState(): LunoUndoState<LedgerEntry> = rememberLunoUndoState()

/**
 * 撤销条 + 计时：放在页面底部让位由调用方的 [modifier] 决定
 * （主页让开 dock，详情 / 搜索让开导航栏）。超时自动收起。
 */
@Composable
internal fun LedgerUndoHost(
    state: LunoUndoState<LedgerEntry>,
    onUndo: (LedgerEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    LunoUndoHost(
        state = state,
        actionLabel = stringResource(R.string.todo_undo_action),
        message = { stringResource(R.string.ledger_deleted) },
        onUndo = onUndo,
        modifier = modifier,
    )
}
