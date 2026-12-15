package hunoia.luno.core.data.notes

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import hunoia.luno.config.model.records.NoteSearchHit
import hunoia.luno.config.model.records.searchDisplayTitle
import hunoia.luno.config.model.records.searchExcerpt
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.data.INotesReadCallback
import hunoia.luno.data.INotesReadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 快搜快照的条数上限：个人量级足够覆盖近期笔记，同时把 Binder 事务压在 1MB 内。 */
internal const val NotesSearchSnapshotLimit = 500

/**
 * 主进程笔记快照（跨进程查询的唯一数据口径）。
 *
 * 置顶优先、按更新时间倒序（与列表同一顺序），只取未归档项；摘要由
 * `searchExcerpt()` 轻量去标记——阅读 / 列表的完整 Markdown 纯文本仍在 `:feature:notes`。
 */
internal suspend fun notesSearchSnapshot(context: Context, limit: Int): List<NoteSearchHit> {
    val config = NotesRepository.get(context).configOnce()
    return config.active
        .take(limit.coerceIn(0, NotesSearchSnapshotLimit))
        .map { note ->
            NoteSearchHit(
                id = note.id,
                title = note.searchDisplayTitle(),
                snippet = note.searchExcerpt(),
                updatedAtMillis = note.updatedAtMillis,
            )
        }
}

/**
 * 主进程笔记只读入口（AIDL）。
 *
 * 声明在 `:core:data` 的 manifest，**不加 `android:process`**，因此运行在主进程；
 * `:service` 的快搜面板 bind 到这里，笔记 Room 始终只有一个打开者。
 * 读完由客户端解绑，不 `startService`、不常驻。
 */
class NotesReadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val binder = object : INotesReadService.Stub() {
        override fun recent(limit: Int, callback: INotesReadCallback?) {
            scope.launch {
                val result = runCatching { notesSearchSnapshot(applicationContext, limit) }
                if (callback == null) return@launch
                result.fold(
                    onSuccess = { hits ->
                        val json = runCatching { JsonSerializer.encodeToString(hits) }.getOrNull()
                        if (json == null) {
                            callback.onResult(false, null, "notes snapshot encode failed")
                        } else {
                            callback.onResult(true, json, null)
                        }
                    },
                    onFailure = { error ->
                        callback.onResult(false, null, error.message ?: error.javaClass.name)
                    },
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
