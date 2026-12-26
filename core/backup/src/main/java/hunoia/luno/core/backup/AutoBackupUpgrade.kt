package hunoia.luno.core.backup

/**
 * 应用更新后的自动备份判定（纯函数，可在纯 JVM 验证）。
 *
 * 两条触发路径：
 * - `ACTION_MY_PACKAGE_REPLACED` 广播（[force] = true）：权威来源，即使版本号相同
 *   （同版本覆盖安装）也要触发快照；
 * - 主进程启动兜底（[force] = false）：只在版本号变化时补一次。
 *
 * [alreadyHandled] 表示本进程已经处理过该版本，用于消除广播与启动兜底并发时的
 * 重复入队；进程随包替换重建，所以同版本覆盖安装仍会在新进程里由广播触发。
 */
object AutoBackupUpgrade {
    data class Decision(
        /** 是否把当前版本号写回本地状态。 */
        val recordVersion: Boolean,
        /** 是否入队一次升级快照。 */
        val runBackup: Boolean,
    ) {
        companion object {
            val NONE = Decision(recordVersion = false, runBackup = false)
        }
    }

    fun decide(
        seenVersionCode: Long,
        currentVersionCode: Long,
        hasTree: Boolean,
        backupOnUpgrade: Boolean,
        force: Boolean,
        alreadyHandled: Boolean,
    ): Decision {
        if (currentVersionCode <= 0L) return Decision.NONE
        if (alreadyHandled) return Decision.NONE
        if (!force && seenVersionCode == currentVersionCode) return Decision.NONE
        return Decision(
            recordVersion = true,
            runBackup = backupOnUpgrade && hasTree,
        )
    }
}
