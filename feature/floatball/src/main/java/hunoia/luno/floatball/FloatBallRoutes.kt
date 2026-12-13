package hunoia.luno.floatball

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 悬浮球域的路由：由本模块声明，`:app` 只负责导航。
 *
 * 路由随页面一起下沉，`Routes.kt` 不再集中持有各功能模块的页面身份。
 */

/** 悬浮球设置页：尺寸 / 样式 / 三个动作槽。 */
@Keep
@Serializable
data object FloatBallEdit

/**
 * 悬浮球判定区（拖入彩蛋）位置/大小调整页：与小窗调整页同一套全屏调整画布。
 */
@Keep
@Serializable
data object FloatBallDropZoneAdjust

/** 结果胶囊独立设置页（外观 / 队列 + 跳分发规则）。 */
@Keep
@Serializable
data object FloatBallResultCapsule
