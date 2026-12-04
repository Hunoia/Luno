package hunoia.luno.records.ledger

import hunoia.luno.config.model.records.LedgerEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 待补录的记账草稿（进程内一次性）。
 *
 * 「自动记账失败 → 手动记一笔」的通知把 [LedgerEntry] 交给主进程，主进程写入这里并跳到
 * 记账页；记账页消费一次即清空。放在 records 而不是 `:app`：页面只读本模块状态，
 * 不反向依赖组装根；也不进 SavedState——失败重试是一次性意图，进程重建不重放。
 */
object LedgerDraftInbox {

    private val _entry = MutableStateFlow<LedgerEntry?>(null)
    val entry: StateFlow<LedgerEntry?> = _entry.asStateFlow()

    fun request(entry: LedgerEntry) {
        _entry.value = entry
    }

    fun consume() {
        _entry.value = null
    }
}
