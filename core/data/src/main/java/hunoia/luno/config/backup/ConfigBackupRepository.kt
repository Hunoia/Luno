package hunoia.luno.config.backup

import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.data.AnnotateSettings
import hunoia.luno.config.model.data.AppControlSettings
import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.config.model.data.BackupVersions
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GlobalGestureSettings
import hunoia.luno.config.model.data.SubGestureSettings
import hunoia.luno.config.model.exportablePinned
import hunoia.luno.config.model.records.HabitConfig
import hunoia.luno.config.model.records.TodoConfig
import hunoia.luno.config.model.records.TrendConfig
import hunoia.luno.config.model.system.AppUsageStats
import hunoia.luno.config.model.system.BatteryHistory
import hunoia.luno.config.store.SettingsStores
import hunoia.luno.core.domain.ActionLibrarySettings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import hunoia.luno.core.LunoLog as Log

internal class ConfigBackupRepository(
    private val stores: SettingsStores,
) {
    /** 记账域的 Room 仓库：备份链路是它的第二个消费方（第一个是 LedgerCenter）。 */
    private val ledgerRepository by lazy {
        hunoia.luno.core.data.ledger.LedgerRepository.get(hunoia.luno.core.AppContext.get())
    }

    /** 笔记域的 Room 仓库：备份链路是它的第二个消费方（第一个是 NotesCenter）。 */
    private val notesRepository by lazy {
        hunoia.luno.core.data.notes.NotesRepository.get(hunoia.luno.core.AppContext.get())
    }

    suspend fun snapshotAll(): Backup = coroutineScope {
        val initialDeferred = async { stores._initialSettings.data.first() }
        val advancedDeferred = async { stores._advancedSettings.data.first() }
        val gestureDeferred = async { stores._gestureSettings.data.first() }
        val actionDeferred = async { stores._actionSettings.data.first() }
        val buttonsDeferred = async { stores._gestureButtons.data.first() }
        val globalGestureDeferred = async { stores._globalGesture.data.first() }
        val qlaDeferred = async { stores._quickAppLauncherSettings.data.first() }
        val subGestureDeferred = async { stores._subGestureSettings.data.first() }
        val actionLibraryDeferred = async { stores._actionLibrarySettings.data.first() }
        val quickSearchDeferred = async { stores._quickSearchSettings.data.first() }
        val habitDeferred = async { stores._habitConfig.data.first() }
        val todoDeferred = async { stores._todoConfig.data.first() }
        val trendDeferred = async { stores._trendConfig.data.first() }
        val annotateDeferred = async { stores._annotateSettings.data.first() }
        val clipboardSettingsDeferred = async { stores._clipboardSettings.data.first() }
        val clipboardHistoryDeferred = async { stores._clipboardHistory.data.first() }
        val appControlDeferred = async { stores._appControlSettings.data.first() }
        val ledgerDeferred = async { ledgerRepository.configOnce() }
        val notesDeferred = async { notesRepository.configOnce() }
        Backup(
            backupFormatVersion = BackupVersions.FORMAT,
            gestureSchemaVersion = BackupVersions.GESTURE,
            tuneSchemaVersion = BackupVersions.TUNE,
            actionSchemaVersion = BackupVersions.ACTION,
            searchSchemaVersion = BackupVersions.SEARCH,
            habitSchemaVersion = BackupVersions.HABIT,
            todoSchemaVersion = BackupVersions.TODO,
            annotateSchemaVersion = BackupVersions.ANNOTATE,
            clipboardSchemaVersion = BackupVersions.CLIPBOARD,
            appControlSchemaVersion = BackupVersions.APP_CONTROL,
            trendSchemaVersion = BackupVersions.TREND,
            ledgerSchemaVersion = BackupVersions.LEDGER,
            notesSchemaVersion = BackupVersions.NOTES,
            initialSettings = initialDeferred.await(),
            advancedSettings = advancedDeferred.await(),
            gestureSettings = gestureDeferred.await(),
            actionSettings = actionDeferred.await(),
            gestureButtons = buttonsDeferred.await(),
            globalGesture = globalGestureDeferred.await(),
            quickAppLauncherSettings = qlaDeferred.await(),
            subGestureSettings = subGestureDeferred.await(),
            actionLibrarySettings = actionLibraryDeferred.await(),
            quickSearchSettings = quickSearchDeferred.await(),
            habitConfig = habitDeferred.await(),
            todoConfig = todoDeferred.await(),
            trendConfig = trendDeferred.await(),
            annotateSettings = annotateDeferred.await(),
            clipboardSettings = clipboardSettingsDeferred.await(),
            clipboardPinned = clipboardHistoryDeferred.await().exportablePinned().ifEmpty { null },
            appControlSettings = appControlDeferred.await(),
            ledgerConfig = ledgerDeferred.await(),
            notesConfig = notesDeferred.await(),
        )
    }

    suspend fun restoreAll(backup: Backup) = withRollback {
        writeAll(backup)
    }

    /**
     * 逐段写回：段清单与解码表是同一个 [BackupSections]，不再有三份平行清单。
     * 段自己的读时归一化（搜索引擎去重 / 剪贴板 clamp）在段描述符里完成。
     */
    private suspend fun writeAll(backup: Backup) = coroutineScope {
        val context = BackupWriteContext(stores, ledgerRepository, notesRepository)
        BackupSections.all.forEach { section ->
            launch {
                try {
                    section.persistFrom(context, backup)
                } catch (e: Exception) {
                    throw IllegalStateException(
                        "restore failed: ${section.key} write failed: ${e::class.simpleName} ${e.message}",
                        e,
                    )
                }
            }
        }
    }

    /**
     * 恢复是跨 10 个 DataStore 的多写，不存在真正的原子提交。失败时把操作前的
     * 全量快照写回去，避免用户停在「一半新配置、一半旧配置」的混合状态。
     */
    private suspend fun withRollback(block: suspend () -> Unit) {
        val previous = snapshotAll()
        try {
            block()
        } catch (e: Exception) {
            withContext(NonCancellable) {
                runCatching { writeAll(previous) }
                    .onFailure { Log.e("LunoBackup", "restore rollback failed", it) }
            }
            throw e
        }
    }

    /** 单域快照：域内包含哪些段由 [BackupDomainRegistry] 注册的投影决定。 */
    suspend fun snapshotDomain(domain: BackupDomain): Backup {
        BuiltinBackupDomains.ensure()
        return BackupDomainRegistry.snapshot(snapshotAll(), domain)
    }

    /** 单域恢复：只写该域投影，绝不写文件里夹带的其它段。 */
    suspend fun restoreDomain(
        domain: BackupDomain,
        backup: Backup,
    ) = restoreAll(BackupDomainRegistry.snapshot(backup, domain))

    suspend fun resetAll() = withRollback {
        resetStores()
    }

    private suspend fun resetStores() = coroutineScope {
        launch { stores._initialSettings.updateData { InitialSettings() } }
        launch { stores._advancedSettings.updateData { AdvancedSettings() } }
        launch { stores._gestureSettings.updateData { GestureSettings() } }
        launch { stores._actionSettings.updateData { ActionSettings() } }
        launch { stores._gestureButtons.updateData { GestureButton.Defaults } }
        launch { stores._globalGesture.updateData { GlobalGestureSettings() } }
        launch { stores._quickAppLauncherSettings.updateData { QuickAppLauncherSettings() } }
        launch { stores._appUsageStats.updateData { AppUsageStats() } }
        launch { stores._batteryHistory.updateData { BatteryHistory() } }
        launch { stores._clipboardHistory.updateData { ClipboardHistory() } }
        launch { stores._clipboardSettings.updateData { ClipboardSettings() } }
        launch { stores._subGestureSettings.updateData { SubGestureSettings() } }
        launch { stores._actionLibrarySettings.updateData { ActionLibrarySettings() } }
        launch { stores._quickSearchSettings.updateData { QuickSearchSettings() } }
        launch { stores._habitConfig.updateData { HabitConfig() } }
        launch { stores._todoConfig.updateData { TodoConfig() } }
        launch { stores._trendConfig.updateData { TrendConfig() } }
        launch { stores._annotateSettings.updateData { AnnotateSettings() } }
        launch { stores._appControlSettings.updateData { AppControlSettings() } }
        launch { ledgerRepository.resetToSeed() }
        launch { notesRepository.resetAll() }
    }
}
