package hunoia.luno.core.data.notes

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import hunoia.luno.config.model.records.NoteSearchHit
import hunoia.luno.config.model.records.NotesReadPort
import hunoia.luno.config.model.records.NotesReadResult
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.data.INotesReadCallback
import hunoia.luno.data.INotesReadService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * [NotesReadPort] 的进程感知实现。
 *
 * - 主进程：直接读 [NotesRepository]（快照函数与 [NotesReadService] 共用同一口径）。
 * - `:service`：bind 主进程 [NotesReadService]，3s 超时；失败返回 [NotesReadResult.Failure]，
 *   由调用方留因，不静默丢、不无限等待（architecture §12.1）。
 */
class NotesReadClient(private val context: Context) : NotesReadPort {

    private val appContext = context.applicationContext
    private val inMainProcess: Boolean by lazy {
        runCatching { Application.getProcessName() == appContext.packageName }.getOrDefault(true)
    }

    override suspend fun recent(limit: Int): NotesReadResult {
        if (inMainProcess) {
            return runCatching { NotesReadResult.Success(notesSearchSnapshot(appContext, limit)) }
                .getOrElse { NotesReadResult.Failure(it.message ?: "notes snapshot failed") }
        }
        return callService(limit)
    }

    /** 绑定主进程只读服务并等待一次回调；超时 / 断开都返回带因失败，finally 一律解绑。 */
    private suspend fun callService(limit: Int): NotesReadResult {
        val result = CompletableDeferred<NotesReadResult>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val service = INotesReadService.Stub.asInterface(binder)
                val callback = object : INotesReadCallback.Stub() {
                    override fun onResult(ok: Boolean, notesJson: String?, error: String?) {
                        val value = if (!ok) {
                            NotesReadResult.Failure(error ?: "notes snapshot failed")
                        } else {
                            val decoded = runCatching {
                                JsonSerializer.decodeFromString<List<NoteSearchHit>>(notesJson.orEmpty())
                            }.getOrNull()
                            if (decoded == null) {
                                NotesReadResult.Failure("notes snapshot decode failed")
                            } else {
                                NotesReadResult.Success(decoded)
                            }
                        }
                        result.complete(value)
                    }
                }
                runCatching { service.recent(limit, callback) }
                    .onFailure { result.complete(NotesReadResult.Failure(it.message ?: "notes call failed")) }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                result.complete(NotesReadResult.Failure("notes read service disconnected"))
            }

            override fun onBindingDied(name: ComponentName?) {
                result.complete(NotesReadResult.Failure("notes read service binding died"))
            }
        }
        val bound = runCatching {
            appContext.bindService(
                Intent(appContext, NotesReadService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
        if (!bound) return NotesReadResult.Failure("notes read service bind failed")

        return try {
            withTimeout(BindTimeoutMillis) { result.await() }
        } catch (_: TimeoutCancellationException) {
            NotesReadResult.Failure("notes read service timeout")
        } finally {
            runCatching { appContext.unbindService(connection) }
        }
    }

    private companion object {
        const val BindTimeoutMillis = 3_000L
    }
}
