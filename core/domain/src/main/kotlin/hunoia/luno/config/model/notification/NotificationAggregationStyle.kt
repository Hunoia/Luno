package hunoia.luno.config.model.notification

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 同类通知聚合：活动数达到 [from] 时在通知栏加一条摘要（个体通知与岛不受影响）。
 *
 * 摘要走该类型引用的预设，占位为 `{count}` / `{kind}` / `{latest}`。
 */
@Serializable
@Keep
data class NotificationAggregationStyle(
    /** 达到多少条开始聚合；0 = 关闭。 */
    val from: Int = 3,
    /** 摘要标题模板；空 = 不显示标题。 */
    val summaryTitleTemplate: String = "{count} 条{kind}",
    /** 摘要正文模板；空 = 不显示正文。 */
    val summaryTextTemplate: String = "{latest}",
) {
    companion object {
        /** 聚合阈值可选档位；0 = 关。 */
        val FROM_OPTIONS = listOf(0, 3, 5)
    }
}
