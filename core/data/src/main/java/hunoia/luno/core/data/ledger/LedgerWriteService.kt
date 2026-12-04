package hunoia.luno.core.data.ledger

import android.app.Service
import android.content.Intent
import android.os.IBinder
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.data.ILedgerWriteCallback
import hunoia.luno.data.ILedgerWriteService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 主进程记账写入口（AIDL）。
 *
 * 声明在 `:core:data` 的 manifest，**不加 `android:process`**，因此运行在主进程；
 * `:service` 里的识别器 bind 到这里，保证 Room 始终只有一个写者。
 * 写完由客户端解绑，不 `startService`、不常驻。
 */
class LedgerWriteService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { LedgerRepository.get(applicationContext) }

    private val binder = object : ILedgerWriteService.Stub() {
        override fun writeEntry(entryJson: String, idempotencyKey: String?, callback: ILedgerWriteCallback?) {
            scope.launch {
                val entry = runCatching { JsonSerializer.decodeFromString<LedgerEntry>(entryJson) }.getOrNull()
                val result = if (entry == null) {
                    hunoia.luno.config.model.records.LedgerWriteResult.Failure("ledger entry decode failed")
                } else {
                    writeLedgerEntry(repository, entry)
                }
                if (callback == null) return@launch
                when (result) {
                    is hunoia.luno.config.model.records.LedgerWriteResult.Success ->
                        callback.onResult(true, result.entryId, null)

                    is hunoia.luno.config.model.records.LedgerWriteResult.Failure ->
                        callback.onResult(false, null, result.reason)
                }
            }
        }

        override fun deleteEntry(entryId: String, callback: ILedgerWriteCallback?) {
            scope.launch {
                val result = runCatching { repository.deleteEntry(entryId) }
                if (callback == null) return@launch
                result.fold(
                    onSuccess = { callback.onResult(true, entryId, null) },
                    onFailure = { callback.onResult(false, null, it.message ?: "ledger delete failed") },
                )
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
