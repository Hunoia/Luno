package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.NotificationAggregationStyle
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 同类聚合的纯决策：阈值、分组标签、摘要文案。 */
class NotificationGroupingTest {

    @Test
    fun `达到阈值才聚合`() {
        assertTrue(NotificationGrouping.shouldAggregate(from = 3, count = 3))
        assertTrue(NotificationGrouping.shouldAggregate(from = 3, count = 5))
        assertFalse(NotificationGrouping.shouldAggregate(from = 3, count = 2))
        // 0 = 关闭：多少条都不聚。
        assertFalse(NotificationGrouping.shouldAggregate(from = 0, count = 99))
    }

    @Test
    fun `分组标签按类型且稳定`() {
        assertEquals("luno.group.REMINDER", NotificationGrouping.groupTag(NotificationKind.REMINDER))
        assertEquals("luno.group.SYSTEM", NotificationGrouping.groupTag(NotificationKind.SYSTEM))
    }

    @Test
    fun `摘要文案占位替换且空模板用默认`() {
        val style = NotificationStyle(aggregation = NotificationAggregationStyle())
        val (title, text) = NotificationGrouping.summaryContent(
            style = style,
            kindLabel = "习惯提醒",
            count = 4,
            latestText = "喝水 2/3",
        )
        assertEquals("4 条习惯提醒", title)
        assertEquals("喝水 2/3", text)
    }

    @Test
    fun `自定义模板生效且未提供占位被隐藏`() {
        val style = NotificationStyle(
            aggregation = NotificationAggregationStyle(
                summaryTitleTemplate = "{count} 条{kind}",
                summaryTextTemplate = "{latest}（{name}）",
            ),
        )
        val (title, text) = NotificationGrouping.summaryContent(
            style = style,
            kindLabel = "待办",
            count = 2,
            latestText = "买牛奶",
        )
        assertEquals("2 条待办", title)
        // {name} 不在占位表里 → 直接隐藏，不露字面量。
        assertEquals("买牛奶（）", text)
    }
}
