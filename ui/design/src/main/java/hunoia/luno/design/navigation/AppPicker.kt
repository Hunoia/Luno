package hunoia.luno.design.navigation

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 应用选择器路由：请求经 [PendingAppPicker] 进程内传递（含不可序列化的回调）。 */
@Keep
@Serializable
data object AppPicker
