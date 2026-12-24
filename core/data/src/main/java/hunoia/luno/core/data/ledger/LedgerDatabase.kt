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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.LedgerRecurrence
import hunoia.luno.core.data.entries.EntryDao
import hunoia.luno.core.data.entries.EntryEntity
import hunoia.luno.core.data.entries.EntryEventEntity
import hunoia.luno.core.data.notes.NoteDao
import hunoia.luno.core.data.notes.NoteEntity
import hunoia.luno.core.domain.JsonSerializer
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

/** 周期记账规则表：id + 整条规则 JSON（与记录项 EntryEntity 同形，schema 只加表无迁移旧数据风险）。 */
@Entity(tableName = "ledger_recurrences")
data class LedgerRecurrenceEntity(
    @PrimaryKey val id: String,
    val spec: String,
)

fun LedgerRecurrence.toEntity() = LedgerRecurrenceEntity(
    id = id,
    spec = JsonSerializer.globalJson.encodeToString(LedgerRecurrence.serializer(), this),
)

fun LedgerRecurrenceEntity.toModel(): LedgerRecurrence? = runCatching { JsonSerializer.globalJson.decodeFromString(LedgerRecurrence.serializer(), spec) }.getOrNull()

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

    // ---------- 周期记账规则 ----------

    @Query("SELECT * FROM ledger_recurrences ORDER BY rowid")
    fun allRecurrences(): Flow<List<LedgerRecurrenceEntity>>

    @Query("SELECT * FROM ledger_recurrences ORDER BY rowid")
    suspend fun allRecurrencesOnce(): List<LedgerRecurrenceEntity>

    @Upsert
    suspend fun upsertRecurrence(recurrence: LedgerRecurrenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecurrences(recurrences: List<LedgerRecurrenceEntity>)

    @Query("DELETE FROM ledger_recurrences WHERE id = :recurrenceId")
    suspend fun deleteRecurrence(recurrenceId: String)

    @Query("DELETE FROM ledger_recurrences")
    suspend fun clearRecurrences()

    @Query("SELECT id FROM ledger_entries")
    suspend fun allEntryIdsOnce(): List<String>
}

/**
 * 记录数据库（schema v5：记账 v2 + 笔记 v2 置顶 + 统一记录项 / 事件）。**项目唯一的 Room 数据库**
 * （`RecordsStorageBoundaryTest` 守）：记账跨进程写入经 AIDL 写入口，笔记只在主进程读写。
 */
@Database(
    entities = [
        LedgerEntryEntity::class,
        LedgerDefinitionEntity::class,
        LedgerRecurrenceEntity::class,
        NoteEntity::class,
        EntryEntity::class,
        EntryEventEntity::class,
    ],
    version = 9,
    exportSchema = false,
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    abstract fun noteDao(): NoteDao

    abstract fun entryDao(): EntryDao

    companion object {
        const val NAME = "ledger.db"

        /**
         * v4 → v5：只加表（统一记录项 `entries` + 事件 `entry_events`），不破坏记账 / 笔记旧表。
         *
         * 记账流水与笔记共用这个库，**不能用破坏性重建**（清库会连记账数据一起清掉）。
         * 新表结构与 `EntryEntity` / `EntryEventEntity` 的 Room 生成表一致。
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `entries` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `form` TEXT NOT NULL,
                        `target` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `spec` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `entry_events` (
                        `id` TEXT NOT NULL,
                        `entryId` TEXT NOT NULL,
                        `ts` INTEGER NOT NULL,
                        `day` INTEGER NOT NULL,
                        `value` REAL,
                        `valuesJson` TEXT,
                        `text` TEXT,
                        `tagsJson` TEXT,
                        `note` TEXT,
                        `recordedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * v5 → v6：给事件表补索引（`EntryEventEntity` 的 `indices`）。
         *
         * `entry_events` 允许单记录项 2 万条，`allEvents` 的 ts 倒序、`eventCount` /
         * `deleteEventsOf` 的 entryId 查询都必须走索引；只建表不建索引会全表扫。
         */
        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_entry_events_entryId_day ON entry_events(entryId, day)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_entry_events_ts_recordedAt ON entry_events(ts, recordedAt)")
            }
        }

        /**
         * v6 → v7：清空统一记录项的两张表（`entries` / `entry_events`）。
         *
         * 记录项的 `EntryForm` 收敛为三类（打卡 / 计数 / 随记），步进并入计数的录入方式，
         * 旧行里的 form 取值读不出来。按 §11.2「不写旧数据兼容」，这里直接清空这两张表，
         * **不动记账 / 笔记**（三者共库，整体破坏性重建会连用户的账本一起清掉）。
         */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM entry_events")
                db.execSQL("DELETE FROM entries")
            }
        }

        /**
         * v7 → v8：只加周期记账规则表（`ledger_recurrences`），不动流水 / 定义 / 笔记 / 记录项旧表。
         */
        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ledger_recurrences` (
                        `id` TEXT NOT NULL,
                        `spec` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        /**
         * v8 → v9：给 `entry_events` 补 `skip` 列（显式跳过日），默认 0；只加列不动旧数据 / 其它表。
         */
        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entry_events ADD COLUMN skip INTEGER NOT NULL DEFAULT 0")
            }
        }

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
                    // 记账 / 笔记 / 统一记录项共库：只允许显式增量迁移，不再用破坏性重建清库。
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    // 跨进程写入口（AIDL）只在主进程落库；WAL 显式打开，给备份/读并发留余量。
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                db.also { instance = it }
            }
        }
    }
}
