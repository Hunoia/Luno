package hunoia.luno.runtime.recognition

import hunoia.luno.config.model.recognition.RecognitionLedgerSpec
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerEntryKind
import hunoia.luno.config.model.records.LedgerMaxNoteLength
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID

/**
 * 识别结果 → 记账条目。
 *
 * 金额默认取正则捕获值（[RecognitionLedgerSpec.amountFromCapture]），非法 / 非正数返回 null；
 * 备注模板支持 `{text}`（原始输入）、`{value}`（捕获值）、`{rule}`（规则名）。
 *
 * id 由 [idempotencyKey] 确定性派生：同一条通知 / 同一段剪贴板反复命中不会重复记账。
 */
fun RecognizedItem.toLedgerEntry(
    spec: RecognitionLedgerSpec,
    idempotencyKey: String?,
): LedgerEntry? {
    val amountMinor = if (spec.amountFromCapture) parseLedgerAmountMinor(value) else spec.fixedAmountMinor
    if (amountMinor == null || amountMinor <= 0L) return null
    val key = idempotencyKey?.takeIf { it.isNotBlank() }
        ?: "rule:$ruleId:text:${sourceText.hashCode()}:value:$value"
    return LedgerEntry(
        id = UUID.nameUUIDFromBytes("ledger:$key".toByteArray()).toString(),
        kind = LedgerEntryKind.NORMAL,
        direction = spec.direction,
        amountMinor = amountMinor,
        categoryId = spec.categoryId,
        accountId = spec.accountId,
        occurredEpochDay = LocalDate.now().toEpochDay(),
        note = resolveLedgerNote(spec.noteTemplate, this),
        sourceKey = key,
    )
}

/** 「12.50」/「1,234.5」/「¥12」→ 分；非法或负数返回 null。 */
fun parseLedgerAmountMinor(raw: String): Long? {
    val cleaned = raw.trim()
        .replace(",", "")
        .replace("¥", "")
        .replace("￥", "")
        .replace("元", "")
        .trim()
    if (cleaned.isEmpty()) return null
    return runCatching {
        val amount = BigDecimal(cleaned)
        if (amount.signum() <= 0) return null
        amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }.getOrNull()
}

/** 备注模板解析；换行压成空格，超长截断。模板为空时回退捕获值。 */
fun resolveLedgerNote(template: String, item: RecognizedItem): String {
    val text = item.sourceText.replace('\n', ' ').trim()
    val resolved = template
        .replace("{text}", text)
        .replace("{value}", item.value)
        .replace("{rule}", item.ruleName)
        .replace('\n', ' ')
        .trim()
        .ifEmpty { item.value }
    return resolved.take(LedgerMaxNoteLength)
}
