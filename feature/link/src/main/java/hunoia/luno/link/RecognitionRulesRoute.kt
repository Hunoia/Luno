package hunoia.luno.link

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 识别器设置页路由：由本模块自己声明，`:app` 只负责导航。 */
@Keep
@Serializable
data object RecognitionRulesRoute
