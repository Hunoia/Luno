package hunoia.luno.domain.tune

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.repository.PanelCleaner
import hunoia.luno.core.domain.ActionLibrarySettings
import kotlinx.coroutines.flow.Flow

/** 独立调参域门面（ui 层唯一入口）。 */
object TuneConfig {
    val advanced: Flow<AdvancedSettings> = ConfigProvider.advancedSettings
    val gesture: Flow<GestureSettings> = ConfigProvider.gestureSettings
    val action: Flow<ActionSettings> = ConfigProvider.actionSettings

    /** 返回导航页那一帧的配置兜底：必须是真实值，不能用 `XxxSettings()` 空默认。 */
    fun latestAdvanced(): AdvancedSettings = ConfigProvider.latestAdvancedSettings()

    /** 手势总开关 / 引导设置：首页与「隐藏桌面图标」入口检查用。 */
    fun latestInitial(): InitialSettings = ConfigProvider.latestInitialSettings()

    fun latestGesture(): GestureSettings = ConfigProvider.latestGestureSettings()

    fun latestAction(): ActionSettings = ConfigProvider.latestActionSettings()

    /** 动作库（桌面长按快捷方式槽位取名等 UI 读取用）：与其余域同一入口。 */
    fun latestActionLibrary(): ActionLibrarySettings = ConfigProvider.latestActionLibrarySettings()

    suspend fun getAdvanced(): AdvancedSettings = ConfigProvider.getAdvancedSettings()

    suspend fun getGesture(): GestureSettings = ConfigProvider.getGestureSettings()

    suspend fun getAction(): ActionSettings = ConfigProvider.getActionSettings()

    suspend fun updateAdvanced(transform: suspend (AdvancedSettings) -> AdvancedSettings) = ConfigProvider.updateAdvancedSettings(transform)

    suspend fun updateGesture(transform: suspend (GestureSettings) -> GestureSettings) = ConfigProvider.updateGestureSettings(transform)

    suspend fun updateAction(transform: suspend (ActionSettings) -> ActionSettings) = ConfigProvider.updateActionSettings(transform)

    /** 写盘后立即对齐兜底缓存（写完就返回的页面用，见 `ConfigProvider.syncLatestActionSettings`）。 */
    suspend fun syncActionSnapshot() = ConfigProvider.syncLatestActionSettings()

    /** 引用该面板的处数（面板项 / 触钮槽 / 子手势槽 / 悬浮球）：删面板前提示用。 */
    suspend fun countPanelReferences(panelId: String): Int = PanelCleaner.countPanelReferences(panelId)

    /** 删除引用清理：删面板后清掉各处指向它的动作（含长按变体）。 */
    suspend fun cleanPanelReferences(deletedId: String) = PanelCleaner.cleanPanelReferences(deletedId)
}
