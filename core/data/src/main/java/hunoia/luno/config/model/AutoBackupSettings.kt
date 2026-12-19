package hunoia.luno.config.model.data

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 定时自动备份的设备本地状态。
 *
 * 刻意**不进备份**（不挂在 [Backup] 上、不进 `ConfigBackupRepository` 的快照/重置列表）：
 * - [treeUri] 是本机的 SAF 持久化授权，拷到新设备就是废值；
 * - 开关 / 执行时刻 / 保留份数 / 上次执行时间属于本机运行态，不是用户配置资产。
 *
 * 因此改这个模型不需要升任何 Schema 版本。
 *
 * 所有会被用户输入或手改配置影响的数值都在读侧过 [coerced]：数据类 `init` 不做 `require`
 * （旧备份 / 手改 / 降级安装都可能写出越界值），由调用方取 [coerced] 后的副本。
 */
@Serializable
@Keep
data class AutoBackupSettings(
    /** 用户是否开启定时自动备份。 */
    val enabled: Boolean = false,
    /** 用户选定的备份目录（`OpenDocumentTree` 返回的 tree uri 字符串）。 */
    val treeUri: String = "",
    /** 每天执行时刻（本地墙钟，自 00:00 起的分钟数，0..1439）。 */
    val timeOfDayMinutes: Int = DEFAULT_TIME_OF_DAY_MINUTES,
    /** 目录里保留的自动备份份数（含最新一份）。 */
    val keepCount: Int = DEFAULT_KEEP_COUNT,
    /**
     * 应用更新后是否立即快照。
     *
     * 只要求已选目录，不要求 [enabled] 打开；默认开。
     */
    val backupOnUpgrade: Boolean = true,
    /**
     * 自动备份文件名模板（占位符 `{yyyy} {MM} {dd} {HH} {mm} {ss} {name}`，扩展名统一补 `.zip`）。
     *
     * 自动备份落在所选目录的受管子目录里，只管理该目录内的 zip，因此文件名可完全自定义、
     * 清理按修改时间排序，不依赖文件名前缀。模板本身由读侧 [coerced] 收敛。
     */
    val autoFileNameTemplate: String = DEFAULT_AUTO_FILE_NAME_TEMPLATE,
    /** 手动「备份到文件」时预填的默认文件名模板（同样支持上述占位符）。 */
    val manualFileNameTemplate: String = DEFAULT_MANUAL_FILE_NAME_TEMPLATE,
    /**
     * 最近一次记录到的 `versionCode`；0 = 还没记录过（首装）。
     *
     * 更新兜底检测用：`ACTION_MY_PACKAGE_REPLACED` 被 ROM 拦掉时，主进程启动按它比对。
     */
    val lastSeenVersionCode: Long = 0,
    /** 最近一次「应用更新」快照的文件名；恢复列表据此标注，空 = 没有。 */
    val lastUpgradeBackupName: String = "",
    /** 最近一次**成功**备份的时刻（epoch ms）；0 = 还没有成功过。 */
    val lastSuccessAtMs: Long = 0,
    /** 最近一次**失败**的时刻（epoch ms）；0 = 还没有失败过。 */
    val lastFailureAtMs: Long = 0,
    /**
     * 最近一次失败的原因码（`AutoBackupRepository.Failure.name`），成功后清空。
     * 存码不存文案：文案由通知 / 子页按当前语言映射，换语言不用回改数据。
     * 也是没通知权限时的唯一反馈来源（子页红字）。
     */
    val lastError: String = "",
) {
    /** 是否已选好目录，可入队执行。 */
    fun hasTree(): Boolean = treeUri.isNotBlank()

    /** 收敛到合法区间：手改 / 旧数据写出越界值时，读侧不把非法状态带进调度与 UI。 */
    fun coerced(): AutoBackupSettings = copy(
        timeOfDayMinutes = timeOfDayMinutes.coerceIn(0, MINUTES_PER_DAY - 1),
        keepCount = keepCount.coerceIn(MIN_KEEP_COUNT, MAX_KEEP_COUNT),
        autoFileNameTemplate = normalizeTemplate(autoFileNameTemplate, DEFAULT_AUTO_FILE_NAME_TEMPLATE),
        manualFileNameTemplate = normalizeTemplate(manualFileNameTemplate, DEFAULT_MANUAL_FILE_NAME_TEMPLATE),
    )

    companion object {
        /** 默认每天 03:00。 */
        const val DEFAULT_TIME_OF_DAY_MINUTES = 3 * 60

        const val MINUTES_PER_DAY = 24 * 60

        const val DEFAULT_KEEP_COUNT = 7

        const val MIN_KEEP_COUNT = 1

        const val MAX_KEEP_COUNT = 30

        /** 自动备份默认文件名（保留旧版可读的 `luno-backup-` 前缀，便于用户辨认）。 */
        const val DEFAULT_AUTO_FILE_NAME_TEMPLATE = "luno-backup-{yyyy}{MM}{dd}-{HH}{mm}{ss}"

        /** 手动备份默认文件名，含应用名，贴近旧版 `应用名_时间.zip` 观感。 */
        const val DEFAULT_MANUAL_FILE_NAME_TEMPLATE = "{name}_{yyyy}{MM}{dd}_{HH}{mm}{ss}"

        /** 模板长度上限：文件名过长会被部分 SAF provider 拒绝。 */
        const val MAX_FILE_NAME_TEMPLATE_LENGTH = 120

        private fun normalizeTemplate(
            raw: String,
            fallback: String,
        ): String = raw.trim().take(MAX_FILE_NAME_TEMPLATE_LENGTH).ifBlank { fallback }
    }
}
