package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.NotificationTemplate

/**
 * 同类通知聚合的**纯决策**部分（不碰 Android，JVM 单测覆盖）。
 *
 * 语义：同类活动通知达到阈值时，在通知栏加一条摘要（`setGroupSummary`），
 * 个体通知与超级岛完全不变。摘要文案走该类型预设的聚合模板。
 */
internal object NotificationGrouping {

    /** 聚合分组标签；个体与摘要共用。 */
    fun groupTag(kind: NotificationKind): String = "luno.group.${kind.name}"

    /** 是否该出摘要。 */
    fun shouldAggregate(
        from: Int,
        count: Int,
    ): Boolean = from > 0 && count >= from

    /** 摘要文案：`{count}` / `{kind}` / `{latest}`。 */
    fun summaryContent(
        style: NotificationStyle,
        kindLabel: String,
        count: Int,
        latestText: String,
    ): Pair<String, String> {
        val placeholders = mapOf(
            "count" to count.toString(),
            "kind" to kindLabel,
            "latest" to latestText,
        )
        val title = NotificationTemplate.render(
            style.aggregation.summaryTitleTemplate,
            "$count 条$kindLabel",
            placeholders,
        )
        val text = NotificationTemplate.render(
            style.aggregation.summaryTextTemplate,
            latestText,
            placeholders,
        )
        return title to text
    }
}
