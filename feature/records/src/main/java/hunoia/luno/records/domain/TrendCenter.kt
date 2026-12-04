package hunoia.luno.records.domain

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.records.TrendConfig
import hunoia.luno.config.model.records.TrendEntry
import hunoia.luno.config.model.records.TrendMetric
import kotlinx.coroutines.flow.Flow

/**
 * 趋势记录域门面（gridpanel 部件与管理页的唯一入口）。
 *
 * 记录 / 增删改是应用内状态变更（配置写入），走 domain 门面写回；
 * 不走 Dispatcher / SurfaceDispatch（architecture §1.3 配置写入不是 Action）。
 */
object TrendCenter {

    val trendConfig: Flow<TrendConfig> = ConfigProvider.trendConfig

    /** 返回导航页那一帧的配置兜底：必须是真实值，不能用 `TrendConfig()` 空默认。 */
    fun latestTrendConfig(): TrendConfig = ConfigProvider.latestTrendConfig()

    suspend fun getTrendConfig(): TrendConfig = ConfigProvider.getTrendConfig()

    /** 追加一条记录；指标不存在、没有测量值或达到单指标上限时返回 false。 */
    suspend fun addEntry(metricId: String, entry: TrendEntry): Boolean = ConfigProvider.addTrendEntry(metricId, entry)

    /** 批量追加；只写一次盘。返回实际写入条数。 */
    suspend fun addEntries(items: List<Pair<String, TrendEntry>>): Int = ConfigProvider.addTrendEntries(items)

    /** 更新一条记录的值 / 时间 / 备注。 */
    suspend fun updateEntry(metricId: String, entry: TrendEntry) = ConfigProvider.updateTrendEntry(metricId, entry)

    suspend fun deleteEntry(metricId: String, entryId: String) = ConfigProvider.deleteTrendEntry(metricId, entryId)

    suspend fun addMetric(metric: TrendMetric) = ConfigProvider.addTrendMetric(metric)

    suspend fun updateMetric(metric: TrendMetric) = ConfigProvider.updateTrendMetric(metric)

    suspend fun deleteMetric(metricId: String) = ConfigProvider.deleteTrendMetric(metricId)
}
