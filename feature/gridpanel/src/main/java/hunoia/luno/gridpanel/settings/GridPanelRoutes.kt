package hunoia.luno.gridpanel.settings

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 面板设置的路由：面板列表与三种面板编辑页都由本模块声明。 */

/** 面板总览：动作面板 / 单功能面板 / 网格面板三组。 */
@Keep
@Serializable
data object ActionPanelList

/** 动作面板编辑（名称 + 项列表）。 */
@Keep
@Serializable
data class ActionPanelEdit(
    val panelId: String,
)

/** 网格面板属性编辑（名称/列数/宽高比）；项在面板内编辑。 */
@Keep
@Serializable
data class GridPanelEdit(
    val panelId: String,
)

/** 单功能面板设置：widgetId 固定，决定是哪块功能面板。 */
@Keep
@Serializable
data class SinglePanelEdit(
    val widgetId: String,
)
