package hunoia.luno.records.domain

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

/**
 * 统一记录项门面（记录中心 / 列表 / 详情 / 编辑 / 提醒 / 桌面部件 / 面板部件 / 选择器的唯一入口）。
 *
 * 打卡 / 步进 / 记数 / 随记的所有写入都从这里走；事件是唯一写入形态，撤销 = 删最后一条事件。
 * 是应用内状态变更（配置写入语义），不走 Dispatcher / SurfaceDispatch（architecture §1.3）。
 *
 * 数据源 = Room 事件仓库（`entries` / `entry_events`）；其余派生量都从事件计算。
 */
object EntryCenter {

    @Volatile
    private var latest: EntryConfig? = null

    val config: Flow<EntryConfig> = ConfigProvider.entriesRepository.config.onEach { latest = it }

    /** 返回最近一次真实配置：避免返回上一页那一帧闪空态 / 误报记录项已删除。 */
    fun latestConfig(): EntryConfig = latest ?: EntryConfig()

    suspend fun getConfig(): EntryConfig = ConfigProvider.entriesRepository.configOnce()

    suspend fun entryById(entryId: String): Entry? = getConfig().entryById(entryId)

    suspend fun upsertEntry(entry: Entry) = ConfigProvider.entriesRepository.upsertEntry(entry)

    suspend fun deleteEntry(entryId: String) {
        ConfigProvider.entriesRepository.deleteEntry(entryId)
    }

    /**
     * 追加一条事件；达到单记录项上限时返回 false（调用方提示用户清理）。
     */
    suspend fun addEvent(event: EntryEvent): Boolean = ConfigProvider.entriesRepository.addEvent(event)

    /** 撤销某记录项最后一条事件；返回被撤销的事件（没有则 null）。 */
    suspend fun undoLast(entryId: String): EntryEvent? {
        val config = ConfigProvider.entriesRepository.configOnce()
        val last = config.eventsOf(entryId).lastOrNull() ?: return null
        ConfigProvider.entriesRepository.removeEvent(last.id)
        return last
    }

    suspend fun removeEvent(eventId: String) {
        ConfigProvider.entriesRepository.removeEvent(eventId)
    }

    /** 覆盖单条事件（编辑已保存记录）。 */
    suspend fun updateEvent(event: EntryEvent) {
        ConfigProvider.entriesRepository.updateEvent(event)
    }

    suspend fun replaceAll(config: EntryConfig) = ConfigProvider.entriesRepository.replaceAll(config)
}
