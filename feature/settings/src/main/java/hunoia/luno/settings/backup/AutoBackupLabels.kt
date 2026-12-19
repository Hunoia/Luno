package hunoia.luno.settings.backup

import hunoia.luno.core.backup.AutoBackupRepository
import hunoia.luno.core.backup.RestoreSkipReason
import hunoia.luno.settings.R

/** 失败原因码 → 用户可读文案（通知与子页红字共用同一套口径）。 */
fun labelRes(failure: AutoBackupRepository.Failure): Int = when (failure) {
    AutoBackupRepository.Failure.PERMISSION_LOST -> R.string.auto_backup_fail_permission_lost
    AutoBackupRepository.Failure.CREATE_FAILED -> R.string.auto_backup_fail_create
    AutoBackupRepository.Failure.WRITE_FAILED -> R.string.auto_backup_fail_write
    AutoBackupRepository.Failure.TOO_LARGE -> R.string.auto_backup_fail_too_large
    AutoBackupRepository.Failure.NEED_ALL_FILES -> R.string.auto_backup_fail_need_all_files
    AutoBackupRepository.Failure.UNSUPPORTED_LOCATION -> R.string.auto_backup_fail_unsupported_location
    AutoBackupRepository.Failure.UNKNOWN -> R.string.auto_backup_fail_unknown
}

/** 恢复选域时某域不可恢复的原因文案。 */
fun skipReasonRes(reason: RestoreSkipReason): Int = when (reason) {
    RestoreSkipReason.VersionTooNew -> R.string.restore_skip_version_too_new
    RestoreSkipReason.Unreadable -> R.string.restore_skip_unreadable
}
