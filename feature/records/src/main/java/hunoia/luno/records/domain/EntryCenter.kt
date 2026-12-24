package hunoia.luno.records.domain

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.dayLedgerOf
import hunoia.luno.config.model.records.epochDayOf
import hunoia.luno.config.model.records.hasCalendarSemantics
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
/**
 * 某一天的目标状态（详情页 / 列表编辑同一入口）：
 * - [CHECKED]：改为打卡（保留「补卡只记一笔」口径，可带备注）；
 * - [SKIPPED]：改为显式跳过（不计完成 / 逾期、不破连击、不扣分）；
 * - [CLEARED]：清除当天全部状态（打卡 / 跳过 / 备注），恢复排期状态。
 */
enum class EntryDayStateTarget { CHECKED, SKIPPED, CLEARED }

object EntryCenter {

    /** 本地今天（epochDay）：写入的默认落点。 */
    private fun todayEpochDay(): Long = epochDayOf(System.currentTimeMillis())

    @Volatile
    private var latest: EntryConfig? = null

    val config: Flow<EntryConfig> = ConfigProvider.entriesRepository.config.onEach { latest = it }

    /** 返回最近一次真实配置：避免返回上一页那一帧闪空态 / 误报记录项已删除。 */
    fun latestConfig(): EntryConfig = latest ?: EntryConfig()

    suspend fun getConfig(): EntryConfig = ConfigProvider.entriesRepository.configOnce()

    suspend fun entryById(entryId: String): Entry? = ConfigProvider.entriesRepository.entryOnce(entryId)

    suspend fun upsertEntry(entry: Entry) = ConfigProvider.entriesRepository.upsertEntry(entry)

    suspend fun deleteEntry(entryId: String) {
        ConfigProvider.entriesRepository.deleteEntry(entryId)
    }

    /**
     * 追加一条事件；达到单记录项上限时返回 false（调用方提示用户清理）。
     */
    suspend fun addEvent(event: EntryEvent): Boolean {
        val entry = entryById(event.entryId) ?: return false
        if (entry.archived) return false
        return ConfigProvider.entriesRepository.addEvent(event)
    }

    /**
     * 批量追加事件（批量记录页）：一次事务写完，返回实际写入条数。
     *
     * 与逐条 [addEvent] 的区别只在落盘次数——批量录入是「一次保存」，不该写 N 次盘。
     */
    suspend fun addEvents(events: List<EntryEvent>): Int = ConfigProvider.entriesRepository.addEvents(events)

    /** CSV 导入 / 迁移补新增：新记录项与新事件一次事务写入（不覆盖已有定义）。 */
    suspend fun importEntries(entries: List<Entry>, events: List<EntryEvent>) = ConfigProvider.entriesRepository.importEntries(entries, events)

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
     * [day] 给非今天时按补录写（时间落在当天正午，不与真实时刻混淆）；补卡也走这里，
     * 同样只记一笔（+1），次数型按天钳到目标，不一次写满。
     */
    suspend fun record(entryId: String, delta: Double? = null, day: Long? = null, note: String? = null): Boolean {
        val entry = entryById(entryId) ?: return false
        if (entry.archived) return false
        val targetDay = day ?: todayEpochDay()
        val value = when (entry.recordAction) {
            hunoia.luno.config.model.records.EntryRecordAction.Check -> {
                if (entry.form == hunoia.luno.config.model.records.EntryForm.CHECK &&
                    entry.target == hunoia.luno.config.model.records.EntryTarget.TARGET
                ) {
                    val times = entry.safeDailyTarget.toInt().coerceAtLeast(1)
                    val dayLedger =
                        entry.dayLedgerOf(
                            ConfigProvider.entriesRepository.eventsOnDayOnce(entryId, targetDay),
                        )
                    if (dayLedger.countOf(targetDay, times.toDouble()) >= times) return false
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
        val safeNote = note?.trim()?.take(hunoia.luno.config.model.records.EntryMaxNoteLength)?.ifBlank { null }
        val ok = addEvent(EntryEvent.of(entryId = entryId, ts = ts, value = value, day = targetDay, note = safeNote))
        if (ok) ConfigProvider.entriesRepository.clearSkipOnDay(entryId, targetDay)
        return ok
    }

    /**
     * 编辑某一天的状态（仅打卡类记录项）：同一入口清理旧事件再写目标状态，
     * 跳过日 ↔ 打卡 ↔ 清除 可直接互改，不会留下两条互相冲突的事件。
     */
    suspend fun setDayState(
        entryId: String,
        day: Long,
        target: EntryDayStateTarget,
        note: String? = null,
    ): Boolean {
        val entry = entryById(entryId) ?: return false
        if (entry.archived) return false
        if (entry.form != hunoia.luno.config.model.records.EntryForm.CHECK || !entry.hasCalendarSemantics) return false
        val events = ConfigProvider.entriesRepository.eventsOnDayOnce(entryId, day)
        val checked = day in entry.dayLedgerOf(events).checks
        val hasSkip = events.any { it.skip }
        return when (target) {
            EntryDayStateTarget.CLEARED -> {
                if (events.isNotEmpty()) ConfigProvider.entriesRepository.clearDay(entryId, day)
                true
            }

            EntryDayStateTarget.SKIPPED -> {
                val onlySkip = events.isNotEmpty() && events.all { it.skip }
                if (onlySkip) {
                    true
                } else {
                    ConfigProvider.entriesRepository.clearDay(entryId, day)
                    addSkipEvent(entryId, day)
                }
            }

            EntryDayStateTarget.CHECKED -> {
                if (checked) {
                    if (hasSkip) ConfigProvider.entriesRepository.clearSkipOnDay(entryId, day)
                    if (note != null) {
                        val safeNote = note.trim().take(hunoia.luno.config.model.records.EntryMaxNoteLength).ifBlank { null }
                        val last = events.filter { !it.skip && it.value != null }.lastOrNull()
                        if (last != null) ConfigProvider.entriesRepository.updateEvent(last.copy(note = safeNote))
                    }
                    true
                } else {
                    // 跳过 / 部分进度 → 打卡：清掉当天旧事件后走「补卡只记一笔」同一写入口。
                    ConfigProvider.entriesRepository.clearDay(entryId, day)
                    record(entryId, day = day, note = note)
                }
            }
        }
    }

    private suspend fun addSkipEvent(entryId: String, day: Long): Boolean {
        val now = System.currentTimeMillis()
        val ts = if (day == todayEpochDay()) now else hunoia.luno.config.model.records.noonMillis(day)
        return addEvent(
            EntryEvent(
                id = skipEventId(entryId, day),
                entryId = entryId,
                ts = ts,
                day = day,
                recordedAt = now,
                skip = true,
            ),
        )
    }

    private fun skipEventId(entryId: String, day: Long): String = "skip:$entryId:$day"

    /** 撤销某记录项最后一条事件；返回被撤销的事件（没有则 null）。 */
    suspend fun undoLast(entryId: String): EntryEvent? {
        val last = ConfigProvider.entriesRepository.lastEventOnce(entryId) ?: return null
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
