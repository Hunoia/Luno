package hunoia.luno.records.record

import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryDailyAggregate
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.EntryField
import hunoia.luno.config.model.records.EntryForm
import hunoia.luno.config.model.records.EntryGoalDirection
import hunoia.luno.config.model.records.EntryReminderTime
import hunoia.luno.config.model.records.EntryStep
import hunoia.luno.config.model.records.EntryTarget
import hunoia.luno.config.model.records.normalized
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.records.ledger.escapeCsv
import hunoia.luno.records.ledger.parseCsvRecords
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * 记录项 CSV 导出 / 导入（纯函数）。
 *
 * 一行 = 一个事件；没有事件的记录项也占一行（事件列留空）。
 * 列分两段：记录项定义 + 事件；重复的 entryId 只解析一次定义。
 * 导入只补新增：已有 entryId 不覆盖定义、已有 eventId 跳过（按 eventId 去重，重复导入幂等）。
 */
private val EntryCsvHeader = listOf(
    "entryId",
    "entryName",
    "form",
    "target",
    "dailyTarget",
    "unit",
    "decimals",
    "goalDirection",
    "interval",
    "dailyAggregate",
    "steps",
    "fieldsJson",
    "tagsJson",
    "reminderEnabled",
    "remindersJson",
    "snoozeMinutes",
    "allowNegative",
    "stepIndex",
    "archived",
    "createdAt",
    "eventId",
    "ts",
    "day",
    "value",
    "valuesJson",
    "text",
    "tags",
    "note",
    "skip",
    "recordedAt",
)

/** 导入解析结果：待新增的记录项 / 事件与跳过行数（都不落库，由 UI 确认后写回）。 */
data class EntryImportPlan(
    val newEntries: List<Entry>,
    val events: List<EntryEvent>,
    val skippedRows: Int,
    val totalRows: Int,
) {
    val isEmpty: Boolean get() = newEntries.isEmpty() && events.isEmpty() && skippedRows == 0
}

/** 整份记录项（定义 + 全部事件）导出为 CSV 文本。 */
fun encodeEntryCsv(config: EntryConfig): String {
    val sb = StringBuilder()
    sb.append(EntryCsvHeader.joinToString(",") { escapeCsv(it) }).append("\r\n")
    val fieldsSer = ListSerializer(EntryField.serializer())
    val tagsSer = ListSerializer(String.serializer())
    val remindersSer = ListSerializer(EntryReminderTime.serializer())
    val mapSer = MapSerializer(String.serializer(), Double.serializer())
    config.entries.sortedWith(compareBy({ it.createdAt }, { it.id })).forEach { entry ->
        val entryCols = listOf(
            entry.id,
            entry.name,
            entry.form.name,
            entry.target.name,
            entry.dailyTarget.toString(),
            entry.unit,
            entry.decimals.toString(),
            entry.goalDirection.name,
            entry.interval.toString(),
            entry.dailyAggregate.name,
            entry.steps.joinToString("|") { it.step.toString() },
            entry.fields.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString(fieldsSer, it) }.orEmpty(),
            entry.tags.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString(tagsSer, it) }.orEmpty(),
            entry.reminderEnabled.toString(),
            entry.reminders.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString(remindersSer, it) }.orEmpty(),
            entry.snoozeMinutes.toString(),
            entry.allowNegative.toString(),
            entry.stepIndex.toString(),
            entry.archived.toString(),
            entry.createdAt.toString(),
        )
        val events = config.eventsOf(entry.id).ifEmpty { null }
        if (events == null) {
            sb.append((entryCols + List(10) { "" }).joinToString(",") { escapeCsv(it) }).append("\r\n")
        } else {
            events.forEach { ev ->
                val eventCols = listOf(
                    ev.id,
                    ev.ts.toString(),
                    ev.day.toString(),
                    ev.value?.toString().orEmpty(),
                    ev.values.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString(mapSer, it) }.orEmpty(),
                    ev.text.orEmpty(),
                    ev.tags.takeIf { it.isNotEmpty() }?.let { JsonSerializer.globalJson.encodeToString(tagsSer, it) }.orEmpty(),
                    ev.note.orEmpty(),
                    ev.skip.toString(),
                    ev.recordedAt.toString(),
                )
                sb.append((entryCols + eventCols).joinToString(",") { escapeCsv(it) }).append("\r\n")
            }
        }
    }
    return sb.toString()
}

/** 解析 CSV 文本，生成导入计划（[current] 做去重 / 已有定义基线）。 */
fun parseEntryCsv(text: String, current: EntryConfig): EntryImportPlan {
    val rows = parseCsvRecords(text.removePrefix("\uFEFF"))
    if (rows.isEmpty()) return EntryImportPlan(emptyList(), emptyList(), 0, 0)
    val header = rows.first()
    val index = header.withIndex().associate { (i, name) -> name.trim() to i }
    fun col(row: List<String>, name: String): String {
        val i = index[name] ?: return ""
        return if (i in row.indices) row[i] else ""
    }
    fun colAny(row: List<String>, vararg names: String): String = names.firstNotNullOfOrNull { name ->
        if (name in index) col(row, name).takeIf { it.isNotEmpty() } else null
    }.orEmpty()

    val existingEntryIds = current.entries.mapTo(HashSet()) { it.id }
    val existingEventIds = current.events.mapTo(HashSet()) { it.id }
    val newEntries = mutableListOf<Entry>()
    val events = mutableListOf<EntryEvent>()
    val seenEntryIds = HashSet<String>()
    val seenEventIds = HashSet<String>()
    var skipped = 0
    var total = 0

    val fieldsSer = ListSerializer(EntryField.serializer())
    val tagsSer = ListSerializer(String.serializer())
    val remindersSer = ListSerializer(EntryReminderTime.serializer())
    val mapSer = MapSerializer(String.serializer(), Double.serializer())

    fun parseBool(value: String, default: Boolean): Boolean = when (value.trim().lowercase()) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        "" -> default
        else -> default
    }

    fun parseEntry(row: List<String>, entryId: String): Entry? = runCatching {
        val decimals = col(row, "decimals").toIntOrNull() ?: 1
        val interval = col(row, "interval").toIntOrNull() ?: 1
        val steps = col(row, "steps").split("|").mapNotNull { it.trim().toDoubleOrNull() }.filter { it > 0.0 }
            .map { EntryStep(it) }
        val fields = col(row, "fieldsJson").takeIf { it.isNotBlank() }?.let {
            JsonSerializer.globalJson.decodeFromString(fieldsSer, it)
        }.orEmpty()
        val tags = col(row, "tagsJson").takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.startsWith("[")) {
                JsonSerializer.globalJson.decodeFromString(tagsSer, raw)
            } else {
                raw.split("|").filter { it.isNotBlank() }
            }
        }.orEmpty()
        val reminders = col(row, "remindersJson").takeIf { it.isNotBlank() }?.let {
            JsonSerializer.globalJson.decodeFromString(remindersSer, it)
        }.orEmpty()
        Entry(
            id = entryId,
            name = col(row, "entryName").ifBlank { entryId },
            form = EntryForm.valueOf(col(row, "form").ifBlank { EntryForm.CHECK.name }),
            target = EntryTarget.valueOf(col(row, "target").ifBlank { EntryTarget.DONE.name }),
            dailyTarget = col(row, "dailyTarget").toDoubleOrNull() ?: 1.0,
            unit = col(row, "unit"),
            decimals = decimals,
            goalDirection = EntryGoalDirection.valueOf(col(row, "goalDirection").ifBlank { EntryGoalDirection.NEUTRAL.name }),
            interval = interval,
            dailyAggregate = EntryDailyAggregate.valueOf(col(row, "dailyAggregate").ifBlank { EntryDailyAggregate.Last.name }),
            steps = steps,
            fields = fields,
            tags = tags,
            reminderEnabled = parseBool(col(row, "reminderEnabled"), false),
            reminders = reminders,
            snoozeMinutes = col(row, "snoozeMinutes").toIntOrNull() ?: hunoia.luno.config.model.records.EntryDefaultSnoozeMinutes,
            allowNegative = parseBool(col(row, "allowNegative"), true),
            stepIndex = col(row, "stepIndex").toIntOrNull() ?: 0,
            archived = parseBool(col(row, "archived"), false),
            createdAt = col(row, "createdAt").toLongOrNull() ?: 0L,
        ).normalized()
    }.getOrNull()

    fun parseEvent(row: List<String>, entryId: String): EntryEvent? = runCatching {
        val eventId = col(row, "eventId")
        val ts = col(row, "ts").toLongOrNull() ?: return null
        val day = col(row, "day").toLongOrNull() ?: return null
        val value = col(row, "value").takeIf { it.isNotBlank() }?.toDoubleOrNull()
        if (col(row, "value").isNotBlank() && value == null) return null
        val values = col(row, "valuesJson").takeIf { it.isNotBlank() }?.let {
            JsonSerializer.globalJson.decodeFromString(mapSer, it)
        }.orEmpty()
        val tags = col(row, "tags").takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.startsWith("[")) JsonSerializer.globalJson.decodeFromString(tagsSer, raw) else raw.split("|").filter { it.isNotBlank() }
        }.orEmpty()
        val text = col(row, "text").ifBlank { null }
        val note = col(row, "note").ifBlank { null }
        EntryEvent(
            id = eventId,
            entryId = entryId,
            ts = ts,
            day = day,
            value = value,
            values = values,
            text = text,
            tags = tags,
            note = note,
            recordedAt = col(row, "recordedAt").toLongOrNull() ?: ts,
            skip = parseBool(col(row, "skip"), false),
        )
    }.getOrNull()

    for (row in rows.drop(1)) {
        if (row.all { it.isBlank() }) continue
        total++
        val entryId = colAny(row, "entryId", "entry_id")
        if (entryId.isBlank()) {
            skipped++
            continue
        }
        if (entryId !in existingEntryIds && entryId !in seenEntryIds) {
            val parsed = parseEntry(row, entryId)
            if (parsed == null) {
                skipped++
                continue
            }
            newEntries += parsed
            seenEntryIds += entryId
        }
        val eventId = colAny(row, "eventId", "event_id")
        if (eventId.isBlank()) continue
        if (eventId in existingEventIds || !seenEventIds.add(eventId)) {
            skipped++
            continue
        }
        val event = parseEvent(row, entryId)
        if (event == null) {
            seenEventIds.remove(eventId)
            skipped++
            continue
        }
        events += event
    }
    return EntryImportPlan(newEntries = newEntries, events = events, skippedRows = skipped, totalRows = total)
}

/** 把导入计划合入当前配置（纯函数；批量写入由仓库事务完成同一结果）。 */
fun EntryConfig.mergedWith(plan: EntryImportPlan): EntryConfig = copy(
    entries = entries + plan.newEntries,
    events = events + plan.events,
)
