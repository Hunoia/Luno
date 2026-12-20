package hunoia.luno.core.data.notes

import android.content.Context
import androidx.room.withTransaction
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.NoteConfig
import hunoia.luno.core.data.ledger.LedgerDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 笔记仓库：Room 的唯一访问口。上层（NotesCenter / 备份）不直接碰 DAO。
 *
 * 与记账共用项目唯一的 Room 库（[LedgerDatabase]，architecture §11.7）；表与 DAO 在本包，
 * 备份域独立投影：`NOTES` 恢复整域覆盖，`resetAll` 回空库。
 */
class NotesRepository private constructor(private val db: LedgerDatabase) {

    private val dao = db.noteDao()

    /** 域投影：全量笔记（含归档）。 */
    val config: Flow<NoteConfig> = dao.allNotes().map { entities ->
        NoteConfig(notes = entities.map { it.toModel() })
    }

    suspend fun configOnce(): NoteConfig = NoteConfig(notes = dao.allNotesOnce().map { it.toModel() })

    /** 新增 / 覆盖一条；id 相同即幂等（保存重试依赖这一点）。 */
    suspend fun upsert(note: Note) = dao.upsert(note.toEntity())

    suspend fun setArchived(noteId: String, archived: Boolean) = dao.setArchived(noteId, archived)

    suspend fun setPinned(noteId: String, pinned: Boolean) = dao.setPinned(noteId, pinned)

    /** 物理删除一条笔记（归档页永久删除）；找不到时是无操作。 */
    suspend fun delete(noteId: String) = dao.deleteById(noteId)

    /** 备份恢复：整域覆盖（先清后写，事务性由调用方 rollback 兜底）。 */
    suspend fun replaceAll(config: NoteConfig) {
        db.withTransaction {
            dao.clear()
            dao.insertAll(config.notes.map { it.toEntity() })
        }
    }

    /** 整域清空（resetAll 用）：笔记没有种子，回到空库。 */
    suspend fun resetAll() = dao.clear()

    companion object {
        @Volatile
        private var instance: NotesRepository? = null

        fun get(context: Context): NotesRepository = instance ?: synchronized(this) {
            instance ?: run {
                // 共享记录数据库（记账 + 笔记）：实例与建库参数在 [LedgerDatabase.get] 收口。
                NotesRepository(LedgerDatabase.get(context)).also { instance = it }
            }
        }
    }
}
