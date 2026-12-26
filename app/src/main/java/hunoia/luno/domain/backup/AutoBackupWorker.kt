package hunoia.luno.domain.backup

import android.content.Context
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import hunoia.luno.config.ConfigProvider
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.backup.AutoBackupRepository
import hunoia.luno.domain.backup.AutoBackupScheduler.Trigger
import kotlin.coroutines.cancellation.CancellationException

/**
 * 一次自动备份：校验目录授权 → 打包写入 → 记结果。
 *
 * 准入按触发类型区分：
 * - [Trigger.SCHEDULED]：要求定时开关开启 + 已选目录（取消是异步的，已入队任务直接安静结束）；
 * - [Trigger.RUN_NOW]：只要求已选目录——开关关着也能手动备份一份；
 * - [Trigger.UPGRADE]：要求「更新时自动备份」开关开启 + 已选目录，不要求定时开关。
 *
 * 失败处理口径（用户已确认）：
 * - **每次失败都发通知**，不做「连续 N 次才提醒」之类的去重；
 * - 因此这里**不返回 `Result.retry()`**——重试会在同一次故障里连发通知，
 *   下个周期自然会再试；
 * - 结果写进 `AutoBackupSettings`（`lastSuccessAtMs` / `lastFailureAtMs` / `lastError`），
 *   设置子页据此显示上次执行状态，也是没通知权限时的唯一反馈。
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val trigger = trigger()
        if (trigger == null) {
            LunoLog.e(LOG_TAG, "auto backup skipped: missing or invalid trigger")
            return Result.failure()
        }
        val settings = ConfigProvider.getAutoBackup()
        if (!settings.hasTree()) return Result.success()
        when (trigger) {
            Trigger.SCHEDULED -> if (!settings.enabled) return Result.success()
            Trigger.UPGRADE -> if (!settings.backupOnUpgrade) return Result.success()
            Trigger.RUN_NOW -> Unit
        }

        val tree = settings.treeUri.toUri()
        val appName =
            runCatching {
                applicationContext.packageManager
                    .getApplicationLabel(applicationContext.applicationInfo)
                    .toString()
            }.getOrDefault("luno")
        return try {
            val name =
                AutoBackupRepository.writeBackup(
                    applicationContext,
                    tree,
                    settings.keepCount,
                    settings.autoFileNameTemplate,
                    appName,
                )
            ConfigProvider.updateAutoBackup {
                it.copy(
                    lastSuccessAtMs = System.currentTimeMillis(),
                    lastError = "",
                    lastUpgradeBackupName =
                    if (trigger == Trigger.UPGRADE) name else it.lastUpgradeBackupName,
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            // WorkManager 停 worker（锁屏 / 约束变化 / 超时）是正常生命周期，不算备份失败：
            // 不写 lastError、不发失败通知，原样上抛让协程按取消收尾。
            throw e
        } catch (e: Exception) {
            val failure =
                (e as? AutoBackupRepository.AutoBackupException)?.failure
                    ?: if (AutoBackupRepository.hasPersistedTree(applicationContext, tree)) {
                        AutoBackupRepository.Failure.UNKNOWN
                    } else {
                        AutoBackupRepository.Failure.PERMISSION_LOST
                    }
            LunoLog.e(LOG_TAG, "auto backup failed ($trigger): $failure", e)
            ConfigProvider.updateAutoBackup {
                it.copy(lastFailureAtMs = System.currentTimeMillis(), lastError = failure.name)
            }
            AutoBackupNotifier.notifyFailure(applicationContext, failure)
            Result.failure()
        }
    }

    /** Worker 输入缺失 / 非法：返回 null，由调用方按失败收口。 */
    private fun trigger(): Trigger? {
        val name = inputData.getString(AutoBackupScheduler.KEY_TRIGGER) ?: return null
        return runCatching { Trigger.valueOf(name) }.getOrNull()
    }
}
