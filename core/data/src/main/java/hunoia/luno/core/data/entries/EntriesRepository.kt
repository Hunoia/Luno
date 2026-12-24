package hunoia.luno.core.data.entries

import android.content.Context
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.migratedLegacyColor
import hunoia.luno.core.data.ledger.LedgerDatabase
import hunoia.luno.core.domain.JsonSerializer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

/**
 * 记录项表：一个记录项一行（统一记录模型），列里只放需要检索 / 排序的标量，
 * 其余（步进档位、字段、标签、提醒）按 JSON 串存 [spec]。
 */
@Entity(tableName = "entries")
data class EntryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val form: EntryForm,
    val target: EntryTarget,
    val createdAt: Long,
    /** [Entry] 去掉 id / 名称 / form / target 的可序列化副本。 */
    val spec: String,
)

/**
 * 事件表：唯一写入形态。按 (entryId, day) 建索引，时间轴按 ts 倒序查。
 */
@Entity(
    tableName = "entry_events",
    indices = [
        Index(value = ["entryId", "day"]),
        Index(value = ["ts", "recordedAt"]),
    ],
)
data class EntryEventEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val ts: Long,
    val day: Long,
    /** 标量值（步进 / 打卡 / 单值记数）；随记为 null。 */
    val value: Double?,
    /** 多字段值 JSON（字段 id → 数值）。 */
    val valuesJson: String?,
    val text: String?,
    /** 随记标签 JSON 数组。 */
    val tagsJson: String?,
    val note: String?,
    val recordedAt: Long,
    val skip: Boolean = false,
)

fun Entry.toEntity(): EntryEntity {
    val full = JsonSerializer.globalJson.encodeToString(Entry.serializer(), copy(name = "", form = EntryForm.CHECK, target = EntryTarget.DONE))
    return EntryEntity(id = id, name = name, form = form, target = target, createdAt = createdAt, spec = full)
}

fun EntryEntity.toModel(): Entry {
    val decoded = runCatching { JsonSerializer.globalJson.decodeFromString(Entry.serializer(), spec) }
        .getOrElse { Entry() }
    return decoded.copy(id = id, name = name, form = form, target = target, createdAt = createdAt)
        .migratedLegacyColor()
}

fun EntryEvent.toEntity(): EntryEventEntity = EntryEventEntity(
    id = id,
    entryId = entryId,
    ts = ts,
    day = day,
    value = value,
    valuesJson = values.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString<Map<String, Double>>(it) },
    text = text,
    tagsJson = tags.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString<List<String>>(it) },
    note = note,
    recordedAt = recordedAt,
    skip = skip,
)

fun EntryEventEntity.toModel(): EntryEvent = EntryEvent(
    id = id,
    entryId = entryId,
    ts = ts,
    day = day,
    value = value,
    values = valuesJson?.let { runCatching { JsonSerializer.globalJson.decodeFromString<Map<String, Double>>(it) }.getOrNull() }.orEmpty(),
    text = text,
    tags = tagsJson?.let { runCatching { JsonSerializer.globalJson.decodeFromString<List<String>>(it) }.getOrNull() }.orEmpty(),
    note = note,
    recordedAt = recordedAt,
    skip = skip,
)

@Dao
interface EntryDao {

    @Query("SELECT * FROM entries ORDER BY createdAt, rowid")
    fun allEntries(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries ORDER BY createdAt, rowid")
    suspend fun allEntriesOnce(): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE id = :entryId LIMIT 1")
    suspend fun entryOnce(entryId: String): EntryEntity?

    @Upsert
    suspend fun upsertEntry(entry: EntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<EntryEntity>)

    @Query("DELETE FROM entries WHERE id = :entryId")
    suspend fun deleteEntry(entryId: String)

    @Query("DELETE FROM entries")
    suspend fun clearEntries()

    @Query("SELECT * FROM entry_events ORDER BY ts DESC, recordedAt DESC")
    fun allEvents(): Flow<List<EntryEventEntity>>

    @Query("SELECT * FROM entry_events ORDER BY ts DESC, recordedAt DESC")
    suspend fun allEventsOnce(): List<EntryEventEntity>

    @Query("SELECT * FROM entry_events WHERE entryId = :entryId AND day = :day ORDER BY ts, recordedAt")
    suspend fun eventsOnDayOnce(entryId: String, day: Long): List<EntryEventEntity>

    @Query("SELECT * FROM entry_events WHERE entryId = :entryId ORDER BY ts DESC, recordedAt DESC LIMIT 1")
    suspend fun lastEventOnce(entryId: String): EntryEventEntity?

    @Upsert
    suspend fun upsertEvent(event: EntryEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<EntryEventEntity>)

    @Query("DELETE FROM entry_events WHERE id = :eventId")
    suspend fun deleteEvent(eventId: String)

    @Query("DELETE FROM entry_events WHERE entryId = :entryId")
    suspend fun deleteEventsOf(entryId: String)

    @Query("DELETE FROM entry_events WHERE entryId = :entryId AND day = :day")
    suspend fun deleteEventsOnDay(entryId: String, day: Long)

    @Query("DELETE FROM entry_events WHERE entryId = :entryId AND day = :day AND skip = 1")
    suspend fun deleteSkipEventsOnDay(entryId: String, day: Long)

    @Query("DELETE FROM entry_events")
    suspend fun clearEvents()

    @Query("SELECT COUNT(*) FROM entry_events WHERE entryId = :entryId")
    suspend fun eventCount(entryId: String): Int
}

/**
 * 记录项仓库：Room 的唯一访问口（与记账 / 笔记共用 [LedgerDatabase]，architecture §8.2）。
 *
 * 门面在 `:feature:records` 的 `EntryCenter`；上层不直接碰 DAO。
 * 事件量大（单记录项上限 2 万），域投影把两张表合成 [EntryConfig]（与备份 DTO 同形）。
 */
class EntriesRepository private constructor(private val db: LedgerDatabase) {

    private val dao = db.entryDao()

    private val entriesFlow = dao.allEntries().map { rows -> rows.map { it.toModel() } }
    private val eventsFlow = dao.allEvents().map { rows -> rows.map { it.toModel() } }

    val config: Flow<EntryConfig> =
        combine(entriesFlow, eventsFlow) { entries, events -> EntryConfig(entries = entries, events = events) }

    suspend fun configOnce(): EntryConfig = EntryConfig(
        entries = dao.allEntriesOnce().map { it.toModel() },
        events = dao.allEventsOnce().map { it.toModel() },
    )

    suspend fun entryOnce(entryId: String): Entry? = dao.entryOnce(entryId)?.toModel()

    suspend fun eventsOnDayOnce(entryId: String, day: Long): List<EntryEvent> = dao.eventsOnDayOnce(entryId, day).map { it.toModel() }

    suspend fun lastEventOnce(entryId: String): EntryEvent? = dao.lastEventOnce(entryId)?.toModel()

    suspend fun upsertEntry(entry: Entry) = dao.upsertEntry(entry.normalized().toEntity())

    /** 删除记录项并连带清理其全部事件。 */
    suspend fun deleteEntry(entryId: String) {
        db.withTransaction {
            dao.deleteEventsOf(entryId)
            dao.deleteEntry(entryId)
        }
    }

    /** 追加事件；返回是否写入（达到单记录项上限时拒绝）。 */
    suspend fun addEvent(event: EntryEvent): Boolean {
        if (dao.eventCount(event.entryId) >= hunoia.luno.config.model.records.EntryMaxEventsPerEntry) return false
        dao.upsertEvent(event.toEntity())
        return true
    }

    /**
     * 批量写入（批量记录页）：**一次事务**写完 N 条，避免每条一次落盘。
     *
     * 单记录项事件数达到上限时跳过该条（其余照写），返回实际写入条数。
     */
    suspend fun addEvents(events: List<EntryEvent>): Int = db.withTransaction {
        var added = 0
        events.forEach { event ->
            if (dao.eventCount(event.entryId) >= hunoia.luno.config.model.records.EntryMaxEventsPerEntry) return@forEach
            dao.upsertEvent(event.toEntity())
            added++
        }
        added
    }

    /** 删除单条事件（撤销 / 删除单条 / 改历史）。 */
    suspend fun removeEvent(eventId: String) = dao.deleteEvent(eventId)

    /**
     * 清掉某记录项某天的全部事件（撤销今天的完成 / 进度）。
     *
     * 一天一个语义：一个记录项的事件不跨语义，所以「删当天全部」就是这一语义的撤销。
     */
    suspend fun clearDay(entryId: String, day: Long) = dao.deleteEventsOnDay(entryId, day)

    /** 清除某记录项某天的显式跳过事件（不碰正常记录事件）。 */
    suspend fun clearSkipOnDay(entryId: String, day: Long) = dao.deleteSkipEventsOnDay(entryId, day)

    /** 覆盖单条事件（编辑已保存记录）。 */
    suspend fun updateEvent(event: EntryEvent) = dao.upsertEvent(event.toEntity())

    /** CSV 导入补新增：只插新记录项 / 新事件（不覆盖已有定义），一次事务落盘。 */
    suspend fun importEntries(entries: List<Entry>, events: List<EntryEvent>) {
        if (entries.isEmpty() && events.isEmpty()) return
        db.withTransaction {
            if (entries.isNotEmpty()) dao.insertEntries(entries.map { it.normalized().toEntity() })
            if (events.isNotEmpty()) dao.insertEvents(events.map { it.toEntity() })
        }
    }

    /** 批量写入（迁移用）。 */
    suspend fun insertAll(entries: List<Entry>, events: List<EntryEvent>) {
        db.withTransaction {
            dao.insertEntries(entries.map { it.normalized().toEntity() })
            dao.insertEvents(events.map { it.toEntity() })
        }
    }

    /** 备份恢复：整域覆盖（先清后写，事务性由调用方 rollback 兜底）。 */
    suspend fun replaceAll(config: EntryConfig) {
        db.withTransaction {
            dao.clearEvents()
            dao.clearEntries()
            dao.insertEntries(config.entries.map { it.normalized().toEntity() })
            dao.insertEvents(config.events.map { it.toEntity() })
        }
    }

    /** 整域清空（resetAll 用）：记录项没有种子，回到空库。 */
    suspend fun resetAll() {
        db.withTransaction {
            dao.clearEvents()
            dao.clearEntries()
        }
    }

    companion object {
        @Volatile
        private var instance: EntriesRepository? = null

        fun get(context: Context): EntriesRepository = instance ?: synchronized(this) {
            instance ?: run {
                EntriesRepository(LedgerDatabase.get(context)).also { instance = it }
            }
        }
    }
}
