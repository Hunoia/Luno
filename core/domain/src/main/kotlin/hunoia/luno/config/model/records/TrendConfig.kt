package hunoia.luno.config.model.records

import androidx.annotation.Keep
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.ThemeColorKey
import kotlinx.serialization.Serializable
import java.util.UUID

/** 单个指标最多保留的记录数：手动录入场景下 2 万条已足够覆盖多年。 */
const val TrendMaxEntriesPerMetric = 20_000

/** 单指标小数位上限。 */
const val TrendMaxDecimals = 4

/** 一个指标最多几个测量字段。 */
const val TrendMaxMeasuredFields = 4

/** 一个指标最多几个派生字段。 */
const val TrendMaxDerivedFields = 2

/** 一个指标字段总数上限（测量 + 派生）。 */
const val TrendMaxFields = TrendMaxMeasuredFields + TrendMaxDerivedFields

/** 每条记录备注长度上限。 */
const val TrendMaxNoteLength = 500

/** 记录时间早于保存时间超过这个阈值，视为补录。 */
const val TrendBackfillThresholdMillis = 60L * 60L * 1000L

/** 目标方向只影响涨跌颜色与「是否达标」，不影响曲线本身。 */
@Serializable
@Keep
enum class TrendGoalDirection {
    LOWER_IS_BETTER,
    HIGHER_IS_BETTER,
    NEUTRAL,
}

/** 字段类型：测量字段直接录入；派生字段由公式算出。 */
@Serializable
@Keep
enum class TrendFieldKind {
    MEASURED,
    DERIVED,
}

/**
 * 指标里的一个字段。
 *
 * [id] 是稳定标识（`f1`..`f4` / `d1`..`d2`）：改名、调序不变，记录按 id 存值。
 * 派生字段的 [formula] 只引用测量字段，例如 `{f1}-{f2}`；结果不落盘。
 */
@Serializable
@Keep
data class TrendField(
    val id: String,
    val name: String = "",
    val kind: TrendFieldKind = TrendFieldKind.MEASURED,
    val formula: String = "",
    val target: Double? = null,
    val goalDirection: TrendGoalDirection = TrendGoalDirection.NEUTRAL,
    val visible: Boolean = true,
) {
    val isMeasured: Boolean get() = kind == TrendFieldKind.MEASURED

    val isDerived: Boolean get() = kind == TrendFieldKind.DERIVED
}

/**
 * 一个趋势指标。
 *
 * 与 [Habit] 刻意分开：习惯是「应打卡日 + 连续天数」的日历语义，趋势是
 * 「时间戳 + 数值」的时间序列语义。两者共用面板部件体系，但不共用数据模型。
 *
 * 字段共用指标级 [unit] / [decimals]：同一指标内不做量纲混排；不同量纲请拆两个指标，
 * 在对比页比较。
 */
@Serializable
@Keep
data class TrendMetric(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    /** 用户自定义单位（kg / cm / %……），空串表示只显示数字。 */
    val unit: String = "",
    /** 展示小数位，0..[TrendMaxDecimals]。 */
    val decimals: Int = 1,
    val colorSource: ColorSource = ColorSource.Custom,
    val colorThemeKey: ThemeColorKey = ThemeColorKey.Primary,
    val color: Int = 0xFF4CAF50.toInt(),
    /** 测量字段 + 派生字段；顺序即展示顺序，第一个是主字段。 */
    val fields: List<TrendField> = emptyList(),
    /** 每日提醒开关；当天已有记录时调度器会跳过。 */
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 8,
    val reminderMinute: Int = 0,
    val createdAt: Long = 0L,
) {
    /** 渲染端统一入口：按 [colorSource] 解析，主题切换时实时跟随。 */
    val colorSpec: ColorSpec
        get() = ColorSpec(colorSource, colorThemeKey, color)

    val safeDecimals: Int
        get() = decimals.coerceIn(0, TrendMaxDecimals)

    val measuredFields: List<TrendField>
        get() = fields.filter { it.isMeasured }

    val derivedFields: List<TrendField>
        get() = fields.filter { it.isDerived }

    /** 列表/卡片的头条字段：字段顺序的第一个。 */
    val primaryField: TrendField?
        get() = fields.firstOrNull()

    fun fieldById(id: String): TrendField? = fields.firstOrNull { it.id == id }

    fun fieldName(field: TrendField): String = field.name.trim().ifEmpty {
        if (field.isDerived) "" else name
    }
}

/**
 * 一条趋势记录。
 *
 * [fieldValues] 只存测量字段；派生字段读取时计算。允许只填部分字段。
 * [recordedAt] 是保存时刻，用来判断补录。
 */
@Serializable
@Keep
data class TrendEntry(
    val id: String = UUID.randomUUID().toString(),
    /** epoch millis，测量时刻；可补录。 */
    val atMillis: Long,
    /** fieldId -> 数值；只含测量字段。 */
    val fieldValues: Map<String, Double> = emptyMap(),
    val note: String = "",
    /** 保存时刻；0 = 未知。 */
    val recordedAt: Long = 0L,
) {
    fun valueOf(fieldId: String): Double? = fieldValues[fieldId]

    val hasValues: Boolean get() = fieldValues.isNotEmpty()

    /** 测量时刻明显早于保存时刻 → 补录。 */
    val isBackfilled: Boolean
        get() = recordedAt > 0L && atMillis < recordedAt - TrendBackfillThresholdMillis
}

/** 记录的**唯一写入点**：归一化参数、限制备注长度。调用方不要直接 `TrendEntry(...)`。 */
fun trendEntry(
    atMillis: Long,
    values: Map<String, Double>,
    note: String = "",
    recordedAt: Long = System.currentTimeMillis(),
    id: String = UUID.randomUUID().toString(),
): TrendEntry = TrendEntry(
    id = id,
    atMillis = atMillis,
    fieldValues = values.filterValues { it.isFinite() },
    note = note.trim().take(TrendMaxNoteLength),
    recordedAt = recordedAt,
)

/**
 * 趋势配置域：指标列表 + 按指标分组的记录。
 *
 * [entries] 的 key 是 metricId，value 按 [TrendEntry.atMillis] 升序保存；
 * 删除指标时连带删除其记录。
 */
@Serializable
@Keep
data class TrendConfig(
    val metrics: List<TrendMetric> = emptyList(),
    val entries: Map<String, List<TrendEntry>> = emptyMap(),
) {

    val hasMetrics: Boolean get() = metrics.isNotEmpty()

    fun metricById(id: String): TrendMetric? = metrics.firstOrNull { it.id == id }

    fun entriesOf(metricId: String): List<TrendEntry> = entries[metricId].orEmpty()

    fun addMetric(metric: TrendMetric): TrendConfig = copy(metrics = metrics + metric)

    /**
     * 更新指标定义；若删掉了字段，连带清掉记录里该字段的值（记录本身保留时间和备注）。
     */
    fun updateMetric(metric: TrendMetric): TrendConfig {
        val old = metricById(metric.id) ?: return this
        val removed = old.fields.map { it.id }.toSet() - metric.fields.map { it.id }.toSet()
        val nextEntries = if (removed.isEmpty()) {
            entries
        } else {
            entries.mapValues { (_, list) ->
                list.map { entry ->
                    if (entry.fieldValues.keys.none { it in removed }) entry else entry.copy(fieldValues = entry.fieldValues - removed)
                }
            }
        }
        return copy(
            metrics = metrics.map { if (it.id == metric.id) metric else it },
            entries = nextEntries,
        )
    }

    /** 删除指标并连带清理记录。 */
    fun deleteMetric(metricId: String): TrendConfig = copy(
        metrics = metrics.filterNot { it.id == metricId },
        entries = entries - metricId,
    )

    /**
     * 追加一条记录并保持时间升序；指标不存在、没有测量值、达到上限时返回 null。
     */
    fun addEntry(metricId: String, entry: TrendEntry): TrendConfig? {
        val metric = metricById(metricId) ?: return null
        val current = entriesOf(metricId)
        if (current.size >= TrendMaxEntriesPerMetric) return null
        val values = entry.fieldValues.filter { (key, value) ->
            value.isFinite() && metric.fields.any { it.id == key && it.isMeasured }
        }
        if (values.isEmpty()) return null
        val normalized = entry.copy(fieldValues = values, note = entry.note.take(TrendMaxNoteLength))
        val index = current.indexOfFirst { it.atMillis > normalized.atMillis }
        val next = if (index < 0) {
            current + normalized
        } else {
            current.toMutableList().also { it.add(index, normalized) }
        }
        return copy(entries = entries + (metricId to next))
    }

    /** 批量追加；每条独立校验，一次返回写入后的配置。 */
    fun addEntries(items: List<Pair<String, TrendEntry>>): TrendConfig = items.fold(this) { acc, (metricId, entry) -> acc.addEntry(metricId, entry) ?: acc }

    /** 更新一条记录（值 / 时间 / 备注），时间变化后重新排序。 */
    fun updateEntry(metricId: String, entry: TrendEntry): TrendConfig {
        val metric = metricById(metricId) ?: return this
        val current = entriesOf(metricId)
        if (current.none { it.id == entry.id }) return this
        val values = entry.fieldValues.filter { (key, value) ->
            value.isFinite() && metric.fields.any { it.id == key && it.isMeasured }
        }
        val normalized = entry.copy(fieldValues = values, note = entry.note.take(TrendMaxNoteLength))
        val next = current
            .map { if (it.id == entry.id) normalized else it }
            .sortedBy { it.atMillis }
        return copy(entries = entries + (metricId to next))
    }

    fun deleteEntry(metricId: String, entryId: String): TrendConfig {
        val current = entriesOf(metricId)
        if (current.none { it.id == entryId }) return this
        val next = current.filterNot { it.id == entryId }
        return copy(
            entries = if (next.isEmpty()) entries - metricId else entries + (metricId to next),
        )
    }
}

/** 面板部件参数：`internal.trend` 指向的具体指标。 */
@Serializable
@Keep
data class TrendWidgetParams(val metricId: String)
