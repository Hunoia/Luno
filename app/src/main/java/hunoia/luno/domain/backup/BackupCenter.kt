package hunoia.luno.domain.backup

import android.content.Context
import android.net.Uri
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.core.backup.BackupOperator
import hunoia.luno.core.backup.ConfigBackup
import hunoia.luno.core.backup.RestoreInspection
import hunoia.luno.core.backup.RestoreOutcome
import hunoia.luno.core.backup.RestorePrecheckResult
import hunoia.luno.facade.BackupFacade
import hunoia.luno.gridpanel.PanelResources
import hunoia.luno.service.ServiceAutoStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 备份域门面（ui 层唯一入口，整机 + 单域两级）。 */
object BackupCenter : BackupFacade {
    /** 恢复/重置只落 DataStore；把保活 prefs 对齐并按恢复后的配置启停常驻服务（见 ServiceAutoStart）。 */
    private fun syncRuntimeAfterRestore() {
        ServiceAutoStart.syncAfterConfigRestore(
            hunoia.luno.core.AppContext
                .get(),
        )
    }

    // ---- 自动备份：委托给 WorkManager 子系统 ----

    override val autoBackupSettings: kotlinx.coroutines.flow.Flow<hunoia.luno.config.model.data.AutoBackupSettings>
        get() = AutoBackupCenter.settings

    override fun latestAutoBackupSettings(): hunoia.luno.config.model.data.AutoBackupSettings = AutoBackupCenter.latestSettings()

    override suspend fun autoBackupTreeUri(): Uri? = AutoBackupCenter.treeUri()

    override suspend fun hasAutoBackupTree(context: Context): Boolean = AutoBackupCenter.hasStoredTree(context)

    override suspend fun adoptAutoBackupTree(
        context: Context,
        treeUri: Uri,
        enable: Boolean,
    ) = AutoBackupCenter.adoptTree(context, treeUri, enable)

    override suspend fun setAutoBackupEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        AutoBackupCenter.setEnabled(context, enabled)
    }

    override suspend fun setAutoBackupTimeOfDay(
        context: Context,
        minutes: Int,
    ) {
        AutoBackupCenter.setTimeOfDay(context, minutes)
    }

    override suspend fun setAutoBackupKeepCount(count: Int) {
        AutoBackupCenter.setKeepCount(count)
    }

    override suspend fun setAutoBackupOnUpgrade(
        context: Context,
        enabled: Boolean,
    ) {
        AutoBackupCenter.setBackupOnUpgrade(context, enabled)
    }

    override suspend fun setAutoBackupFileNameTemplate(template: String) {
        AutoBackupCenter.setAutoFileNameTemplate(template)
    }

    override suspend fun setManualBackupFileNameTemplate(template: String) {
        AutoBackupCenter.setManualFileNameTemplate(template)
    }

    override fun runAutoBackupNow(context: Context) = AutoBackupCenter.runNow(context)

    override suspend fun listAutoBackups(context: Context): List<hunoia.luno.core.backup.AutoBackupFile> = AutoBackupCenter.listBackups(context)

    override fun autoBackupTreeDisplayName(
        context: Context,
        treeUri: Uri,
    ): String? = AutoBackupCenter.treeDisplayName(context, treeUri)

    override suspend fun snapshotAll(): Backup = withContext(Dispatchers.IO) {
        ConfigBackup.snapshotAll()
    }

    override suspend fun restoreAll(backup: Backup) = withContext(Dispatchers.IO) {
        ConfigBackup.restoreAll(backup)
        PanelResources.cleanup()
        syncRuntimeAfterRestore()
    }

    override suspend fun resetAll() = withContext(Dispatchers.IO) {
        ConfigBackup.resetAll()
        hunoia.luno.action.model.actions.ShortcutIconFiles
            .deleteAll(
                hunoia.luno.core.AppContext
                    .get(),
            )
        PanelResources.cleanup()
        syncRuntimeAfterRestore()
    }

    override suspend fun snapshotDomain(domain: BackupDomain): Backup = withContext(Dispatchers.IO) {
        ConfigBackup.snapshotDomain(domain)
    }

    override suspend fun restoreDomain(
        domain: BackupDomain,
        backup: Backup,
    ) = withContext(Dispatchers.IO) {
        ConfigBackup.restoreDomain(domain, backup)
        PanelResources.cleanup()
        syncRuntimeAfterRestore()
    }

    override suspend fun backup(
        context: Context,
        saveTo: Uri,
    ) = withContext(Dispatchers.IO) {
        BackupOperator.backup(context, saveTo)
    }

    override fun precheckRestore(
        context: Context,
        restoreFrom: Uri,
    ): RestorePrecheckResult = BackupOperator.precheckRestore(context, restoreFrom)

    override fun inspectRestore(
        context: Context,
        restoreFrom: Uri,
    ): RestoreInspection = BackupOperator.inspect(context, restoreFrom)

    override suspend fun restore(
        context: Context,
        restoreFrom: Uri,
    ): RestoreOutcome = withContext(Dispatchers.IO) {
        val outcome = BackupOperator.restore(context, restoreFrom)
        PanelResources.cleanup()
        syncRuntimeAfterRestore()
        outcome
    }

    override suspend fun restoreSelected(
        context: Context,
        restoreFrom: Uri,
        domains: Set<BackupDomain>,
    ): RestoreOutcome = withContext(Dispatchers.IO) {
        val outcome = BackupOperator.restore(context, restoreFrom, domains)
        PanelResources.cleanup()
        syncRuntimeAfterRestore()
        outcome
    }

    override suspend fun exportDomain(
        context: Context,
        domain: BackupDomain,
        saveTo: Uri,
    ) = withContext(Dispatchers.IO) {
        BackupOperator.exportDomain(context, domain, saveTo)
    }

    override suspend fun importDomain(
        context: Context,
        domain: BackupDomain,
        restoreFrom: Uri,
    ) = withContext(Dispatchers.IO) {
        BackupOperator.importDomain(context, domain, restoreFrom)
        PanelResources.cleanup()
        syncRuntimeAfterRestore()
    }
}
