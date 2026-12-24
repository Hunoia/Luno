package hunoia.luno.records.domain

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.records.LedgerBudgetSettings
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDefaults
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerMonthSummary
import hunoia.luno.config.model.records.LedgerRecurrence
import hunoia.luno.config.model.records.monthSummary
import hunoia.luno.config.model.records.planBalanceAdjustment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.time.LocalDate
import java.time.YearMonth

/**
 * 记账域门面（记录中心 / 记账页 / 录入页的唯一入口）。
 *
 * 记账是应用内数据变更（配置写入），走 domain 门面写回；
 * 不走 Dispatcher / SurfaceDispatch（architecture §1.3 配置写入不是 Action）。
 * 存储是 Room（architecture §11.5）：主进程独占；跨进程写入（`:service` 的识别器）
 * 经 `LedgerWritePort` → 主进程 `LedgerWriteService`，本门面签名不变。
 */
object LedgerCenter {

    @Volatile
    private var latest: LedgerConfig? = null

    /** 域投影：定义 + 条目（统计纯函数的输入形态）。 */
    val config: Flow<LedgerConfig> = ConfigProvider.ledgerRepository.config.onEach { latest = it }

    /** 指定月份的条目窗口（流水页按月查询，不拉全量）。 */
    fun entriesOfMonth(month: YearMonth): Flow<List<LedgerEntry>> = ConfigProvider.ledgerRepository.entriesOfMonth(month)

    /** 汇总流：域投影 + 月汇总纯函数的组合（记录中心聚合卡用）。 */
    fun monthSummary(month: YearMonth): Flow<LedgerMonthSummary> = config.map { it.monthSummary(month) }

    /** 月度预算设置流（单月总额，存于 AdvancedSettings）。 */
    val budget: Flow<LedgerBudgetSettings> = ConfigProvider.advancedSettings.map { it.ledgerBudget }

    /** 首帧兜底：必须是真实值，不能用 `LedgerBudgetSettings()` 空默认。 */
    fun latestBudget(): LedgerBudgetSettings = ConfigProvider.latestAdvancedSettings().ledgerBudget

    suspend fun getBudget(): LedgerBudgetSettings = ConfigProvider.getAdvancedSettings().ledgerBudget

    suspend fun setBudget(month: YearMonth, minor: Long?) {
        ConfigProvider.updateAdvancedSettings { it.copy(ledgerBudget = it.ledgerBudget.withBudget(month, minor)) }
    }

    /** 设置 / 清除某分类的每月预算（分类 id → 分；null 或 <=0 清除）。 */
    suspend fun setCategoryLimit(categoryId: String, minor: Long?) {
        ConfigProvider.updateAdvancedSettings {
            it.copy(ledgerBudget = it.ledgerBudget.withCategoryLimit(categoryId, minor))
        }
    }

    /** 返回最近一次真实配置：避免返回导航页那一帧闪种子态（首次订阅前才回退种子）。 */
    fun latestLedgerConfig(): LedgerConfig = latest ?: LedgerDefaults.seed()

    // ---------- 条目 ----------

    suspend fun addEntry(entry: LedgerEntry) = ConfigProvider.ledgerRepository.addEntry(entry)

    suspend fun updateEntry(entry: LedgerEntry) = ConfigProvider.ledgerRepository.updateEntry(entry)

    suspend fun deleteEntry(entryId: String) = ConfigProvider.ledgerRepository.deleteEntry(entryId)

    // ---------- 周期记账 ----------

    suspend fun upsertRecurrence(recurrence: LedgerRecurrence) = ConfigProvider.ledgerRepository.upsertRecurrence(recurrence)

    suspend fun deleteRecurrence(recurrenceId: String) = ConfigProvider.ledgerRepository.deleteRecurrence(recurrenceId)

    /** 进入记账 / 启动时惰性补生成（按游标幂等）。 */
    suspend fun materializeRecurrences() {
        ConfigProvider.ledgerRepository.materializeRecurrences(LocalDate.now().toEpochDay())
    }

    /**
     * 把账户余额调整到 [targetBalanceMinor]：差额记为一条普通收入 / 支出。
     *
     * 分类用固定 id 的预留「余额调整」分类（首次出现时创建，已存在则复用 / 纠正归档），
     * 因此调整天然进入月收支、分类占比与预算。目标等于当前余额时不写任何东西，返回 false。
     */
    suspend fun adjustBalance(
        accountId: String,
        targetBalanceMinor: Long,
        categoryName: String,
        occurredEpochDay: Long = LocalDate.now().toEpochDay(),
    ): Boolean {
        val plan = config.first().planBalanceAdjustment(
            accountId = accountId,
            targetBalanceMinor = targetBalanceMinor,
            categoryName = categoryName,
            occurredEpochDay = occurredEpochDay,
        ) ?: return false
        plan.category?.let { upsertDefinition(it) }
        addEntry(plan.entry)
        return true
    }

    // ---------- 定义（分类 / 账户） ----------

    suspend fun upsertDefinition(definition: LedgerDefinition) = ConfigProvider.ledgerRepository.upsertDefinition(definition)

    /** 归档：从选择器隐藏，旧记录与统计不动。 */
    suspend fun archiveDefinition(definitionId: String) = ConfigProvider.ledgerRepository.setDefinitionArchived(definitionId, true)

    /** 恢复归档。 */
    suspend fun restoreDefinition(definitionId: String) = ConfigProvider.ledgerRepository.setDefinitionArchived(definitionId, false)

    /** 删除已归档账户：定义消失，流水保留为孤儿引用（不显示账户，余额 / 净资产跳过）。 */
    suspend fun deleteArchivedAccount(definitionId: String) = ConfigProvider.ledgerRepository.deleteArchivedAccount(definitionId)
}
