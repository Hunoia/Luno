package hunoia.luno.core.data.ledger

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerWritePort
import hunoia.luno.config.model.records.LedgerWriteResult
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.data.ILedgerWriteCallback
import hunoia.luno.data.ILedgerWriteService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * [LedgerWritePort] 的进程感知实现。
 *
 * - 主进程：直接写 [LedgerRepository]（Room 的 Flow 原生刷新）。
 * - `:service`：bind 主进程 [LedgerWriteService]，3s 超时；失败返回 [LedgerWriteResult.Failure]，
 *   由调用方发重试通知，不静默丢。
 */
class LedgerWriteClient(private val context: Context) : LedgerWritePort {

    private val appContext = context.applicationContext
    private val inMainProcess: Boolean by lazy {
        runCatching { Application.getProcessName() == appContext.packageName }.getOrDefault(true)
    }

    override suspend fun record(entry: LedgerEntry, idempotencyKey: String?): LedgerWriteResult {
        if (inMainProcess) {
            return writeLedgerEntry(LedgerRepository.get(appContext), entry)
        }
        val entryJson = runCatching { JsonSerializer.encodeToString(entry) }
            .getOrElse { return LedgerWriteResult.Failure("ledger encode failed") }
        return callService { service, callback ->
            service.writeEntry(entryJson, idempotencyKey, callback)
        }
    }

    override suspend fun undo(entryId: String): Boolean {
        if (inMainProcess) {
            return runCatching {
                LedgerRepository.get(appContext).deleteEntry(entryId)
                true
            }.getOrDefault(false)
        }
        return callService { service, callback ->
            service.deleteEntry(entryId, callback)
        } is LedgerWriteResult.Success
    }

    /**
     * 绑定主进程写服务并等待一次回调。
     *
     * 超时/绑定失败都返回 Failure；回调晚到会被 [CompletableDeferred] 丢弃。
     * 无论成功失败都在 finally 解绑，避免把主进程钉在绑定态。
     */
    private suspend fun callService(
        call: (ILedgerWriteService, ILedgerWriteCallback) -> Unit,
    ): LedgerWriteResult {
        val result = CompletableDeferred<LedgerWriteResult>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val service = ILedgerWriteService.Stub.asInterface(binder)
                val callback = object : ILedgerWriteCallback.Stub() {
                    override fun onResult(ok: Boolean, entryId: String?, error: String?) {
                        result.complete(
                            if (ok) {
                                LedgerWriteResult.Success(entryId.orEmpty())
                            } else {
                                LedgerWriteResult.Failure(error ?: "ledger write failed")
                            },
                        )
                    }
                }
                runCatching { call(service, callback) }
                    .onFailure { result.complete(LedgerWriteResult.Failure(it.message ?: "ledger call failed")) }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                result.complete(LedgerWriteResult.Failure("ledger write service disconnected"))
            }

            override fun onBindingDied(name: ComponentName?) {
                result.complete(LedgerWriteResult.Failure("ledger write service binding died"))
            }
        }
        val bound = runCatching {
            appContext.bindService(
                Intent(appContext, LedgerWriteService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
        if (!bound) return LedgerWriteResult.Failure("ledger write service bind failed")

        return try {
            withTimeout(BindTimeoutMillis) { result.await() }
        } catch (_: TimeoutCancellationException) {
            LedgerWriteResult.Failure("ledger write service timeout")
        } finally {
            runCatching { appContext.unbindService(connection) }
        }
    }

    private companion object {
        const val BindTimeoutMillis = 3_000L
    }
}
