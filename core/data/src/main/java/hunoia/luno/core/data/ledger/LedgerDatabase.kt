package hunoia.luno.core.data.ledger

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.JournalMode
import androidx.room.Upsert
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.core.data.notes.NoteDao
import hunoia.luno.core.data.notes.NoteEntity
import kotlinx.coroutines.flow.Flow

/** 记账条目表。金额以「分」存（Long），日期 epochDay，见 [LedgerEntry]。 */
@Entity(tableName = "ledger_entries")
data class LedgerEntryEntity(
    @PrimaryKey val id: String,
    val kind: LedgerEntryKind,
    val direction: LedgerDirection,
    val amountMinor: Long,
    val categoryId: String,
    val accountId: String,
    val transferAccountId: String?,
    val occurredEpochDay: Long,
    val createdAtMillis: Long,
    val note: String,
    val sourceKey: String?,
)

/** 分类 / 账户定义表（同形态共表，kind 区分）。常规删除走归档；已归档账户可删除定义，流水保留。 */
@Entity(tableName = "ledger_definitions")
data class LedgerDefinitionEntity(
    @PrimaryKey val id: String,
    val kind: LedgerDefinitionKind,
    val name: String,
    val iconKey: String,
    val sortOrder: Int,
    val archived: Boolean,
    val direction: LedgerDirection?,
    val accountType: LedgerAccountType?,
    val openingBalanceMinor: Long,
)

fun LedgerEntry.toEntity() = LedgerEntryEntity(
    id = id,
    kind = kind,
    direction = direction,
    amountMinor = amountMinor,
    categoryId = categoryId,
    accountId = accountId,
    transferAccountId = transferAccountId,
    occurredEpochDay = occurredEpochDay,
    createdAtMillis = createdAtMillis,
    note = note,
    sourceKey = sourceKey,
)

fun LedgerEntryEntity.toModel() = LedgerEntry(
    id = id,
    kind = kind,
    direction = direction,
    amountMinor = amountMinor,
    categoryId = categoryId,
    accountId = accountId,
    transferAccountId = transferAccountId,
    occurredEpochDay = occurredEpochDay,
    createdAtMillis = createdAtMillis,
    note = note,
    sourceKey = sourceKey,
)

fun LedgerDefinition.toEntity() = LedgerDefinitionEntity(
    id = id,
    kind = kind,
    name = name,
    iconKey = iconKey,
    sortOrder = sortOrder,
    archived = archived,
    direction = direction,
    accountType = accountType,
    openingBalanceMinor = openingBalanceMinor,
)

fun LedgerDefinitionEntity.toModel() = LedgerDefinition(
    id = id,
    kind = kind,
    name = name,
    iconKey = iconKey,
    sortOrder = sortOrder,
    archived = archived,
    direction = direction,
    accountType = accountType,
    openingBalanceMinor = openingBalanceMinor,
)

@Dao
interface LedgerDao {

    // ---------- 条目 ----------

    /** 指定月份（含首尾 epochDay）的条目，按「日期倒序 + 录入时间倒序」稳定排序。 */
    @Query(
        """
        SELECT * FROM ledger_entries
        WHERE occurredEpochDay BETWEEN :startDay AND :endDay
        ORDER BY occurredEpochDay DESC, createdAtMillis DESC
        """,
    )
    fun entriesInRange(startDay: Long, endDay: Long): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries ORDER BY occurredEpochDay DESC, createdAtMillis DESC")
    fun allEntries(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries ORDER BY occurredEpochDay DESC, createdAtMillis DESC")
    suspend fun allEntriesOnce(): List<LedgerEntryEntity>

    @Upsert
    suspend fun upsertEntry(entry: LedgerEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<LedgerEntryEntity>)

    @Query("DELETE FROM ledger_entries WHERE id = :entryId")
    suspend fun deleteEntry(entryId: String)

    @Query("DELETE FROM ledger_entries")
    suspend fun clearEntries()

    // ---------- 定义 ----------

    @Query("SELECT * FROM ledger_definitions ORDER BY kind, sortOrder")
    fun allDefinitions(): Flow<List<LedgerDefinitionEntity>>

    @Query("SELECT * FROM ledger_definitions ORDER BY kind, sortOrder")
    suspend fun allDefinitionsOnce(): List<LedgerDefinitionEntity>

    @Upsert
    suspend fun upsertDefinition(definition: LedgerDefinitionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDefinitions(definitions: List<LedgerDefinitionEntity>)

    @Query("UPDATE ledger_definitions SET archived = :archived WHERE id = :definitionId")
    suspend fun setDefinitionArchived(definitionId: String, archived: Boolean)

    /** 物理删除定义：只允许已归档行（账户删除入口在资产页，分类不走这里）。 */
    @Query("DELETE FROM ledger_definitions WHERE id = :definitionId AND archived = 1")
    suspend fun deleteDefinition(definitionId: String)

    @Query("DELETE FROM ledger_definitions")
    suspend fun clearDefinitions()

    @Query("SELECT COUNT(*) FROM ledger_definitions")
    suspend fun definitionCount(): Int
}

/**
 * 记录数据库（schema v4：记账 v2 + 笔记 v2 置顶）。**项目唯一的 Room 数据库**
 * （`RecordsStorageBoundaryTest` 守）：记账跨进程写入经 AIDL 写入口，笔记只在主进程读写。
 */
@Database(
    entities = [LedgerEntryEntity::class, LedgerDefinitionEntity::class, NoteEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    abstract fun noteDao(): NoteDao

    companion object {
        const val NAME = "ledger.db"

        @Volatile
        private var instance: LedgerDatabase? = null

        /** 共享实例：记账仓库 / 笔记仓库 / 备份链路都从这里取同一个库。 */
        fun get(context: Context): LedgerDatabase = instance ?: synchronized(this) {
            instance ?: run {
                val db = Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    NAME,
                )
                    // 开发期重建：schema 变化直接清库，不做历史迁移（architecture §11.2）。
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    // 跨进程写入口（AIDL）只在主进程落库；WAL 显式打开，给备份/读并发留余量。
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                db.also { instance = it }
            }
        }
    }
}
