package hunoia.luno.gridpanel.domain

import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.SinglePanel
import hunoia.luno.config.model.data.ActionSettings
import kotlinx.coroutines.flow.Flow

/** 面板域门面（ui 层唯一入口）：网格 / 单功能共用一个配置域。 */
object GridPanelCenter {

    val actionSettings: Flow<ActionSettings> = ConfigProvider.actionSettings

    /** 同步快照兜底：面板打开时解析该面板的键盘行为用。 */
    fun latestActionSettings(): ActionSettings = ConfigProvider.latestActionSettings()

    suspend fun updateActionSettings(
        transform: suspend (ActionSettings) -> ActionSettings,
    ) = ConfigProvider.updateActionSettings(transform)

    /** 识别器规则快照：剪贴板部件长按工具条按 Clipboard 来源预跑规则用。 */
    suspend fun recognitionSettings(): hunoia.luno.config.model.recognition.RecognitionSettings = ConfigProvider.getActionSettings().recognition

    /** 单功能面板配置更新：一功能一块，缺省时从默认几何起步。 */
    suspend fun updateSinglePanel(
        widgetId: String,
        transform: (SinglePanel) -> SinglePanel,
    ) = ConfigProvider.updateActionSettings { settings ->
        val current = settings.singlePanels.panelByWidgetId(widgetId) ?: SinglePanel(widgetId)
        settings.copy(singlePanels = settings.singlePanels.withPanel(transform(current)))
    }
}
