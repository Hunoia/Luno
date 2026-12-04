package hunoia.luno.core.data.ledger

import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerWriteResult
import hunoia.luno.config.model.records.validateRecognitionEntry

/**
 * 单写者校验 + 落库：主进程直写与 AIDL 写服务共用同一份口径。
 *
 * 识别写入不允许落到归档分类 / 归档账户上（规则可能指向用户后来归档的定义）；
 * 手动编辑旧记录不走这里，仍可保留归档引用。
 */
internal suspend fun writeLedgerEntry(
    repository: LedgerRepository,
    entry: LedgerEntry,
): LedgerWriteResult {
    val config = repository.configOnce()
    config.validateRecognitionEntry(entry)?.let { return LedgerWriteResult.Failure(it) }
    return runCatching {
        repository.addEntry(entry)
        LedgerWriteResult.Success(entry.id)
    }.getOrElse { LedgerWriteResult.Failure(it.message ?: "ledger write failed") }
}
