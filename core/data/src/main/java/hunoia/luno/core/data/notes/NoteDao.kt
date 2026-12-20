package hunoia.luno.core.data.notes

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import hunoia.luno.config.model.records.Note
import kotlinx.coroutines.flow.Flow

/**
 * 笔记表：正文一个 TEXT 列整体存取，「大量长文」场景不做分段。
 * 删除分两级：默认归档（[setArchived]），归档页可再物理删除（[deleteById]）。
 *
 * 与记账共用同一个 Room 库（`LedgerDatabase`，architecture §11.7）：项目只保留一个
 * Room 数据库，功能模块不持有自己的持久化（§8.2）。表与 DAO 独立，事务由仓库收口。
 */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val archived: Boolean,
    val pinned: Boolean,
)

fun Note.toEntity() = NoteEntity(
    id = id,
    title = title,
    body = body,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    archived = archived,
    pinned = pinned,
)

fun NoteEntity.toModel() = Note(
    id = id,
    title = title,
    body = body,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis,
    archived = archived,
    pinned = pinned,
)

@Dao
interface NoteDao {

    /** 全量（含归档）：个人量级 ≤ 数千条，整域投影足够；分区在域模型里做。 */
    @Query("SELECT * FROM notes ORDER BY updatedAtMillis DESC")
    fun allNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY updatedAtMillis DESC")
    suspend fun allNotesOnce(): List<NoteEntity>

    @Upsert
    suspend fun upsert(note: NoteEntity)

    @Query("UPDATE notes SET archived = :archived WHERE id = :noteId")
    suspend fun setArchived(noteId: String, archived: Boolean)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :noteId")
    suspend fun setPinned(noteId: String, pinned: Boolean)

    /** 物理删除（仅归档页永久删除用）；找不到时是无操作。 */
    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteById(noteId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<NoteEntity>)

    @Query("DELETE FROM notes")
    suspend fun clear()
}
