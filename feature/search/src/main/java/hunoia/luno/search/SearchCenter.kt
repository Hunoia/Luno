package hunoia.luno.search

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.QuickAppSnapshot
import hunoia.luno.config.model.QuickLauncherGeometry
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.system.AppUsageStats
import hunoia.luno.core.domain.ActionLibrarySettings
import hunoia.luno.quickaccess.query.catalog.SystemAppsVisibility
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 搜索启动域门面（ui 层唯一入口）。 */
object SearchCenter {
    val launcher: Flow<QuickAppLauncherSettings> = ConfigProvider.quickAppLauncherSettings

    /** 首帧兜底：必须是真实值，不能用 `QuickAppLauncherSettings()` 空默认。 */
    fun latestLauncher(): QuickAppLauncherSettings = ConfigProvider.latestQuickAppLauncherSettings()
    val appUsage: Flow<AppUsageStats> = ConfigProvider.appUsageStats
    val search: Flow<QuickSearchSettings> = ConfigProvider.quickSearchSettings

    /** 返回导航页那一帧的配置兜底：必须是真实值，不能用 `QuickSearchSettings()` 空默认。 */
    fun latestSearch(): QuickSearchSettings = ConfigProvider.latestQuickSearchSettings()

    /** 启动器/搜索面（快速启动面板 / 应用抽屉 / 快速搜索）两类系统包开关；全局开关。 */
    val showSystemApps: Flow<SystemAppsVisibility> =
        ConfigProvider.actionSettings.map {
            SystemAppsVisibility(it.showUILessSystemComponents, it.showNoEntrySystemApps)
        }

    /** 首帧兜底：当前系统应用开关（索引 / 列表构建时不能落回默认值）。 */
    fun latestShowSystemApps(): SystemAppsVisibility = ConfigProvider.latestActionSettings().let {
        SystemAppsVisibility(it.showUILessSystemComponents, it.showNoEntrySystemApps)
    }

    /** 搜索面板展示动作库条目所需的只读投影，避免 quickaccess 直连配置存储。 */
    val actionLibrary: Flow<ActionLibrarySettings> = ConfigProvider.actionLibrarySettings

    /** 首帧兜底：必须是真实值，不能用 `ActionLibrarySettings()` 空默认。 */
    fun latestActionLibrary(): ActionLibrarySettings = ConfigProvider.latestActionLibrarySettings()

    suspend fun updateLauncher(transform: suspend (QuickAppLauncherSettings) -> QuickAppLauncherSettings) = ConfigProvider.updateQuickAppLauncherSettings(transform)

    suspend fun updateSearch(transform: suspend (QuickSearchSettings) -> QuickSearchSettings) = ConfigProvider.updateQuickSearchSettings(transform)

    suspend fun updateLauncherLayout(
        layout: QuickLauncherGeometry,
        landscape: Boolean,
    ) = ConfigProvider.updateQuickAppLauncherLayout(layout, landscape)

    suspend fun getSnapshot(): QuickAppSnapshot = ConfigProvider.getQuickAppSnapshot()
}
