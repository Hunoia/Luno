package hunoia.luno.domain.backup

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import hunoia.luno.core.backup.AutoBackupSchedule
import java.util.concurrent.TimeUnit

/**
 * 定时自动备份的入队 / 取消。
 *
 * 约束与口径：
 * - **只在主进程调用**：WorkManager 默认初始化在主进程，`:service` 进程不碰它，
 *   Worker 也只会在主进程被拉起（系统为 job 启动默认进程）。
 * - 周期任务由系统持久化，重启后自动恢复，无需在 `BootReceiver` 里补入队。
 * - 周期仍是 24h，但首次执行用 `initialDelay` 推到用户设定的墙钟时刻，之后每 24h 一次。
 *   24h 是**下限**：Doze / 电量策略会把执行推后，口径是「每天约 HH:mm」。
 * - 改时间 / 开关 / 系统时间与时区变化都重新入队：`CANCEL_AND_REENQUEUE` 重算下一次
 *   时刻，不能用 `UPDATE`（它保留旧的下次执行时间）。
 * - 首次开启且从未成功过时由 [AutoBackupCenter] 另入队一次立即执行，不等满一个周期。
 * - 已知限制：用户「强行停止」应用后，WorkManager 不再执行，直到下次手动打开应用
 *   （平台行为，任何库都绕不过）。
 */
object AutoBackupScheduler {
    /** Worker 输入里的触发类型键，值为 [Trigger] 的名字。 */
    const val KEY_TRIGGER = "trigger"

    /** 一次备份的触发来源：决定 Worker 的准入条件与成功后的记账。 */
    enum class Trigger {
        /** 周期任务 / 每日定时。 */
        SCHEDULED,

        /** 设置页「立即备份」。 */
        RUN_NOW,

        /** 应用更新后的快照。 */
        UPGRADE,
    }

    private const val PERIODIC_WORK = "luno_auto_backup_periodic"
    private const val ONCE_WORK = "luno_auto_backup_once"
    private const val UPGRADE_WORK = "luno_auto_backup_upgrade"

    private const val PERIOD_HOURS = 24L

    /** 每天在 [timeOfDayMinutes] 执行：入队周期任务，首次延迟到下一个目标时刻。 */
    fun schedule(
        context: Context,
        timeOfDayMinutes: Int,
    ) {
        val delay = AutoBackupSchedule.nextRunDelayMillis(
            timeOfDayMinutes = timeOfDayMinutes,
            nowMillis = System.currentTimeMillis(),
        )
        val request =
            PeriodicWorkRequestBuilder<AutoBackupWorker>(PERIOD_HOURS, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(triggerData(Trigger.SCHEDULED))
                .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            request,
        )
    }

    /** 关闭定时自动备份：取消周期任务与排队中的一次性触发。 */
    fun cancel(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(PERIODIC_WORK)
        workManager.cancelUniqueWork(ONCE_WORK)
        workManager.cancelUniqueWork(UPGRADE_WORK)
    }

    /**
     * 「立即备份」：一次性任务，进程被杀也会由系统补跑。
     * 只要求已选目录，不要求定时开关开启（开关关着也能手动跑一份）。
     * 与周期任务互不覆盖（不同 unique name），并发时由 `BackupOperator` 的互斥串行化。
     */
    fun runNow(context: Context) = enqueueOnce(context, ONCE_WORK, Trigger.RUN_NOW)

    /**
     * 应用更新后的快照：独立 unique name，避免与「立即备份」互相顶掉。
     * 用 `REPLACE` 是因为更新事件可能由广播与启动兜底各触发一次，只保留最后一份排队任务。
     */
    fun runUpgrade(context: Context) = enqueueOnce(context, UPGRADE_WORK, Trigger.UPGRADE)

    private fun enqueueOnce(
        context: Context,
        name: String,
        trigger: Trigger,
    ) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            name,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setInputData(triggerData(trigger))
                .build(),
        )
    }

    private fun triggerData(trigger: Trigger): Data = workDataOf(KEY_TRIGGER to trigger.name)
}
