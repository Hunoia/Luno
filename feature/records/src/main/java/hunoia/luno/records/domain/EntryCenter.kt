package hunoia.luno.records.domain

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.dayCountOf
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.noonMillis
import hunoia.luno.config.model.records.recordAction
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

    /** 本地今天（epochDay）：写入的默认落点。 */
    private fun todayEpochDay(): Long = epochDayOf(System.currentTimeMillis())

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

    /**
     * 批量追加事件（批量记录页）：一次事务写完，返回实际写入条数。
     *
     * 与逐条 [addEvent] 的区别只在落盘次数——批量录入是「一次保存」，不该写 N 次盘。
     */
    suspend fun addEvents(events: List<EntryEvent>): Int = ConfigProvider.entriesRepository.addEvents(events)

    /**
     * 记一笔的**唯一写入口**（architecture §11.4：事件是唯一写入形态）。
     *
     * 写入什么值由记录项自己决定（[hunoia.luno.config.model.records.recordAction]）：
     * - 打卡 / 多次型：写 value = 1；
     * - 步进：写 value = 当前步长（`delta` 给负数即负向修正）；
     * - 直接录入的计数项 / 随记：**不写**（自动写进去是假测量值），返回 false，
     *   调用方据此打开录入弹层。
     *
     * 打卡「每日 N 次」：当天做满后不再累加（与旧次数型习惯同口径：达标即幂等）。
     *
     * [day] 给非今天时按补录写（时间落在当天正午，不与真实时刻混淆）。
     */
    suspend fun record(entryId: String, delta: Double? = null, day: Long? = null): Boolean {
        val config = getConfig()
        val entry = config.entryById(entryId) ?: return false
        val targetDay = day ?: todayEpochDay()
        val value = when (entry.recordAction) {
            hunoia.luno.config.model.records.EntryRecordAction.Check -> {
                if (entry.form == hunoia.luno.config.model.records.EntryForm.CHECK &&
                    entry.target == hunoia.luno.config.model.records.EntryTarget.TARGET
                ) {
                    val times = entry.safeDailyTarget.toInt().coerceAtLeast(1)
                    if (config.dayCountOf(entry, targetDay) >= times) return false
                }
                1.0
            }

            hunoia.luno.config.model.records.EntryRecordAction.Step -> delta ?: entry.primaryStep

            hunoia.luno.config.model.records.EntryRecordAction.OpenRecord -> return false
        }
        val ts = if (targetDay == todayEpochDay()) {
            System.currentTimeMillis()
        } else {
            hunoia.luno.config.model.records.noonMillis(targetDay)
        }
        return addEvent(EntryEvent.of(entryId = entryId, ts = ts, value = value, day = targetDay))
    }

    /**
     * 补卡 / 改历史：**把某天直接置为完成**（次数型打卡 = 一次写满目标次数）。
     *
     * 与 [record] 分开：补卡是「这天做到了」，不是「再记一笔」——补满当天才不会
     * 只补到部分进度却算成今天没做到。
     */
    suspend fun markDone(entryId: String, day: Long): Boolean {
        val entry = getConfig().entryById(entryId) ?: return false
        // 只记录不判完成的项没有「完成」可言（写了 0 值事件也是假数据）。
        if (entry.target == hunoia.luno.config.model.records.EntryTarget.LOG_ONLY) return false
        val value = if (entry.target == hunoia.luno.config.model.records.EntryTarget.DONE) {
            1.0
        } else {
            entry.safeDailyTarget
        }
        val ts = if (day == todayEpochDay()) {
            System.currentTimeMillis()
        } else {
            hunoia.luno.config.model.records.noonMillis(day)
        }
        return addEvent(EntryEvent.of(entryId = entryId, ts = ts, value = value, day = day))
    }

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

    /**
     * 清掉某记录项某天的全部事件（撤销今天的完成 / 进度）。
     *
     * 一个记录项只有一种语义（事件不跨语义），所以「删当天全部」就是撤销今天的口径，
     * 列表 / 中心页 / 详情页共用这一处。
     */
    suspend fun clearDay(entryId: String, day: Long) {
        ConfigProvider.entriesRepository.clearDay(entryId, day)
    }

    /** 覆盖单条事件（编辑已保存记录）。 */
    suspend fun updateEvent(event: EntryEvent) {
        ConfigProvider.entriesRepository.updateEvent(event)
    }

    suspend fun replaceAll(config: EntryConfig) = ConfigProvider.entriesRepository.replaceAll(config)
}
