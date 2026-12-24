package hunoia.luno.core.data.ledger

import android.content.Context
import androidx.room.withTransaction
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDefaults
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerRecurrence
import hunoia.luno.config.model.records.deleteArchivedAccount
import hunoia.luno.config.model.records.materializeLedgerRecurrences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.LocalDate
import java.time.YearMonth

/**
 * 记账仓库：Room 的唯一访问口。上层（LedgerCenter / 备份 / AIDL 写服务）不直接碰 DAO。
 *
 * 域投影 [config] 把两张表合成 `LedgerConfig`（与备份 DTO 同形），消费方无感存储细节；
 * 种子在首次访问时惰性写入（仅当定义表为空），之后完全交给用户管理。
 */
class LedgerRepository private constructor(private val db: LedgerDatabase) {

    private val dao = db.ledgerDao()

    /** 域投影：定义 + 全量条目（个人量级 ≤1 万条，整域投影足够；月查询另有窗口化流）。 */
    val config: Flow<LedgerConfig> =
        combine(
            dao.allDefinitions(),
            dao.allEntries(),
            dao.allRecurrences(),
        ) { defs, entries, recurrences ->
            LedgerConfig(
                definitions = defs.map { it.toModel() },
                entries = entries.map { it.toModel() },
                recurrences = recurrences.mapNotNull { it.toModel() },
            )
        }.onStart {
            ensureSeeded()
            runCatching { materializeRecurrences(LocalDate.now().toEpochDay()) }
        }

    /**
     * 种子惰性写入：定义表为空时写入一次 [LedgerDefaults.seed]。
     *
     * 以前注释这么写但没有任何调用点，新装用户看到的分类 / 账户是空的；
     * 幂等（`definitionCount` 判定 + upsert），并发首访问不会重复插入。
     */
    suspend fun ensureSeeded() {
        if (dao.definitionCount() > 0) return
        dao.insertDefinitions(LedgerDefaults.seed().definitions.map { it.toEntity() })
    }

    /** 指定月份的条目窗口（流水页用，不拉全量）。 */
    fun entriesOfMonth(month: YearMonth): Flow<List<LedgerEntry>> {
        val range = hunoia.luno.config.model.records.ledgerMonthRange(month)
        return dao.entriesInRange(range.startEpochDay, range.endEpochDay)
            .onStart { runCatching { materializeRecurrences(LocalDate.now().toEpochDay()) } }
            .map { list -> list.map { it.toModel() } }
    }

    suspend fun configOnce(): LedgerConfig {
        ensureSeeded()
        return LedgerConfig(
            definitions = dao.allDefinitionsOnce().map { it.toModel() },
            entries = dao.allEntriesOnce().map { it.toModel() },
            recurrences = dao.allRecurrencesOnce().mapNotNull { it.toModel() },
        )
    }

    // ---------- 条目写入 ----------

    /** 新增 / 覆盖条目；id 相同时幂等（识别写入依赖这一点）。 */
    suspend fun addEntry(entry: LedgerEntry) = dao.upsertEntry(entry.toEntity())

    suspend fun updateEntry(entry: LedgerEntry) = dao.upsertEntry(entry.toEntity())

    suspend fun deleteEntry(entryId: String) = dao.deleteEntry(entryId)

    /** 备份恢复：整域覆盖（两表都清后重写，事务性由调用方 rollback 兜底）。 */
    suspend fun replaceAll(config: LedgerConfig) {
        db.withTransaction {
            dao.clearEntries()
            dao.clearDefinitions()
            dao.clearRecurrences()
            dao.insertEntries(config.entries.map { it.toEntity() })
            dao.insertDefinitions(config.definitions.map { it.toEntity() })
            if (config.recurrences.isNotEmpty()) {
                dao.insertRecurrences(config.recurrences.map { it.toEntity() })
            }
        }
    }

    /** 整域清空（resetAll 用）：回到「种子定义 + 空条目」。 */
    suspend fun resetToSeed() {
        replaceAll(LedgerDefaults.seed())
    }

    // ---------- 周期记账 ----------

    suspend fun upsertRecurrence(recurrence: LedgerRecurrence) = dao.upsertRecurrence(recurrence.normalized().toEntity())

    suspend fun deleteRecurrence(recurrenceId: String) = dao.deleteRecurrence(recurrenceId)

    /**
     * 把所有启用规则补生成到今天（含）；按游标推进、确定性 id 幂等，事务内写条目与更新后的规则。
     * 返回本次新增条目数。
     */
    suspend fun materializeRecurrences(today: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val current = dao.allRecurrencesOnce().mapNotNull { it.toModel() }
        if (current.isEmpty()) return 0
        val plan = materializeLedgerRecurrences(current, dao.allEntryIdsOnce().toSet(), today, nowMillis)
        if (plan.added == 0 && plan.recurrences == current) return 0
        db.withTransaction {
            if (plan.entries.isNotEmpty()) dao.insertEntries(plan.entries.map { it.toEntity() })
            plan.recurrences.forEach { dao.upsertRecurrence(it.toEntity()) }
        }
        return plan.added
    }

    // ---------- 定义写入 ----------

    suspend fun upsertDefinition(definition: LedgerDefinition) = dao.upsertDefinition(definition.toEntity())

    suspend fun setDefinitionArchived(definitionId: String, archived: Boolean) = dao.setDefinitionArchived(definitionId, archived)

    /**
     * 删除已归档账户：先走域纯函数判据（只删归档账户），再删定义行；流水不碰。
     *
     * 判据与 [hunoia.luno.config.model.records.LedgerConfig.deleteArchivedAccount] 单源，
     * 避免仓储层自己再写一遍「账户 + 归档」条件。
     */
    suspend fun deleteArchivedAccount(definitionId: String) {
        val before = LedgerConfig(definitions = dao.allDefinitionsOnce().map { it.toModel() })
        val after = before.deleteArchivedAccount(definitionId)
        if (after.definitions.size == before.definitions.size) return
        dao.deleteDefinition(definitionId)
    }

    companion object {
        @Volatile
        private var instance: LedgerRepository? = null

        fun get(context: Context): LedgerRepository = instance ?: synchronized(this) {
            instance ?: run {
                // 共享记录数据库（记账 + 笔记）：实例与建库参数在 [LedgerDatabase.get] 收口。
                LedgerRepository(LedgerDatabase.get(context)).also { instance = it }
            }
        }
    }
}
