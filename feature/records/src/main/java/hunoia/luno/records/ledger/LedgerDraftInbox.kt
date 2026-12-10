package hunoia.luno.records.ledger

import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryPrefill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 待打开的记账请求：失败重试是完整条目，打开记一笔允许金额缺省。 */
sealed interface LedgerDraftRequest {
    data class Retry(val entry: LedgerEntry) : LedgerDraftRequest

    data class Open(val prefill: LedgerEntryPrefill) : LedgerDraftRequest
}

/**
 * 待补录 / 待打开的记账草稿（进程内一次性）。
 *
 * - 「自动记账失败 → 手动记一笔」通知把 [LedgerEntry] 交给主进程，转入录弹层重试；
 * - 识别规则选了「打开记一笔」时，胶囊 / 通知确认把 [LedgerEntryPrefill] 交过来，
 *   金额、分类、账户都可以留到录入页再补。
 *
 * 放在 records 而不是 `:app`：页面只读本模块状态，不反向依赖组装根；
 * 也不进 SavedState——失败重试是一次性意图，进程重建不重放。
 */
object LedgerDraftInbox {

    private val _request = MutableStateFlow<LedgerDraftRequest?>(null)
    val request: StateFlow<LedgerDraftRequest?> = _request.asStateFlow()

    fun request(entry: LedgerEntry) {
        _request.value = LedgerDraftRequest.Retry(entry)
    }

    fun request(prefill: LedgerEntryPrefill) {
        _request.value = LedgerDraftRequest.Open(prefill)
    }

    fun consume() {
        _request.value = null
    }
}
