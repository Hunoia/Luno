package hunoia.luno.config.model.records

import androidx.annotation.Keep
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * 记录项统一模型（记录中心 / 趋势 / 习惯的唯一数据形状）。
 *
 * 写入只有一种事件 [EntryEvent]；打卡、今日进度、完成态、连击、强度分、热力图、时间轴
 * 全部由事件派生，撤销 = 删除最后一条事件（见 [EntryConfig] 与 `EntryStats.kt`）。
 *
 * 一个记录项用三个正交维度描述：
 * - [EntryForm]：记录方式（打卡 / 计数 / 随记）；
 * - [EntryInputMode]：录入方式（仅计数项：直接录入 / 步进，见 `EntrySemantics.kt`）；
 * - [EntryTarget]：怎么算「完成」（一次点击 / 达到数值目标 / 只记录不算完成）；
 * - 时间粒度：按天聚合（`TARGET` / `DONE`）或按时刻事件（`LOG_ONLY`）。
 */

/** 单个记录项最多保留的事件条数；达到上限拒绝新增（第一版不做窗口裁剪）。 */
const val EntryMaxEventsPerEntry = 20_000

/** 单指标小数位上限。 */
const val EntryMaxDecimals = 4

/** 单个记录项最多几个测量字段（记数高级配置）。 */
const val EntryMaxMeasuredFields = 4

/** 单个记录项最多几个派生字段（记数高级配置）。 */
const val EntryMaxDerivedFields = 2

/** 每条记录备注长度上限。 */
const val EntryMaxNoteLength = 500

/** 每条事件备注 / 随记正文长度上限。 */
const val EntryMaxTextLength = 10_000

/** 单个记录项最多定义几个标签。 */
const val EntryMaxTags = 12

/** 单个记录项最多几步进档位。 */
const val EntryMaxSteps = 4

/** 单条数值上限（避免按错小数点把统计撑爆）。 */
const val EntryMaxValue = 1_000_000_000.0

/** 记录时间早于保存时间超过这个阈值，视为补录。 */
const val EntryBackfillThresholdMillis = 60L * 60L * 1000L

/**
 * 记录项列表卡片渲染方式。
 *
 * 三类即产品分类：打卡 / 计数 / 随记。计数项再分**录入方式**
 * （[EntryInputMode]：直接录入 / 步进），步进不是独立的一类，只是计数的一种记法。
 */
@Serializable
@Keep
enum class EntryForm {
    /** 打卡：点按即完成。 */
    CHECK,

    /** 计数：记一个数值（可带单位与目标方向，多字段 / 公式是高级配置）。 */
    COUNT,

    /** 随记：时间轴卡片，一条事件是一段文字。 */
    NOTE,
}

/** 记录项怎么算「完成」。 */
@Serializable
@Keep
enum class EntryTarget {
    /** 一次点击即完成（打卡）。 */
    DONE,

    /** 数值达到 [Entry.dailyTarget] 为完成，否则只是进度。 */
    TARGET,

    /** 只记录，不判断完成。 */
    LOG_ONLY,
}

/** 打卡排期模式：每 N 天（现状）/ 每周 N 次 / 指定星期（周一..周日）。 */
@Serializable
@Keep
enum class EntryFrequencyKind { INTERVAL, WEEKLY, WEEKDAYS }

/** 目标方向：只影响涨跌颜色与「是否达标」，不影响数值本身。 */
@Serializable
@Keep
enum class EntryGoalDirection {
    LOWER_IS_BETTER,
    HIGHER_IS_BETTER,
    NEUTRAL,
}

/** 步进档位：一个记录项可配多个步长（默认主按钮用 [Entry.stepIndex] 指向那档）。 */
@Serializable
@Keep
data class EntryStep(
    val step: Double = 1.0,
)

/** 字段类型：测量字段直接录入；派生字段由公式算出（公式口径 `{f1}-{f2}`）。 */
@Serializable
@Keep
enum class EntryFieldKind {
    MEASURED,
    DERIVED,
}

/** 记数记录项的字段（测量 + 派生）。 */
@Serializable
@Keep
data class EntryField(
    val id: String,
    val name: String = "",
    val kind: EntryFieldKind = EntryFieldKind.MEASURED,
    val formula: String = "",
    val target: Double? = null,
    val goalDirection: EntryGoalDirection = EntryGoalDirection.NEUTRAL,
    val visible: Boolean = true,
) {
    val isMeasured: Boolean get() = kind == EntryFieldKind.MEASURED

    val isDerived: Boolean get() = kind == EntryFieldKind.DERIVED
}

/** 一个记录项。 */
@Serializable
@Keep
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val colorSource: ColorSource = ColorSource.Theme,
    val colorThemeKey: ThemeColorKey = ThemeColorKey.Primary,
    /** 自定义色快照；主题色来源时渲染端忽略它，仅作旧版本回退。 */
    val color: Int = 0,
    val form: EntryForm = EntryForm.CHECK,
    val target: EntryTarget = EntryTarget.DONE,
    /** 每日目标（`TARGET` 用；计数型整数）。 */
    val dailyTarget: Double = 1.0,
    /** 展示单位（杯 / kg / %……），空串表示只显示数字。 */
    val unit: String = "",
    /** 展示小数位，0..[EntryMaxDecimals]。 */
    val decimals: Int = 1,
    /** 目标方向（记数 / 步进可选）。 */
    val goalDirection: EntryGoalDirection = EntryGoalDirection.NEUTRAL,
    /** 步进档位（计数项选「步进录入」时用）；非空即步进录入，空 = 直接录入。 */
    val steps: List<EntryStep> = emptyList(),
    /** 计数的日聚合口径（直接录入时一天多条怎么算一个值；默认末值）。 */
    val dailyAggregate: EntryDailyAggregate = EntryDailyAggregate.Last,
    /** 主按钮当前选中的步进档位下标。 */
    val stepIndex: Int = 0,
    /** 是否允许负向修正（步进录入用）。 */
    val allowNegative: Boolean = true,
    /**
     * 打卡频率：每 [interval] 日滑动式判定（沿用习惯口径）；`LOG_ONLY` 忽略。
     */
    val interval: Int = 1,
    /** 排期模式：默认 [EntryFrequencyKind.INTERVAL]（沿用 `interval` 口径）。 */
    val frequencyKind: EntryFrequencyKind = EntryFrequencyKind.INTERVAL,
    /** [EntryFrequencyKind.WEEKLY]：每周目标次数（1..7）。 */
    val timesPerWeek: Int = 3,
    /** [EntryFrequencyKind.WEEKDAYS]：应打卡星期（1=周一…7=周日，非空）。 */
    val weekdays: Set<Int> = emptySet(),
    /** 记数高级配置：1..[EntryMaxMeasuredFields] 测量字段 + 0..[EntryMaxDerivedFields] 派生字段。 */
    val fields: List<EntryField> = emptyList(),
    /** 随记可用标签（记录项级定义一组固定标签，单条事件勾选）。 */
    val tags: List<String> = emptyList(),
    /** 提醒总开关；关闭时保留 [reminders] 列表。 */
    val reminderEnabled: Boolean = false,
    val reminders: List<EntryReminderTime> = emptyList(),
    /** 推迟时长（分钟）。 */
    val snoozeMinutes: Int = EntryDefaultSnoozeMinutes,
    val createdAt: Long = 0L,
    /** 归档：保留历史事件，不出现在记录中心 / 提醒 / 部件候选；可取消归档。 */
    val archived: Boolean = false,
) {
    /** 渲染端统一入口：按 [colorSource] 解析，主题切换时实时跟随。 */
    val colorSpec: ColorSpec
        get() = ColorSpec(colorSource, colorThemeKey, color)

    /** 实际参与调度的提醒时间（已排序 / 去重 / 限流）；未设时间时按默认 20:00 兜底。 */
    val reminderTimes: List<EntryReminderTime>
        get() = if (reminderEnabled) normalizeReminderTimes(reminders.ifEmpty { listOf(EntryReminderTime()) }) else emptyList()

    /** 安全的目标值：`DONE` / `TARGET` 至少 1（计数上限），`LOG_ONLY` 可 0。 */
    val safeDailyTarget: Double
        get() = when (target) {
            EntryTarget.DONE -> 1.0
            EntryTarget.TARGET -> dailyTarget.coerceIn(1e-9, EntryMaxValue)
            EntryTarget.LOG_ONLY -> 0.0
        }

    /**
     * 目标是否为计数型（整数值展示，不显示小数）。
     *
     * 打卡一律整数：一次点击 / 每日 N 次都是次数；计数项的**直接录入**是测量值
     * （体重 62.5kg），按小数位展示。
     */
    val isCountTarget: Boolean
        get() = inputMode == EntryInputMode.Step || form == EntryForm.CHECK || target == EntryTarget.DONE

    /** 安全的步进档位（非空，步长钳到正值）。 */
    val safeSteps: List<EntryStep>
        get() = steps.take(EntryMaxSteps).map { EntryStep(it.step.coerceIn(1e-9, EntryMaxValue)) }
            .ifEmpty { listOf(EntryStep(1.0)) }

    val safeStepIndex: Int
        get() = stepIndex.coerceIn(0, safeSteps.lastIndex)

    val primaryStep: Double
        get() = safeSteps[safeStepIndex].step

    /** 测量字段（记数高级配置）；UI 至少展示一个。 */
    val measuredFields: List<EntryField>
        get() = fields.filter { it.isMeasured }

    val derivedFields: List<EntryField>
        get() = fields.filter { it.isDerived }

    /** 有效字段：未配置多字段时视为单值字段 `f1`。 */
    val effectiveFields: List<EntryField>
        get() = fields.ifEmpty { listOf(EntryField(id = "f1")) }

    /** 归一化：钳制字段 / 步长 / 标签 / 提醒，保证写盘形状稳定。 */
    fun normalized(): Entry {
        val base = migratedLegacyColor()
        val measured = base.fields.filter { it.isMeasured }.take(EntryMaxMeasuredFields)
        val derived = base.fields.filter { it.isDerived }.take(EntryMaxDerivedFields)
        val fieldsSafe = if (base.fields.isEmpty()) base.fields else measured + derived
        return base.copy(
            name = base.name.trim().take(80),
            dailyTarget = when (base.target) {
                EntryTarget.DONE -> 1.0
                EntryTarget.TARGET -> base.dailyTarget.coerceIn(1e-9, EntryMaxValue)
                EntryTarget.LOG_ONLY -> 0.0
            },
            decimals = base.decimals.coerceIn(0, EntryMaxDecimals),
            interval = base.interval.coerceIn(1, 30),
            timesPerWeek = base.timesPerWeek.coerceIn(1, 7),
            weekdays = base.weekdays.filterTo(LinkedHashSet()) { it in 1..7 }.let { days ->
                if (base.frequencyKind == EntryFrequencyKind.WEEKDAYS && days.isEmpty()) {
                    linkedSetOf(1)
                } else {
                    days
                }
            },
            steps = if (base.form == EntryForm.COUNT) {
                base.steps.take(EntryMaxSteps).map { EntryStep(it.step.coerceIn(1e-9, EntryMaxValue)) }
            } else {
                emptyList()
            },
            stepIndex = base.stepIndex.coerceAtLeast(0),
            fields = fieldsSafe,
            tags = base.tags.map { it.trim().take(20) }.filter { it.isNotEmpty() }.distinct().take(EntryMaxTags),
            reminders = if (base.reminderEnabled) normalizeReminderTimes(base.reminders.ifEmpty { listOf(EntryReminderTime()) }) else base.reminders,
            snoozeMinutes = base.snoozeMinutes.coerceIn(EntryMinSnoozeMinutes, EntryMaxSnoozeMinutes),
        )
    }
}

/** 旧版本写死的默认色（Custom + 绿）：读 / 写归一化时迁回主题主色。 */
private const val EntryLegacyDefaultColor = 0xFF4CAF50.toInt()

/** 旧默认色迁移：只有「自定义且仍是旧默认绿」才迁到主题主色，用户改过的颜色原样保留。 */
fun Entry.migratedLegacyColor(): Entry = if (colorSource == ColorSource.Custom && color == EntryLegacyDefaultColor) {
    copy(colorSource = ColorSource.Theme, colorThemeKey = ThemeColorKey.Primary, color = 0)
} else {
    this
}

/**
 * 一条记录事件：唯一的写入形态。
 *
 * - 打卡：`value = 1.0`；
 * - 步进：`value = ±step`（负向修正保留为一条 `-step` 事件）；
 * - 记数：`value` 非空（多字段时按字段 id 存在 [EntryEvent.values]）；
 * - 随记：`text` 非空，可带 [tags]。
 */
@Serializable
@Keep
data class EntryEvent(
    val id: String = UUID.randomUUID().toString(),
    val entryId: String,
    /** 事件发生时刻（epoch millis）；补记时为补记的那段时间。 */
    val ts: Long,
    /** ts 所属本地 epochDay（冗余存储，便于按天索引与统计）。 */
    val day: Long,
    /** 单值 / 步进事件的值；打卡固定 1.0；随记为 null。 */
    val value: Double? = null,
    /** 多字段记数的字段值（key = 字段 id）；单值记数可只填 [value]。 */
    val values: Map<String, Double> = emptyMap(),
    /** 随记正文。 */
    val text: String? = null,
    /** 随记勾选的标签（记录项级定义的子集）。 */
    val tags: List<String> = emptyList(),
    /** 数值事件的备注。 */
    val note: String? = null,
    /** 保存时刻（epoch millis）。 */
    val recordedAt: Long = ts,
    /** 显式跳过日（不算记录 / 完成，不扣分不破连击）；不占数值或文本。 */
    val skip: Boolean = false,
) {
    /** 是否补录（事件时间明显早于保存时间）。 */
    val isBackfill: Boolean
        get() = recordedAt - ts > EntryBackfillThresholdMillis

    /** 该事件对「标量值」的贡献：单值取 [value]，多字段取主测量字段（`f1`）。 */
    fun primaryValue(): Double? = value ?: values.values.firstOrNull()

    companion object {
        /** 依据 [ts] 的本地日期构造事件（day 由调用方用当前时区给出，见 [epochDayOf]）。 */
        fun of(
            entryId: String,
            ts: Long,
            value: Double? = null,
            values: Map<String, Double> = emptyMap(),
            text: String? = null,
            tags: List<String> = emptyList(),
            note: String? = null,
            recordedAt: Long = System.currentTimeMillis(),
            day: Long = java.time.Instant.ofEpochMilli(ts).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay(),
        ): EntryEvent = EntryEvent(
            entryId = entryId,
            ts = ts,
            day = day,
            value = value,
            values = values,
            text = text,
            tags = tags,
            note = note,
            recordedAt = recordedAt,
        )
    }
}

/** 记录项的统一投影（`EntryConfig` 的读写入口）。 */
@Serializable
@Keep
data class EntryConfig(
    val entries: List<Entry> = emptyList(),
    val events: List<EntryEvent> = emptyList(),
) {
    /** 事件量大（单记录项上限 2 万），按记录项分桶一次；所有读取都复用这份索引。 */
    private val entriesById: Map<String, Entry> by lazy { entries.associateBy { it.id } }

    private val eventsByEntry: Map<String, List<EntryEvent>> by lazy { events.groupBy { it.entryId } }

    private val sortedEventsByEntry: Map<String, List<EntryEvent>> by lazy {
        eventsByEntry.mapValues { (_, list) ->
            list.sortedWith(compareBy<EntryEvent>({ it.ts }, { it.recordedAt }))
        }
    }

    val hasEntries: Boolean get() = entries.isNotEmpty()

    fun entryById(id: String): Entry? = entriesById[id]

    /** 某记录项的全部事件（按时刻升序，同刻按 recordedAt 升序）。 */
    fun eventsOf(entryId: String): List<EntryEvent> = sortedEventsByEntry[entryId].orEmpty()

    /** 某记录项某天的事件（只排序当天子集，不扫全量历史）。 */
    fun eventsOfDay(entryId: String, day: Long): List<EntryEvent> = eventsByEntry[entryId]
        .orEmpty()
        .filter { it.day == day }
        .sortedWith(compareBy<EntryEvent>({ it.ts }, { it.recordedAt }))

    /** 某记录项某天是否存在任意事件；只做分桶命中，不排序。 */
    fun hasEventOn(entryId: String, day: Long): Boolean = eventsByEntry[entryId].orEmpty().any { it.day == day }

    /** 删除记录项并连带清理其全部事件。 */
    fun deleteEntry(entryId: String): EntryConfig = copy(
        entries = entries.filterNot { it.id == entryId },
        events = events.filterNot { it.entryId == entryId },
    )

    /**
     * 追加一条事件；超过 [EntryMaxEventsPerEntry] 或记录项不存在时返回 null（调用方提示）。
     */
    fun addEvent(event: EntryEvent): EntryConfig? {
        if (entryById(event.entryId) == null) return null
        // 总量都未到上限时无需按记录项计数，避免测试 / 批量补录时的 O(E²)。
        if (events.size >= EntryMaxEventsPerEntry &&
            events.count { it.entryId == event.entryId } >= EntryMaxEventsPerEntry
        ) {
            return null
        }
        return copy(events = events + event)
    }

    /** 撤销最后一条事件（按 ts / recordedAt 倒序）；没有事件返回 this。 */
    fun undoLast(entryId: String): EntryConfig {
        val last = eventsOf(entryId).lastOrNull() ?: return this
        return copy(events = events.filterNot { it.id == last.id })
    }

    /** 删除指定事件（改历史 / 删除单条）。 */
    fun removeEvent(eventId: String): EntryConfig = copy(events = events.filterNot { it.id == eventId })

    /** 新增 / 覆盖一个记录项（id 相同即覆盖）。 */
    fun upsertEntry(entry: Entry): EntryConfig {
        val safe = entry.normalized()
        val exists = entries.any { it.id == safe.id }
        val next = entries.map { if (it.id == safe.id) safe else it } + if (exists) emptyList() else listOf(safe)
        return copy(entries = next)
    }

    /** 批量覆盖（迁移 / 备份恢复用）。 */
    fun replaceAll(entries: List<Entry>, events: List<EntryEvent>): EntryConfig = EntryConfig(
        entries = entries.map { it.normalized() },
        events = events,
    )

    /** 日账本缓存：同一份配置内所有派生统计复用（详情页多处取数只扫一次事件）。 */
    private val ledgersByEntry: Map<Entry, Lazy<EntryDayLedger>> by lazy {
        entries.associateWith { entry -> lazy { entry.dayLedgerOf(eventsOf(entry.id)) } }
    }

    internal fun ledgerFor(entry: Entry): EntryDayLedger = ledgersByEntry[entry]?.value ?: entry.dayLedgerOf(eventsOf(entry.id))
}
