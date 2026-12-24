package hunoia.luno.domain.backup

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.net.toUri
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.data.AutoBackupSettings
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.backup.AutoBackupFile
import hunoia.luno.core.backup.AutoBackupRepository
import hunoia.luno.core.backup.AutoBackupUpgrade
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 定时自动备份的 UI 门面（`ui/settings/backup` 子页的唯一入口）。
 *
 * 与 `BackupCenter`（手动备份/恢复契约）分开：这里管的是**设备本地状态**
 * （开关、目录授权、执行时刻、保留份数、上次执行结果）与调度入队，备份产物本身仍走
 * 同一条 `BackupOperator` 链路。
 *
 * 只在主进程被调用（WorkManager 见 [AutoBackupScheduler] 的进程约束）。
 */
object AutoBackupCenter {
    /** 设置子页订阅的实时状态。 */
    val settings: Flow<AutoBackupSettings> = ConfigProvider.autoBackup

    fun latestSettings(): AutoBackupSettings = ConfigProvider.latestAutoBackupSettings()

    /**
     * 更新检测串行化：`PackageReplacedReceiver` 与主进程启动兜底可能几乎同时触发，
     * 两次都读到旧的 `lastSeenVersionCode` 就会各入队一份。在锁内读当前值再判定。
     */
    private val upgradeMutex = Mutex()

    /** 本进程已处理过的版本号：广播与启动兜底并发时只入队一次（锁内读写）。 */
    private var handledUpgradeVersion: Long? = null

    /** 当前配置里存的备份目录；空串 = 还没选过。 */
    suspend fun treeUri(): Uri? = ConfigProvider
        .getAutoBackup()
        .treeUri
        .takeIf { it.isNotBlank() }
        ?.let(Uri::parse)

    /** 存量目录的持久化授权是否还在（被系统回收时返回 false，需要重新选目录）。 */
    suspend fun hasStoredTree(context: Context): Boolean {
        val uri = treeUri() ?: return false
        return AutoBackupRepository.hasPersistedTree(context, uri)
    }

    /**
     * 用户在系统选择器里选定目录后调用：持久化授权 → 落库 → 释放旧授权 → 入队。
     *
     * [enable] = true 表示这是「开定时开关」触发的选目录，选完直接进入开启态。
     */
    suspend fun adoptTree(
        context: Context,
        treeUri: Uri,
        enable: Boolean,
    ) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val flags =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(treeUri, flags)

        val previous = ConfigProvider.getAutoBackup().treeUri
        ConfigProvider.updateAutoBackup {
            it.copy(treeUri = treeUri.toString(), enabled = it.enabled || enable)
        }
        // 旧目录不再归我们管：释放授权，别让系统权限列表无限堆积。
        if (previous.isNotBlank() && previous != treeUri.toString()) {
            runCatching {
                resolver.releasePersistableUriPermission(previous.toUri(), flags)
            }
        }
        val updated = ConfigProvider.getAutoBackup()
        if (updated.enabled) {
            AutoBackupScheduler.schedule(context, updated.timeOfDayMinutes)
            // 首次开启且从未成功过：不等满一个周期，立刻补跑一份。
            if (enable && updated.lastSuccessAtMs == 0L) AutoBackupScheduler.runNow(context)
        }
    }

    /** 开关切换（只改开关；目录无效时由 UI 先走 [adoptTree]）。 */
    suspend fun setEnabled(
        context: Context,
        enabled: Boolean,
    ) = withContext(Dispatchers.IO) {
        val updated = ConfigProvider.updateAutoBackup { it.copy(enabled = enabled).coerced() }
        if (enabled) {
            AutoBackupScheduler.schedule(context, updated.timeOfDayMinutes)
            if (updated.lastSuccessAtMs == 0L) AutoBackupScheduler.runNow(context)
        } else {
            AutoBackupScheduler.cancel(context)
        }
    }

    /** 改每日执行时刻：开关打开时立刻重排（`CANCEL_AND_REENQUEUE` 重算下一次）。 */
    suspend fun setTimeOfDay(
        context: Context,
        minutes: Int,
    ) = withContext(Dispatchers.IO) {
        val updated = ConfigProvider.updateAutoBackup {
            it.copy(timeOfDayMinutes = minutes).coerced()
        }
        if (updated.enabled) AutoBackupScheduler.schedule(context, updated.timeOfDayMinutes)
    }

    /** 改保留份数：只落库，下一次备份写完才按新份数清理（不在设置页直接删用户目录）。 */
    suspend fun setKeepCount(count: Int) = withContext(Dispatchers.IO) {
        ConfigProvider.updateAutoBackup { it.copy(keepCount = count).coerced() }
    }

    /** 改自动备份文件名模板：只落库，下一次备份生效。 */
    suspend fun setAutoFileNameTemplate(template: String) = withContext(Dispatchers.IO) {
        ConfigProvider.updateAutoBackup { it.copy(autoFileNameTemplate = template).coerced() }
    }

    /** 改手动备份默认文件名模板：只落库，下一次「备份到文件」生效。 */
    suspend fun setManualFileNameTemplate(template: String) = withContext(Dispatchers.IO) {
        ConfigProvider.updateAutoBackup { it.copy(manualFileNameTemplate = template).coerced() }
    }

    /** 改「应用更新时自动备份」：只落库；不开定时开关也生效。 */
    suspend fun setBackupOnUpgrade(
        context: Context,
        enabled: Boolean,
    ) = withContext(Dispatchers.IO) {
        ConfigProvider.updateAutoBackup { it.copy(backupOnUpgrade = enabled) }
        // 打开时若当前版本还没播种过（从旧版本升级上来），先对齐，避免下次启动补一次快照。
        if (enabled) {
            upgradeMutex.withLock {
                val current = ConfigProvider.getAutoBackup()
                val version = currentVersionCode(context)
                if (current.lastSeenVersionCode == 0L && version > 0L) {
                    ConfigProvider.updateAutoBackup { it.copy(lastSeenVersionCode = version) }
                    handledUpgradeVersion = version
                }
            }
        }
    }

    /** 「立即备份」：入队一次性任务，结果由子页订阅 [settings] 刷新。 */
    fun runNow(context: Context) = AutoBackupScheduler.runNow(context)

    /**
     * 应用更新后立即快照（`PackageReplacedReceiver`）。
     *
     * 真正的「安装前」做不到：装包时系统会先停掉进程。更新后读到的配置就是更新前的数据，
     * 所以这里拍的快照内容等价于更新前状态。
     */
    suspend fun onPackageReplaced(context: Context) = withContext(Dispatchers.IO) {
        handleUpgrade(context, force = true)
    }

    /**
     * 主进程启动兜底：`ACTION_MY_PACKAGE_REPLACED` 可能被 ROM 拦掉，
     * 这里比对 `versionCode` 补一次。首次运行只播种版本号，不当作更新；
     * 旧数据没有版本号但已有备份目录时按升级补快照。
     */
    suspend fun onMainProcessStart(context: Context) = withContext(Dispatchers.IO) {
        handleUpgrade(context, force = false)
    }

    /** 系统时间 / 时区变化：墙钟时刻对应的绝对时间变了，重排周期任务。 */
    suspend fun rescheduleAfterTimeChange(context: Context) = withContext(Dispatchers.IO) {
        val current = ConfigProvider.getAutoBackup()
        if (current.enabled && current.hasTree()) {
            AutoBackupScheduler.schedule(context, current.timeOfDayMinutes)
        }
    }

    private suspend fun handleUpgrade(
        context: Context,
        force: Boolean,
    ) = upgradeMutex.withLock {
        val current = ConfigProvider.getAutoBackup()
        val version = currentVersionCode(context)
        val decision =
            AutoBackupUpgrade.decide(
                seenVersionCode = current.lastSeenVersionCode,
                currentVersionCode = version,
                hasTree = current.hasTree(),
                backupOnUpgrade = current.backupOnUpgrade,
                force = force,
                alreadyHandled = handledUpgradeVersion == version,
            )
        if (!decision.recordVersion) return@withLock
        ConfigProvider.updateAutoBackup { it.copy(lastSeenVersionCode = version) }
        handledUpgradeVersion = version
        if (current.enabled) {
            AutoBackupScheduler.schedule(context, current.timeOfDayMinutes)
        }
        if (decision.runBackup) {
            AutoBackupScheduler.runUpgrade(context)
        }
        // WARN 在 release 不被 R8 裁掉：线上复现更新备份问题时能直接从 logcat 看判定结果。
        LunoLog.w(
            LOG_TAG,
            "auto backup upgrade: force=$force version=$version " +
                "seen=${current.lastSeenVersionCode} tree=${current.hasTree()} " +
                "backupOnUpgrade=${current.backupOnUpgrade} runBackup=${decision.runBackup}",
        )
    }

    /** minSdk 33：直接用 `PackageInfoFlags` 形态，不回退旧 API。 */
    private fun currentVersionCode(context: Context): Long = runCatching {
        context.packageManager
            .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            .longVersionCode
    }.getOrDefault(0L)

    /** 当前目录里的自动备份（新 → 旧）；未选目录返回空列表。 */
    suspend fun listBackups(context: Context): List<AutoBackupFile> = withContext(Dispatchers.IO) {
        val uri = treeUri() ?: return@withContext emptyList()
        runCatching { AutoBackupRepository.listBackups(context, uri) }
            .getOrElse { emptyList() }
    }

    /** 目录显示名；拿不到返回 null（UI 退回「未选择」或原始路径）。 */
    fun treeDisplayName(
        context: Context,
        treeUri: Uri,
    ): String? = AutoBackupRepository.treeDisplayName(context, treeUri)
}
