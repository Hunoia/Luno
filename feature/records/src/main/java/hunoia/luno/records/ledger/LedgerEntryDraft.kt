package hunoia.luno.records.ledger

import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryError
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.LedgerEntryPrefill
import hunoia.luno.config.model.records.LedgerMaxNoteLength
import hunoia.luno.config.model.records.LedgerRecurrence
import hunoia.luno.config.model.records.LedgerRecurrenceUnit
import hunoia.luno.config.model.records.nextRecurrenceDay
import hunoia.luno.config.model.records.validateEntry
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
    Backspace,
    Clear,
    Plus,
    Minus,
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
    /** 新建时可选的重复周期；null = 一次性记录。 */
    val repeatUnit: LedgerRecurrenceUnit? = null,
) {
    /** 键盘输入：整数位最多 9 位、小数最多 2 位、总长 12。 */
    fun press(key: LedgerAmountKey): LedgerEntryDraft = copy(amountText = pressAmount(amountText, key))

    fun amountMinor(): Long? = evaluateAmountMinor(amountText)

    /** 当前输入是否已是「表达式」（含 +/-），供 UI 决定是否显示小字表达式。 */
    fun hasExpression(): Boolean = amountText.any { it == '+' || it == '-' }

    fun buildEntry(id: String = java.util.UUID.randomUUID().toString(), createdAtMillis: Long = System.currentTimeMillis()): LedgerEntry = LedgerEntry(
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

    /** 由本次录入生成周期规则（下一期从当前发生日往后推一期）；未选重复返回 null。 */
    fun buildRecurrence(entry: LedgerEntry, nowMillis: Long = System.currentTimeMillis()): LedgerRecurrence? {
        val unit = repeatUnit ?: return null
        val seed = LedgerRecurrence(
            kind = entry.kind,
            direction = entry.direction,
            amountMinor = entry.amountMinor,
            categoryId = entry.categoryId,
            accountId = entry.accountId,
            transferAccountId = entry.transferAccountId,
            note = entry.note,
            unit = unit,
            startEpochDay = entry.occurredEpochDay,
            nextEpochDay = entry.occurredEpochDay,
            createdAtMillis = nowMillis,
        )
        return seed.copy(nextEpochDay = nextRecurrenceDay(seed, entry.occurredEpochDay)).normalized()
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

        /** 「打开记一笔」预填：金额为空时保持输入框空白，不伪造 0.00。 */
        fun fromPrefill(prefill: LedgerEntryPrefill): LedgerEntryDraft = LedgerEntryDraft(
            direction = prefill.direction,
            amountText = prefill.amountMinor?.let(::formatAmountInput).orEmpty(),
            categoryId = prefill.categoryId,
            accountId = prefill.accountId,
            note = prefill.note,
            occurredEpochDay = prefill.occurredEpochDay.takeIf { it > 0 } ?: LocalDate.now().toEpochDay(),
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
fun formatAmountInput(amountMinor: Long): String = "${amountMinor / 100}.${(amountMinor % 100).toString().padStart(2, '0')}"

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
    LedgerAmountKey.Plus -> appendOperator(text, '+')
    LedgerAmountKey.Minus -> appendOperator(text, '-')
    LedgerAmountKey.Dot -> appendDot(text)
    else -> appendOperandDigit(text, digitOf(key))
}

/** 追加运算符：不能以运算符开头；连续运算符替换最后一个；孤立小数点先补 0。 */
private fun appendOperator(text: String, op: Char): String {
    if (text.isEmpty()) return text
    return when (text.last()) {
        '+', '-' -> text.dropLast(1) + op
        '.' -> text + "0" + op
        else -> text + op
    }
}

private fun appendDot(text: String): String {
    val (prev, operand) = splitLastOperand(text)
    return when {
        '.' in operand -> text
        operand.isEmpty() -> prev + "0."
        else -> prev + operand + "."
    }
}

private fun appendOperandDigit(text: String, digit: Char): String {
    val (prev, operand) = splitLastOperand(text)
    val dot = operand.indexOf('.')
    val nextOperand = if (dot >= 0) {
        if (operand.length - dot - 1 >= 2) operand else operand + digit
    } else {
        val digits = operand.trimStart('0')
        when {
            digits.length >= 9 -> operand
            digits.isEmpty() -> if (digit == '0') "0" else digit.toString()
            else -> digits + digit
        }
    }
    return prev + nextOperand
}

/** 把表达式拆成「运算符前缀」与「当前操作数」；无运算符时前缀为空。 */
private fun splitLastOperand(text: String): Pair<String, String> {
    var i = text.length - 1
    while (i >= 0) {
        val c = text[i]
        if (c == '+' || c == '-') return text.substring(0, i + 1) to text.substring(i + 1)
        i--
    }
    return "" to text
}

/**
 * 计算加减表达式（如 `12.5+3.2-1`）的金额（分）；结果必须 > 0，非法/为空/未完成返回 null。
 *
 * 只有二元 + / −（无括号、无乘除），金额量级个人够用；逐项 BigDecimal 累加避免浮点误差。
 */
fun evaluateAmountMinor(expression: String): Long? {
    val text = expression.trim()
    if (text.isEmpty() || !text.last().isDigit()) return null
    var total = BigDecimal.ZERO
    var sign = 1
    val operand = StringBuilder()
    fun flush(): Boolean {
        val term = operand.toString()
        if (term.isEmpty() || term == ".") return false
        val value = BigDecimal(term)
        total = total.add(if (sign >= 0) value else value.negate())
        operand.setLength(0)
        return true
    }
    for (ch in text) {
        when (ch) {
            '+', '-' -> {
                if (!flush()) return null
                sign = if (ch == '-') -1 else 1
            }

            '.', in '0'..'9' -> operand.append(ch)

            else -> return null
        }
    }
    if (!flush()) return null
    val cents = total.movePointRight(2).setScale(0, RoundingMode.HALF_UP)
    return if (cents.signum() > 0) runCatching { cents.longValueExact() }.getOrNull() else null
}

/**
 * 金额大号显示：
 *
 * - 纯数字 / 带小数点：显示输入原文（`12`、`12.3`、`12.`），退格不会回落 `0.00`；
 * - 表达式：显示计算结果（未完成表达式如 `12+` 显示原文）；
 * - 空输入：显示占位 `0.00`。
 */
fun amountDisplayText(amountText: String): String {
    val hasExpr = amountText.any { it == '+' || it == '-' }
    return when {
        hasExpr -> evaluateAmountMinor(amountText)?.let { formatMinorAmount(it) } ?: amountText
        amountText.isEmpty() -> "0.00"
        else -> amountText
    }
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
