package hunoia.luno.config.model.records

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** 周期记账的重复周期：每天 / 每周 / 每月 / 每年。 */
@Serializable
@Keep
enum class LedgerRecurrenceUnit { DAILY, WEEKLY, MONTHLY, YEARLY }

/** 周期记账一条规则最多单次补生成的期数（避免多年未打开后一次生成过多）。 */
const val LedgerRecurrenceMaxCatchUp = 400

/**
 * 周期记账规则：记录一笔的模板 + 重复周期 + 下次生成游标。
 *
 * [startEpochDay] 是首期发生日（也作为每月 / 每年的日号锚点）；[nextEpochDay] 是下一次要生成的
 * 发生日（游标），只向前推进；[endEpochDay] 可选（下一期超过结束日即停用）。
 */
@Serializable
@Keep
data class LedgerRecurrence(
    val id: String = UUID.randomUUID().toString(),
    val kind: LedgerEntryKind = LedgerEntryKind.NORMAL,
    val direction: LedgerDirection = LedgerDirection.EXPENSE,
    val amountMinor: Long = 0L,
    val categoryId: String = "",
    val accountId: String = "",
    val transferAccountId: String? = null,
    val note: String = "",
    val unit: LedgerRecurrenceUnit = LedgerRecurrenceUnit.MONTHLY,
    val startEpochDay: Long,
    val endEpochDay: Long? = null,
    val enabled: Boolean = true,
    val nextEpochDay: Long,
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    fun normalized(): LedgerRecurrence {
        val safeStart = startEpochDay
        val safeEnd = endEpochDay?.takeIf { it >= safeStart }
        return copy(
            amountMinor = amountMinor.coerceAtLeast(1L),
            note = note.trim().take(LedgerMaxNoteLength),
            startEpochDay = safeStart,
            endEpochDay = safeEnd,
            nextEpochDay = nextEpochDay.coerceAtLeast(safeStart),
            categoryId = if (kind == LedgerEntryKind.TRANSFER) "" else categoryId,
            transferAccountId = transferAccountId?.takeIf { kind == LedgerEntryKind.TRANSFER && it.isNotBlank() },
            enabled = enabled && (safeEnd == null || nextEpochDay <= safeEnd),
        )
    }

    /** 按 [day] 生成一条普通记账条目（id 确定性，重复生成幂等）。 */
    fun toEntry(day: Long, nowMillis: Long = System.currentTimeMillis()): LedgerEntry = LedgerEntry(
        id = "recurrence:$id:$day",
        kind = kind,
        direction = direction,
        amountMinor = amountMinor,
        categoryId = if (kind == LedgerEntryKind.TRANSFER) "" else categoryId,
        accountId = accountId,
        transferAccountId = transferAccountId?.takeIf { kind == LedgerEntryKind.TRANSFER && it.isNotBlank() },
        occurredEpochDay = day,
        createdAtMillis = nowMillis,
        note = note.take(LedgerMaxNoteLength),
        sourceKey = "recurrence:$id:$day",
    )
}

/**
 * 下一期发生日：严格晚于 [fromDay]。
 *
 * 每月 / 每年以 [LedgerRecurrence.startEpochDay] 的日号为锚点（例如首期 1/31 → 2/28 → 3/31），
 * 不会因为 2 月被压到 28 号后一路漂移。
 */
fun nextRecurrenceDay(recurrence: LedgerRecurrence, fromDay: Long): Long = when (recurrence.unit) {
    LedgerRecurrenceUnit.DAILY -> fromDay + 1
    LedgerRecurrenceUnit.WEEKLY -> fromDay + 7
    LedgerRecurrenceUnit.MONTHLY -> addMonthsAnchored(fromDay, recurrence.startEpochDay, months = 1)
    LedgerRecurrenceUnit.YEARLY -> addMonthsAnchored(fromDay, recurrence.startEpochDay, months = 12)
}

private fun addMonthsAnchored(fromDay: Long, anchorDay: Long, months: Long): Long {
    val base = LocalDate.ofEpochDay(fromDay)
    val anchor = LocalDate.ofEpochDay(anchorDay)
    val targetMonth = YearMonth.of(base.year, base.monthValue).plusMonths(months)
    val dayOfMonth = anchor.dayOfMonth.coerceAtMost(targetMonth.lengthOfMonth())
    return targetMonth.atDay(dayOfMonth).toEpochDay()
}

/** 一轮周期补生成结果：更新后的规则（推进游标 / 自动停用）与新增条目。 */
data class LedgerRecurrencePlan(
    val recurrences: List<LedgerRecurrence>,
    val entries: List<LedgerEntry>,
    val added: Int,
)

/**
 * 纯函数补生成：把所有启用规则从游标推到 [today]（含），生成确定性 id 条目；
 * 已存在的条目 id 不重复生成；每规则单次最多补 [LedgerRecurrenceMaxCatchUp] 期，剩余留到下次。
 */
fun materializeLedgerRecurrences(
    recurrences: List<LedgerRecurrence>,
    existingEntryIds: Set<String>,
    today: Long,
    nowMillis: Long = System.currentTimeMillis(),
): LedgerRecurrencePlan {
    val existing = existingEntryIds.toMutableSet()
    val outRules = ArrayList<LedgerRecurrence>(recurrences.size)
    val outEntries = mutableListOf<LedgerEntry>()
    var added = 0
    for (raw in recurrences) {
        var rule = raw.normalized()
        var generated = 0
        while (rule.enabled &&
            rule.nextEpochDay <= today &&
            (rule.endEpochDay == null || rule.nextEpochDay <= rule.endEpochDay) &&
            generated < LedgerRecurrenceMaxCatchUp
        ) {
            val entry = rule.toEntry(rule.nextEpochDay, nowMillis)
            if (existing.add(entry.id)) {
                outEntries += entry
                added++
            }
            val next = nextRecurrenceDay(rule, rule.nextEpochDay)
            val ended = rule.endEpochDay != null && next > rule.endEpochDay
            rule = rule.copy(nextEpochDay = next, enabled = !ended)
            generated++
        }
        outRules += rule
    }
    return LedgerRecurrencePlan(outRules, outEntries, added)
}
