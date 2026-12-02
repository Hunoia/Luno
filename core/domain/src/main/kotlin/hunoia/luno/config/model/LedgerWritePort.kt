package hunoia.luno.config.model

/**
 * 跨进程记账写入端口。
 *
 * 识别器跑在 `:service`，记账 Room 由主进程独占；所有跨进程写入统一经本端口，
 * 实现（`LedgerWriteClient`）负责在主进程内直写、在 `:service` 里 bind 主进程
 * `LedgerWriteService`。上层（识别执行口 / 通知确认）只认这个契约。
 */
interface LedgerWritePort {

    /** 写入一条记录；[idempotencyKey] 用于派生稳定 id，重复调用应安全。 */
    suspend fun record(entry: LedgerEntry, idempotencyKey: String?): LedgerWriteResult

    /** 撤销一条识别写入（按 id 删除）。 */
    suspend fun undo(entryId: String): Boolean
}

/** 写入结果；失败原因只用于提示与日志，不暴露给用户原始异常。 */
sealed interface LedgerWriteResult {
    data class Success(val entryId: String) : LedgerWriteResult

    data class Failure(val reason: String) : LedgerWriteResult
}

/**
 * 进程级安装点：`:app` 在 `Application.onCreate` 注入实现（两个进程都会走到，
 * 实现自己判当前进程）。未安装时返回失败，不抛异常——识别链路没有兜底 UI。
 */
object LedgerWritePorts {

    @Volatile
    private var installed: LedgerWritePort? = null

    fun install(port: LedgerWritePort?) {
        installed = port
    }

    val current: LedgerWritePort
        get() = installed ?: UnavailableLedgerWritePort

    private object UnavailableLedgerWritePort : LedgerWritePort {
        override suspend fun record(entry: LedgerEntry, idempotencyKey: String?): LedgerWriteResult =
            LedgerWriteResult.Failure("ledger write port not installed")

        override suspend fun undo(entryId: String): Boolean = false
    }
}
