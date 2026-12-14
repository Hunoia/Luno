package hunoia.luno.core.backup

import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.store.SettingsStoreRegistry

/**
 * 备份/恢复唯一入口（原 `ConfigProvider` 的 5 个方法下沉到这里）。
 *
 * 依赖方向：`:core:backup → :core:data`（复用同一份 [SettingsStoreRegistry] 实例与配置存储），
 * 反向不存在，因此 `:core:data` 不再是备份实现的归属模块。
 */
object ConfigBackup {
    private val repository by lazy { ConfigBackupRepository(SettingsStoreRegistry.instance) }

    suspend fun snapshotAll(): Backup = repository.snapshotAll()

    suspend fun restoreAll(backup: Backup) = repository.restoreAll(backup)

    suspend fun resetAll() = repository.resetAll()

    suspend fun snapshotDomain(domain: BackupDomain): Backup = repository.snapshotDomain(domain)

    suspend fun restoreDomain(
        domain: BackupDomain,
        backup: Backup,
    ) = repository.restoreDomain(domain, backup)
}
