package hunoia.luno.quickaccess

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 搜索引擎设置页路由：由本模块自己声明，`:app` 只负责导航。 */
@Keep
@Serializable
data object SearchEngineSettings

/** 引擎编辑页（引擎设置页的下级页）；engineId 空 = 新增。 */
@Keep
@Serializable
data class SearchEngineEdit(
    val engineId: String = "",
)

/** 搜索内容源与来源标识设置（引擎设置页的子页）。 */
@Keep
@Serializable
data object SearchSourceSettings
