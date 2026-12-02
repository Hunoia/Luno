package hunoia.luno.records.ledger

import hunoia.luno.config.model.LedgerConfig
import hunoia.luno.config.model.LedgerDirection
import hunoia.luno.config.model.LedgerEntry
import hunoia.luno.config.model.LedgerEntryError
import hunoia.luno.config.model.LedgerEntryKind
import hunoia.luno.config.model.LedgerMaxNoteLength
import hunoia.luno.config.model.validateEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** 自绘键盘按键；纯数据，reducer 可单测。 */
enum class LedgerAmountKey {
    D0,
    D1,
    D2,
    D3,
    D4,
    D5,
    D6,
    D7,
    D8,
    D9,
    Dot,
    DoubleZero,
    Backspace,
    Clear,
}

/**
 * 记一笔的单一草稿状态（architecture §8.4「一屏一状态」）。
 *
 * 金额用字符串保存（最多 2 位小数），落库前一次性转分；不在 UI 里累计浮点。
 */
data class LedgerEntryDraft(
    val kind: LedgerEntryKind = LedgerEntryKind.NORMAL,
    val direction: LedgerDirection = LedgerDirection.EXPENSE,
    val amountText: String = "",
    val categoryId: String = "",
    val accountId: String = "",
    val transferAccountId: String = "",
    val note: String = "",
    val occurredEpochDay: Long = LocalDate.now().toEpochDay(),
) {
    /** 键盘输入：整数位最多 9 位、小数最多 2 位、总长 12。 */
    fun press(key: LedgerAmountKey): LedgerEntryDraft = copy(amountText = pressAmount(amountText, key))

    fun amountMinor(): Long? = parseAmountMinor(amountText)

    fun buildEntry(id: String = java.util.UUID.randomUUID().toString(), createdAtMillis: Long = System.currentTimeMillis()): LedgerEntry =
        LedgerEntry(
            id = id,
            kind = kind,
            direction = direction,
            amountMinor = amountMinor() ?: 0L,
            categoryId = if (kind == LedgerEntryKind.TRANSFER) "" else categoryId,
            accountId = accountId,
            transferAccountId = transferAccountId.takeIf { kind == LedgerEntryKind.TRANSFER && it.isNotBlank() },
            occurredEpochDay = occurredEpochDay,
            createdAtMillis = createdAtMillis,
            note = note.trim().take(LedgerMaxNoteLength),
        )

    fun validate(config: LedgerConfig): LedgerEntryError? {
        if (amountMinor() == null) return LedgerEntryError.AMOUNT_INVALID
        return config.validateEntry(buildEntry())
    }

    fun switchKind(next: LedgerEntryKind): LedgerEntryDraft = copy(
        kind = next,
        categoryId = if (next == LedgerEntryKind.TRANSFER) "" else categoryId,
        transferAccountId = if (next == LedgerEntryKind.TRANSFER) transferAccountId else "",
    )

    fun switchDirection(next: LedgerDirection): LedgerEntryDraft = if (next == direction) {
        this
    } else {
        copy(direction = next, categoryId = "")
    }

    companion object {
        fun fromEntry(entry: LedgerEntry): LedgerEntryDraft = LedgerEntryDraft(
            kind = entry.kind,
            direction = entry.direction,
            amountText = formatAmountInput(entry.amountMinor),
            categoryId = entry.categoryId,
            accountId = entry.accountId,
            transferAccountId = entry.transferAccountId.orEmpty(),
            note = entry.note,
            occurredEpochDay = entry.occurredEpochDay,
        )
    }
}

/** 「1234.56」→ 123456 分；非法或非正数返回 null。 */
fun parseAmountMinor(text: String): Long? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed == ".") return null
    return runCatching {
        val value = BigDecimal(trimmed)
        if (value.signum() <= 0) return null
        value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
}

/** 分 → 输入框文本（编辑回填）。 */
fun formatAmountInput(amountMinor: Long): String =
    "${amountMinor / 100}.${(amountMinor % 100).toString().padStart(2, '0')}"

/** 有符号金额 → 输入框文本（期初余额可负）。 */
fun formatSignedAmountInput(amountMinor: Long): String {
    val sign = if (amountMinor < 0) "-" else ""
    val abs = kotlin.math.abs(amountMinor)
    return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/** 有符号金额文本 → 分；0 合法，非法返回 null。 */
fun parseSignedAmountMinor(text: String): Long? {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed == "-" || trimmed == ".") return null
    return runCatching {
        BigDecimal(trimmed).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
}

private fun pressAmount(text: String, key: LedgerAmountKey): String = when (key) {
    LedgerAmountKey.Backspace -> text.dropLast(1)
    LedgerAmountKey.Clear -> ""
    LedgerAmountKey.Dot -> when {
        '.' in text -> text
        text.isEmpty() -> "0."
        else -> "$text."
    }

    LedgerAmountKey.DoubleZero -> appendDigit(appendDigit(text, '0'), '0')
    else -> appendDigit(text, digitOf(key))
}

private fun digitOf(key: LedgerAmountKey): Char = when (key) {
    LedgerAmountKey.D0 -> '0'
    LedgerAmountKey.D1 -> '1'
    LedgerAmountKey.D2 -> '2'
    LedgerAmountKey.D3 -> '3'
    LedgerAmountKey.D4 -> '4'
    LedgerAmountKey.D5 -> '5'
    LedgerAmountKey.D6 -> '6'
    LedgerAmountKey.D7 -> '7'
    LedgerAmountKey.D8 -> '8'
    LedgerAmountKey.D9 -> '9'
    else -> '0'
}

private fun appendDigit(text: String, digit: Char): String {
    val dot = text.indexOf('.')
    if (dot >= 0) {
        if (text.length - dot - 1 >= 2) return text
        return text + digit
    }
    // 整数部分去掉前导零再比较长度：否则「00」会被当成两位、继续堆成「005」。
    val digits = text.trimStart('0')
    if (digits.length >= 9) return text
    if (digits.isEmpty()) return if (digit == '0') "0" else digit.toString()
    return digits + digit
}
