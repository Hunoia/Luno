package hunoia.luno.data;

import hunoia.luno.data.ILedgerWriteCallback;

/**
 * 主进程记账写入口。:service 里的识别器通过 bind 调用，保证 Room 只有一个写者。
 */
interface ILedgerWriteService {
    void writeEntry(String entryJson, String idempotencyKey, ILedgerWriteCallback callback);

    void deleteEntry(String entryId, ILedgerWriteCallback callback);
}
