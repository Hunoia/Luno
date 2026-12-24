package hunoia.luno.records.ledger

import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDefinition
import hunoia.luno.config.model.records.LedgerDefinitionKind
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.LedgerMaxDefinitions
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * 记账 CSV 导入 / 导出（纯函数，便于单测）。
 *
 * 列：`日期,类型,分类,账户,对方账户,金额,备注,来源ID`
 * - 类型：支出 / 收入 / 转账
 * - 转账：账户 = 转出、对方账户 = 转入、分类留空
 * - 来源ID：可选，导入时写进 [LedgerEntry.sourceKey] 用于去重（重复导入不产生重复流水）
 *
 * 与配置备份（JSON 域）完全独立：这里只处理「流水表」，分类 / 账户按名称匹配、缺失自动建。
 */
private val HeaderLabels = listOf("日期", "类型", "分类", "账户", "对方账户", "金额", "备注", "来源ID")

/** 导入解析结果：待建定义 + 待插入条目 + 统计（都不落库，由 UI 层写回）。 */
data class LedgerImportPlan(
    val newDefinitions: List<LedgerDefinition>,
    val entries: List<LedgerEntry>,
    val skippedRows: Int,
    val totalRows: Int,
) {
    val isEmpty: Boolean get() = entries.isEmpty() && skippedRows == 0
}

/** 把整份记账导出成 CSV 文本（按日期、录入时刻稳定排序）。 */
fun encodeLedgerCsv(config: LedgerConfig): String {
    val byId = config.definitions.associateBy { it.id }
    val sb = StringBuilder()
    sb.append(HeaderLabels.joinToString(",") { escapeCsv(it) }).append("\r\n")
    config.entries
        .sortedWith(compareBy({ it.occurredEpochDay }, { it.createdAtMillis }))
        .forEach { entry ->
            val type = when {
                entry.isTransfer -> "转账"
                entry.direction == LedgerDirection.EXPENSE -> "支出"
                else -> "收入"
            }
            val categoryName = byId[entry.categoryId]?.name.orEmpty()
            val accountName = byId[entry.accountId]?.name.orEmpty()
            val toAccountName = entry.transferAccountId?.let { byId[it]?.name }.orEmpty()
            val fields = listOf(
                LocalDate.ofEpochDay(entry.occurredEpochDay).toString(),
                type,
                categoryName,
                accountName,
                toAccountName,
                formatCsvAmount(entry.amountMinor),
                entry.note,
                entry.sourceKey.orEmpty(),
            )
            sb.append(fields.joinToString(",") { escapeCsv(it) }).append("\r\n")
        }
    return sb.toString()
}

/**
 * 解析 CSV 文本，生成 [LedgerImportPlan]。
 *
 * [config] 作为匹配基线：分类按「方向 + 名称」、账户按「名称」复用；缺失的定义自动建
 * （受 [LedgerMaxDefinitions] 上限保护，超出则跳过该行）。[sourceKey] 已存在的条目会被跳过。
 */
fun parseLedgerCsv(text: String, config: LedgerConfig): LedgerImportPlan {
    val rows = parseCsvRecords(text.removePrefix("\uFEFF"))
    if (rows.isEmpty()) return LedgerImportPlan(emptyList(), emptyList(), 0, 0)

    val header = rows.first()
    val index = header.withIndex().associate { (i, name) -> name.trim() to i }
    fun col(row: List<String>, vararg names: String): String {
        for (name in names) {
            val i = index[name] ?: continue
            if (i in row.indices) return row[i].trim()
        }
        return ""
    }

    val existingSourceKeys = config.entries.mapNotNull { it.sourceKey }.toHashSet()
    val seenSourceKeys = HashSet<String>()

    // 工作副本：随解析推进增量维护，保证同一文件内的新定义可被后续行复用。
    val definitions = config.definitions.toMutableList()
    val newDefinitions = mutableListOf<LedgerDefinition>()
    val entries = mutableListOf<LedgerEntry>()
    var nextSort = (definitions.maxOfOrNull { it.sortOrder } ?: 0) + 1
    var nextAccountSort = nextSort
    var skipped = 0

    fun findOrCreateCategory(name: String, direction: LedgerDirection): LedgerDefinition? {
        definitions.firstOrNull { it.isCategory && it.direction == direction && it.name == name }?.let { return it }
        if (definitions.size >= LedgerMaxDefinitions) return null
        val def = LedgerDefinition(
            id = UUID.randomUUID().toString(),
            kind = LedgerDefinitionKind.CATEGORY,
            name = name,
            sortOrder = nextSort++,
            direction = direction,
        )
        definitions += def
        newDefinitions += def
        return def
    }

    fun findOrCreateAccount(name: String): LedgerDefinition? {
        definitions.firstOrNull { it.isAccount && it.name == name }?.let { return it }
        if (definitions.size >= LedgerMaxDefinitions) return null
        val def = LedgerDefinition(
            id = UUID.randomUUID().toString(),
            kind = LedgerDefinitionKind.ACCOUNT,
            name = name,
            sortOrder = nextAccountSort++,
        )
        definitions += def
        newDefinitions += def
        return def
    }

    var totalRows = 0
    for (row in rows.drop(1)) {
        if (row.all { it.isBlank() }) continue
        totalRows++
        val dateText = col(row, "日期", "date")
        val typeText = col(row, "类型", "type")
        val categoryName = col(row, "分类", "category")
        val accountName = col(row, "账户", "account")
        val toAccountName = col(row, "对方账户", "转入账户", "toAccount", "to_account")
        val amountText = col(row, "金额", "amount").replace(",", "")
        val note = col(row, "备注", "note")
        val sourceId = col(row, "来源ID", "来源", "sourceId", "source_id")

        val date = parseLedgerDate(dateText)
        if (date == null) {
            skipped++
            continue
        }
        val amountMinor = parseCsvAmountMinor(amountText)
        if (amountMinor == null) {
            skipped++
            continue
        }
        if (!sourceId.isBlank() && (sourceId in existingSourceKeys || sourceId in seenSourceKeys)) {
            skipped++
            continue
        }

        val kind = when (typeText) {
            "支出", "expense", "EXPENSE" -> LedgerEntryKind.NORMAL
            "收入", "income", "INCOME" -> LedgerEntryKind.NORMAL
            "转账", "还款", "transfer", "TRANSFER" -> LedgerEntryKind.TRANSFER
            "退款", "refund", "REFUND" -> LedgerEntryKind.NORMAL
            else -> null
        }
        if (kind == null) {
            skipped++
            continue
        }

        val entry: LedgerEntry = if (kind == LedgerEntryKind.TRANSFER) {
            if (accountName.isBlank() || toAccountName.isBlank()) {
                skipped++
                continue
            }
            val from = findOrCreateAccount(accountName)
            val to = findOrCreateAccount(toAccountName)
            if (from == null || to == null) {
                skipped++
                continue
            }
            LedgerEntry(
                id = UUID.randomUUID().toString(),
                kind = LedgerEntryKind.TRANSFER,
                direction = LedgerDirection.EXPENSE,
                amountMinor = amountMinor,
                accountId = from.id,
                transferAccountId = to.id,
                occurredEpochDay = date.first.toEpochDay(),
                createdAtMillis = date.second,
                note = note,
                sourceKey = sourceId.ifBlank { null },
            )
        } else {
            val direction = when (typeText) {
                "收入", "income", "INCOME", "退款", "refund", "REFUND" -> LedgerDirection.INCOME
                else -> LedgerDirection.EXPENSE
            }
            if (categoryName.isBlank()) {
                skipped++
                continue
            }
            val category = findOrCreateCategory(categoryName, direction)
            val account = findOrCreateAccount(accountName.ifBlank { DefaultAccountName })
            if (category == null || account == null) {
                skipped++
                continue
            }
            LedgerEntry(
                id = UUID.randomUUID().toString(),
                kind = LedgerEntryKind.NORMAL,
                direction = direction,
                amountMinor = amountMinor,
                categoryId = category.id,
                accountId = account.id,
                occurredEpochDay = date.first.toEpochDay(),
                createdAtMillis = date.second,
                note = note,
                sourceKey = sourceId.ifBlank { null },
            )
        }
        if (!sourceId.isBlank()) seenSourceKeys += sourceId
        entries += entry
    }

    return LedgerImportPlan(
        newDefinitions = newDefinitions,
        entries = entries,
        skippedRows = skipped,
        totalRows = totalRows,
    )
}

/** 无账户行兜底账户名（导入时自动建）。 */
const val DefaultAccountName = "未指定"

private val DateFormats = listOf(
    DateTimeFormatter.ISO_LOCAL_DATE,
    DateTimeFormatter.ofPattern("yyyy/M/d"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy/M/d H:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
    DateTimeFormatter.ofPattern("yyyy/M/d H:mm"),
)

/** 解析日期，返回 (日期, createdAtMillis)；失败返回 null。 */
private fun parseLedgerDate(text: String): Pair<LocalDate, Long>? {
    val raw = text.trim()
    if (raw.isEmpty()) return null
    val normalized = raw.replace('T', ' ')
    for (fmt in DateFormats) {
        try {
            return if (fmt === DateTimeFormatter.ISO_LOCAL_DATE) {
                val d = LocalDate.parse(normalized, fmt)
                d to startOfDayMillis(d)
            } else if (normalized.length > 10) {
                val dt = LocalDateTime.parse(normalized, fmt)
                dt.toLocalDate() to dt.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            } else {
                val d = LocalDate.parse(normalized, fmt)
                d to startOfDayMillis(d)
            }
        } catch (_: Exception) {
            // try next format
        }
    }
    return null
}

private fun startOfDayMillis(date: LocalDate): Long = date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun parseCsvAmountMinor(text: String): Long? {
    if (text.isBlank()) return null
    return try {
        BigDecimal(text).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong().takeIf { it > 0 }
    } catch (_: NumberFormatException) {
        null
    }
}

private fun formatCsvAmount(minor: Long): String {
    val abs = if (minor < 0) -minor else minor
    return buildString {
        if (minor < 0) append('-')
        append(abs / 100)
        append('.')
        append((abs % 100).toString().padStart(2, '0'))
    }
}

internal fun escapeCsv(value: String): String {
    val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    if (!needsQuote) return value
    return "\"" + value.replace("\"", "\"\"") + "\""
}

/** 逐字符解析 CSV，支持引号、转义引号、字段内换行、CRLF / LF。 */
internal fun parseCsvRecords(text: String): List<List<String>> {
    val records = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            inQuotes -> {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            }

            c == '"' -> inQuotes = true

            c == ',' -> {
                row += field.toString()
                field.setLength(0)
            }

            c == '\r' -> {
                // 结束一行（吞掉紧随的 \n）
                row += field.toString()
                field.setLength(0)
                if (row.any { it.isNotEmpty() }) records += row
                row = mutableListOf()
                if (i + 1 < text.length && text[i + 1] == '\n') i++
            }

            c == '\n' -> {
                row += field.toString()
                field.setLength(0)
                if (row.any { it.isNotEmpty() }) records += row
                row = mutableListOf()
            }

            else -> field.append(c)
        }
        i++
    }
    // 末尾未换行的最后一行
    if (field.isNotEmpty() || row.isNotEmpty()) {
        row += field.toString()
        if (row.any { it.isNotEmpty() }) records += row
    }
    return records
}
