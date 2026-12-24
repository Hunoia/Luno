package hunoia.luno.facade

import android.content.Context
import android.net.Uri
import hunoia.luno.config.model.data.AutoBackupSettings
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.core.backup.AutoBackupFile
import hunoia.luno.core.backup.RestoreInspection
import hunoia.luno.core.backup.RestoreOutcome
import hunoia.luno.core.backup.RestorePrecheckResult
import kotlinx.coroutines.flow.Flow

/**
 * 备份域门面契约（UI 唯一入口）。
 *
 * 实现留在 `:app` 的 `BackupCenter`；UI 通过 `AppGraph.backup` 取得实现，
 * 不直接依赖 DataStore 与备份操作细节。
 */
interface BackupFacade {
    suspend fun snapshotAll(): Backup

    suspend fun restoreAll(backup: Backup)

    suspend fun resetAll()

    suspend fun snapshotDomain(domain: BackupDomain): Backup

    suspend fun restoreDomain(
        domain: BackupDomain,
        backup: Backup,
    )

    suspend fun backup(
        context: Context,
        saveTo: Uri,
    )

    fun precheckRestore(
        context: Context,
        restoreFrom: Uri,
    ): RestorePrecheckResult

    /** 检查备份并列出其中包含的域（供「恢复时选域」弹选择框）。 */
    fun inspectRestore(
        context: Context,
        restoreFrom: Uri,
    ): RestoreInspection

    /** 恢复整机备份；返回被跳过的域（空 = 完整恢复），UI 必须把跳过告知用户。 */
    suspend fun restore(
        context: Context,
        restoreFrom: Uri,
    ): RestoreOutcome

    /** 只恢复 [domains] 选中的域；未选中的域保留本机当前值。 */
    suspend fun restoreSelected(
        context: Context,
        restoreFrom: Uri,
        domains: Set<BackupDomain>,
    ): RestoreOutcome

    suspend fun exportDomain(
        context: Context,
        domain: BackupDomain,
        saveTo: Uri,
    )

    suspend fun importDomain(
        context: Context,
        domain: BackupDomain,
        restoreFrom: Uri,
    )

    // ---- 自动备份 ----
    // 调度与 WorkManager 子系统留在 `:app`；页面只读状态、提交目录授权与开关。

    /** 自动备份的实时状态（开关 / 目录 / 上次结果）。 */
    val autoBackupSettings: Flow<AutoBackupSettings>

    /** 自动备份的真实最新快照（首帧兜底用，禁止用空默认值）。 */
    fun latestAutoBackupSettings(): AutoBackupSettings

    /** 当前配置里的备份目录；null = 还没选过。 */
    suspend fun autoBackupTreeUri(): Uri?

    /** 存量目录的持久化授权是否还在（被系统回收时需重新选目录）。 */
    suspend fun hasAutoBackupTree(context: Context): Boolean

    /** 选定目录：持久化授权 → 落库 → 入队；[enable] = 本次由「开开关」触发。 */
    suspend fun adoptAutoBackupTree(
        context: Context,
        treeUri: Uri,
        enable: Boolean,
    )

    suspend fun setAutoBackupEnabled(
        context: Context,
        enabled: Boolean,
    )

    /** 改每日执行时刻（自 00:00 起的分钟数，0..1439）。 */
    suspend fun setAutoBackupTimeOfDay(
        context: Context,
        minutes: Int,
    )

    /** 改目录里保留的自动备份份数（1..30）；下次备份时生效。 */
    suspend fun setAutoBackupKeepCount(count: Int)

    /** 改「应用更新时自动备份」开关；只要求已选目录，不要求定时开关开启。 */
    suspend fun setAutoBackupOnUpgrade(
        context: Context,
        enabled: Boolean,
    )

    /** 改自动备份文件名模板（占位符见 `AutoBackupSettings`）。 */
    suspend fun setAutoBackupFileNameTemplate(template: String)

    /** 改手动「备份到文件」默认文件名模板。 */
    suspend fun setManualBackupFileNameTemplate(template: String)

    /** 「立即备份」：入队一次性任务。 */
    fun runAutoBackupNow(context: Context)

    /** 目录里的自动备份（新 → 旧）。 */
    suspend fun listAutoBackups(context: Context): List<AutoBackupFile>

    /** 目录显示名；拿不到返回 null。 */
    fun autoBackupTreeDisplayName(
        context: Context,
        treeUri: Uri,
    ): String?
}
