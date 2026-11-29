package hunoia.luno.domain.backup

import android.content.Context
import android.content.Intent
import hunoia.luno.R
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.backup.AutoBackupRepository
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.NotificationCategory
import hunoia.luno.core.domain.NotificationChannelSpec
import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.ui.MainActivity

/**
 * 自动备份失败通知（成功保持静默）。
 *
 * 呈现方式跟随通用通知设置（[NotificationKind.BACKUP]）：默认标准通知；用户改成岛时是
 * 一次性短岛（`islandTimeout` 收尾，设「不限」时取 5 分钟兜底）。回退链与通道由
 * [LunoNotifier] 统一处理。通知权限没给时**静默降级**：不申请权限、不弹窗，反馈由设置
 * 子页的红字状态承担（`AutoBackupSettings.lastError`）。
 */
object AutoBackupNotifier {
    private const val CHANNEL_ID = "auto_backup"
    private const val CHANNEL_NAME = "自动备份"
    private const val NOTIFICATION_ID = 2101

    /** 一次性通知「岛超时 = 不限」时的兜底超时（秒）：失败事件不该一直挂在岛上。 */
    private const val ONE_SHOT_TIMEOUT_SECONDS = 300

    private val notifier: LunoNotifier by lazy { LunoNotifier.get(hunoia.luno.core.AppContext.get()) }

    suspend fun notifyFailure(
        context: Context,
        failure: AutoBackupRepository.Failure,
    ) {
        val app = context.applicationContext
        val title = app.getString(R.string.auto_backup_notify_title)
        val text = app.getString(failure.labelRes())
        val spec =
            NotificationSpec(
                kind = NotificationKind.BACKUP,
                channel = NotificationChannelSpec(id = CHANNEL_ID, name = CHANNEL_NAME),
                notificationId = NOTIFICATION_ID,
                content = NotificationContent(title = title, text = text, capsuleText = title),
                ongoing = false,
                autoCancel = true,
                oneShotTimeoutFallbackSeconds = ONE_SHOT_TIMEOUT_SECONDS,
                contentIntentUri = runCatching {
                    Intent(app, MainActivity::class.java).toUri(Intent.URI_INTENT_SCHEME)
                }.getOrNull(),
                category = NotificationCategory.ERROR,
            )
        val result = notifier.post(spec)
        LunoLog.i(LOG_TAG, "auto backup failure notified: id=$NOTIFICATION_ID result=$result")
    }
}

/** 失败原因码 → 用户可读文案（通知与子页红字共用同一套口径）。 */
fun AutoBackupRepository.Failure.labelRes(): Int = when (this) {
    AutoBackupRepository.Failure.PERMISSION_LOST -> R.string.auto_backup_fail_permission_lost
    AutoBackupRepository.Failure.CREATE_FAILED -> R.string.auto_backup_fail_create
    AutoBackupRepository.Failure.WRITE_FAILED -> R.string.auto_backup_fail_write
    AutoBackupRepository.Failure.TOO_LARGE -> R.string.auto_backup_fail_too_large
    AutoBackupRepository.Failure.NEED_ALL_FILES -> R.string.auto_backup_fail_need_all_files
    AutoBackupRepository.Failure.UNSUPPORTED_LOCATION -> R.string.auto_backup_fail_unsupported_location
    AutoBackupRepository.Failure.UNKNOWN -> R.string.auto_backup_fail_unknown
}
