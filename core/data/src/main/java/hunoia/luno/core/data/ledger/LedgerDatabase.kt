package hunoia.luno.core.data.ledger

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import hunoia.luno.config.model.LedgerDefinition
import hunoia.luno.config.model.LedgerDefinitionKind
import hunoia.luno.config.model.LedgerDirection
import hunoia.luno.config.model.LedgerEntry
import kotlinx.coroutines.flow.Flow

/** 记账条目表。金额以「分」存（Long），日期 epochDay，见 [LedgerEntry]。 */
@Entity(tableName = "ledger_entries")
data class LedgerEntryEntity(
    @PrimaryKey val id: String,
    val direction: LedgerDirection,
    val amountMinor: Long,
    val categoryId: String,
    val paymentMethodId: String?,
    val occurredEpochDay: Long,
    val createdAtMillis: Long,
    val note: String,
)

/** 分类 / 支付方式定义表（同形态共表，kind 区分）。删除走归档，不物理删。 */
@Entity(tableName = "ledger_definitions")
data class LedgerDefinitionEntity(
    @PrimaryKey val id: String,
    val kind: LedgerDefinitionKind,
    val name: String,
    val iconKey: String,
    val sortOrder: Int,
    val archived: Boolean,
    val direction: LedgerDirection?,
)

fun LedgerEntry.toEntity() = LedgerEntryEntity(
    id = id,
    direction = direction,
    amountMinor = amountMinor,
    categoryId = categoryId,
    paymentMethodId = paymentMethodId,
    occurredEpochDay = occurredEpochDay,
    createdAtMillis = createdAtMillis,
    note = note,
)

fun LedgerEntryEntity.toModel() = LedgerEntry(
    id = id,
    direction = direction,
    amountMinor = amountMinor,
    categoryId = categoryId,
    paymentMethodId = paymentMethodId,
    occurredEpochDay = occurredEpochDay,
    createdAtMillis = createdAtMillis,
    note = note,
)

fun LedgerDefinition.toEntity() = LedgerDefinitionEntity(
    id = id,
    kind = kind,
    name = name,
    iconKey = iconKey,
    sortOrder = sortOrder,
    archived = archived,
    direction = direction,
)

fun LedgerDefinitionEntity.toModel() = LedgerDefinition(
    id = id,
    kind = kind,
    name = name,
    iconKey = iconKey,
    sortOrder = sortOrder,
    archived = archived,
    direction = direction,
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

    @Query("DELETE FROM ledger_definitions")
    suspend fun clearDefinitions()

    @Query("SELECT COUNT(*) FROM ledger_definitions")
    suspend fun definitionCount(): Int
}

/** 记账库（schema v1）。主进程独占；面板快记等跨进程消费属于二期（届时经门面加 IPC）。 */
@Database(
    entities = [LedgerEntryEntity::class, LedgerDefinitionEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        const val NAME = "ledger.db"
    }
}
