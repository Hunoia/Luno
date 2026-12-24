package hunoia.luno.notes

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.NoteConfig
import hunoia.luno.config.model.records.normalized
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
import java.util.UUID

/**
 * 笔记域门面（笔记 tab / 编辑页 / 记录中心聚合卡的唯一入口）。
 *
 * 笔记是应用内数据变更（配置写入），走 domain 门面写回；
 * 不走 Dispatcher / SurfaceDispatch（architecture §1.3 配置写入不是 Action）。
 * 存储与记账共用项目唯一的 Room 库（architecture §11.7）：主进程独占，基础版没有 `:service` 写入方。
 */
object NotesCenter {

    @Volatile
    private var latest: NoteConfig? = null

    /** 域投影：全量笔记（含归档），分区在 [NoteConfig] 里做。 */
    val config: Flow<NoteConfig> = ConfigProvider.notesRepository.config.onEach { latest = it }

    /** 返回最近一次真实配置：避免返回上一页那一帧闪空态（空库只是首次订阅前的兜底）。 */
    fun latestConfig(): NoteConfig = latest ?: NoteConfig()

    suspend fun getConfig(): NoteConfig = ConfigProvider.notesRepository.configOnce()

    suspend fun noteById(noteId: String): Note? = getConfig().noteById(noteId)

    /**
     * 保存一条笔记（[noteId] 为空 = 新建）。返回落库后的笔记；内容全空时不落库，返回 null。
     *
     * 时间戳与归一化只在这里做：新建时 `createdAt = updatedAt = now`，
     * 已有笔记保留 `createdAt`、刷新 `updatedAt`。保存重试（同 id）幂等。
     */
    suspend fun saveNote(noteId: String?, title: String, body: String): Note? {
        val now = System.currentTimeMillis()
        val current = getConfig()
        val existing = noteId?.let { current.noteById(it) }
        val draft = existing?.copy(title = title, body = body, updatedAtMillis = now)
            ?: Note(
                id = UUID.randomUUID().toString(),
                title = title,
                body = body,
                createdAtMillis = now,
                updatedAtMillis = now,
            )
        val note = draft.normalized()
        // 标题 / 正文都归一化为空才拒写；Markdown 标记本身（如 `#`）算有内容。
        if (note.body.isEmpty() && note.title.isEmpty()) return null
        if (current.withNote(note) == null) return null
        ConfigProvider.notesRepository.upsert(note)
        return note
    }

    /** 归档 / 恢复；找不到时是 no-op（幂等，撤销条重放安全）。 */
    suspend fun setArchived(noteId: String, archived: Boolean) = ConfigProvider.notesRepository.setArchived(noteId, archived)

    /** 置顶 / 取消置顶；找不到时是 no-op（幂等）。 */
    suspend fun setPinned(noteId: String, pinned: Boolean) = ConfigProvider.notesRepository.setPinned(noteId, pinned)

    /**
     * 物理删除一条归档笔记；找不到时是 no-op（幂等）。
     *
     * 只由归档页在二次确认后调用。默认列表的「删除」仍是归档（[setArchived]），
     * 保持「归档可恢复」的一级安全网。
     */
    suspend fun delete(noteId: String) = ConfigProvider.notesRepository.delete(noteId)
}
