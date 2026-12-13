package hunoia.luno.config.store

import androidx.datastore.core.DataStore
import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.ClipboardHistory
import hunoia.luno.config.model.ClipboardSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.QuickAppSnapshot
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.data.AnnotateSettings
import hunoia.luno.config.model.data.AppControlSettings
import hunoia.luno.config.model.data.AutoBackupSettings
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.config.model.data.GlobalGestureSettings
import hunoia.luno.config.model.data.SubGestureSettings
import hunoia.luno.config.model.records.HabitConfig
import hunoia.luno.config.model.records.TodoConfig
import hunoia.luno.config.model.records.TrendConfig
import hunoia.luno.config.model.system.AppUsageStats
import hunoia.luno.config.model.system.BatteryHistory
import hunoia.luno.config.model.withUniqueEngineTriggers
import hunoia.luno.core.AppContext
import hunoia.luno.core.domain.ActionLibrarySettings
import hunoia.luno.core.domain.DynamicShortcutRefs
import hunoia.luno.core.domain.HomeSwitchSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SettingsStores(
    internal val _initialSettings: DataStore<InitialSettings>,
    internal val _advancedSettings: DataStore<AdvancedSettings>,
    internal val _gestureSettings: DataStore<GestureSettings>,
    internal val _actionSettings: DataStore<ActionSettings>,
    internal val _gestureButtons: DataStore<List<GestureButton>>,
    internal val _globalGesture: DataStore<GlobalGestureSettings>,
    internal val _quickAppLauncherSettings: DataStore<QuickAppLauncherSettings>,
    internal val _subGestureSettings: DataStore<SubGestureSettings>,
    internal val _actionLibrarySettings: DataStore<ActionLibrarySettings>,
    internal val _quickAppSnapshot: DataStore<QuickAppSnapshot>,
    internal val _quickSearchSettings: DataStore<QuickSearchSettings>,
    internal val _appUsageStats: DataStore<AppUsageStats>,
    internal val _batteryHistory: DataStore<BatteryHistory>,
    internal val _clipboardHistory: DataStore<ClipboardHistory>,
    internal val _clipboardSettings: DataStore<ClipboardSettings>,
    internal val _habitConfig: DataStore<HabitConfig>,
    internal val _todoConfig: DataStore<TodoConfig>,
    internal val _trendConfig: DataStore<TrendConfig>,
    internal val _annotateSettings: DataStore<AnnotateSettings>,
    internal val _autoBackup: DataStore<AutoBackupSettings>,
    internal val _appControlSettings: DataStore<AppControlSettings>,
    internal val _dynamicShortcutRefs: DataStore<DynamicShortcutRefs>,
    internal val _homeSwitchSnapshot: DataStore<HomeSwitchSnapshot>,
) {
    val initialSettings: Flow<InitialSettings> = _initialSettings.data
    val advancedSettings: Flow<AdvancedSettings> = _advancedSettings.data
    val gestureSettings: Flow<GestureSettings> = _gestureSettings.data
    val actionSettings: Flow<ActionSettings> = _actionSettings.data
    val gestureButtons: Flow<List<GestureButton>> = _gestureButtons.data
    val globalGesture: Flow<GlobalGestureSettings> = _globalGesture.data
    val quickAppLauncherSettings: Flow<QuickAppLauncherSettings> = _quickAppLauncherSettings.data
    val subGestureSettings: Flow<SubGestureSettings> = _subGestureSettings.data
    val actionLibrarySettings: Flow<ActionLibrarySettings> = _actionLibrarySettings.data
    val quickSearchSettings: Flow<QuickSearchSettings> =
        _quickSearchSettings.data.map { it.withUniqueEngineTriggers() }
    val appUsageStats: Flow<AppUsageStats> = _appUsageStats.data

    /** 电量 / 功率历史：7 天瞬态曲线数据，不进备份。 */
    val batteryHistory: Flow<BatteryHistory> = _batteryHistory.data
    val clipboardHistory: Flow<ClipboardHistory> = _clipboardHistory.data
    val clipboardSettings: Flow<ClipboardSettings> = _clipboardSettings.data.map { it.coerced() }
    val habitConfig: Flow<HabitConfig> = _habitConfig.data
    val todoConfig: Flow<TodoConfig> = _todoConfig.data
    val trendConfig: Flow<TrendConfig> = _trendConfig.data
    val annotateSettings: Flow<AnnotateSettings> = _annotateSettings.data

    /** 定时自动备份状态：设备本地，不进备份、不被「恢复默认设置」清掉。 */
    val autoBackup: Flow<AutoBackupSettings> = _autoBackup.data

    /** 应用冻结：一键名单；禁用状态由系统查询，不走配置。 */
    val appControlSettings: Flow<AppControlSettings> = _appControlSettings.data

    /** 动态快捷方式导入记录：设备本地引用，不进备份、不被 resetAll 清掉。 */
    val dynamicShortcutRefs: Flow<DynamicShortcutRefs> = _dynamicShortcutRefs.data

    /** 临时桌面环境快照：设备瞬态，不进备份。 */
    val homeSwitchSnapshot: Flow<HomeSwitchSnapshot> = _homeSwitchSnapshot.data

    /** 只读不订阅：面板首开同步取一次就够，不需要一条常驻的 flow。 */
    suspend fun readQuickAppSnapshot(): QuickAppSnapshot = _quickAppSnapshot.data.first()

    companion object {
        fun create(): SettingsStores {
            val ctx = AppContext.get()
            return SettingsStores(
                _initialSettings = ctx.dataStore(DataStoreFiles.INITIAL_SETTINGS, InitialSettings()),
                _advancedSettings = ctx.dataStore(DataStoreFiles.ADVANCED_SETTINGS, AdvancedSettings()),
                _gestureSettings = ctx.dataStore(DataStoreFiles.GESTURE_SETTINGS, GestureSettings()),
                _actionSettings = ctx.dataStore(DataStoreFiles.ACTION_SETTINGS, ActionSettings()),
                _gestureButtons = ctx.dataStore(DataStoreFiles.GESTURE_BUTTONS, GestureButton.Defaults),
                _globalGesture = ctx.dataStore(DataStoreFiles.GLOBAL_GESTURE, GlobalGestureSettings()),
                _quickAppLauncherSettings = ctx.dataStore(DataStoreFiles.QUICK_APP_LAUNCHER, QuickAppLauncherSettings()),
                _subGestureSettings = ctx.dataStore(DataStoreFiles.SUB_GESTURE_SETTINGS, SubGestureSettings()),
                _actionLibrarySettings = ctx.dataStore(DataStoreFiles.ACTION_LIBRARY_SETTINGS, ActionLibrarySettings()),
                _quickAppSnapshot = ctx.dataStore(DataStoreFiles.QUICK_APP_SNAPSHOT, QuickAppSnapshot()),
                _quickSearchSettings = ctx.dataStore(DataStoreFiles.QUICK_SEARCH_SETTINGS, QuickSearchSettings()),
                _appUsageStats = ctx.dataStore(DataStoreFiles.APP_USAGE_STATS, AppUsageStats()),
                _batteryHistory = ctx.dataStore(DataStoreFiles.BATTERY_HISTORY, BatteryHistory()),
                _clipboardHistory = ctx.dataStore(DataStoreFiles.CLIPBOARD_HISTORY, ClipboardHistory()),
                _clipboardSettings = ctx.dataStore(DataStoreFiles.CLIPBOARD_SETTINGS, ClipboardSettings()),
                _habitConfig = ctx.dataStore(DataStoreFiles.HABITS, HabitConfig()),
                _todoConfig = ctx.dataStore(DataStoreFiles.TODOS, TodoConfig()),
                _trendConfig = ctx.dataStore(DataStoreFiles.TRENDS, TrendConfig()),
                _annotateSettings = ctx.dataStore(DataStoreFiles.ANNOTATE_SETTINGS, AnnotateSettings()),
                _autoBackup = ctx.dataStore(DataStoreFiles.AUTO_BACKUP, AutoBackupSettings()),
                _appControlSettings = ctx.dataStore(DataStoreFiles.APP_CONTROL_SETTINGS, AppControlSettings()),
                _dynamicShortcutRefs = ctx.dataStore(DataStoreFiles.DYNAMIC_SHORTCUTS, DynamicShortcutRefs()),
                _homeSwitchSnapshot = ctx.dataStore(DataStoreFiles.HOME_SWITCH_SNAPSHOT, HomeSwitchSnapshot(homePackage = "")),
            )
        }
    }
}
