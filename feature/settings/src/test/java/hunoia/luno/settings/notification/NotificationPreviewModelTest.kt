package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSide
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationActionSlot
import hunoia.luno.config.model.notification.NotificationActionSource
import hunoia.luno.config.model.notification.NotificationActionStyle
import hunoia.luno.config.model.notification.NotificationIslandStyle
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationShadeStyle
import hunoia.luno.config.model.notification.NotificationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预览模型：模板渲染、按钮 / 提示行解析与进度换算。 */
class NotificationPreviewModelTest {

    @Test
    fun `预览使用试发参数渲染模板并隐藏未知占位`() {
        val style = NotificationStyle(
            mode = NotificationMode.ISLAND,
            shade = NotificationShadeStyle(titleTemplate = "{value} {missing}"),
            island = NotificationIslandStyle(
                tickerTemplate = "{rule}",
                card = IslandCard(titleTemplate = "{value}", subtitleTemplate = "{body}"),
            ),
        )
        val payload = NotificationTestPayload(
            title = "原始标题",
            text = "原始正文",
            capsule = "原始胶囊",
            placeholders = listOf(TestPlaceholder("value", "A-1234"), TestPlaceholder("rule", "取餐码")),
        )
        val model = NotificationPreviewModelFactory.build(style, payload)
        assertEquals("A-1234", model.title)
        assertEquals("取餐码", model.ticker)
        assertEquals("A-1234", model.cardTitle)
        assertEquals("原始正文", model.cardSubtitle)
    }

    @Test
    fun `按钮槽位按来源与位置解析为整行和提示行`() {
        val style = NotificationStyle(
            mode = NotificationMode.ISLAND,
            island = NotificationIslandStyle(
                islandProperty = IslandPropertyMode.ACTION,
                card = IslandCard(hintTemplate = "点击结束"),
            ),
            actions = NotificationActionStyle(
                slots = listOf(
                    NotificationActionSlot(
                        source = NotificationActionSource.CALLER_FIRST,
                        place = NotificationActionPlace.ROW,
                        titleTemplate = "执行{name}",
                    ),
                    NotificationActionSlot(
                        source = NotificationActionSource.CALLER_SECOND,
                        place = NotificationActionPlace.HINT,
                    ),
                ),
            ),
        )
        val payload = NotificationTestPayload(
            placeholders = listOf(TestPlaceholder("name", "完成")),
            actions = listOf(
                TestAction("原动作一", TestActionBehavior.Dismiss),
                TestAction("原动作二", TestActionBehavior.Collapse),
            ),
        )
        val model = NotificationPreviewModelFactory.build(style, payload)
        assertEquals(1, model.rowActions.size)
        assertEquals("执行完成", model.rowActions.single().title)
        assertNotNull(model.hintAction)
        assertEquals("原动作二", model.hintAction?.title)
        assertTrue("未填标签文字时不能把按钮文案复制进标签", model.hintContent.isBlank())
    }

    @Test
    fun `显式填写提示标签文字时才保留标签`() {
        val style = NotificationStyle(
            mode = NotificationMode.ISLAND,
            island = NotificationIslandStyle(
                islandProperty = IslandPropertyMode.ACTION,
                card = IslandCard(hintTemplate = "点击结束", hintContentTemplate = "已完成"),
            ),
            actions = NotificationActionStyle(
                slots = listOf(
                    NotificationActionSlot(
                        source = NotificationActionSource.CALLER_FIRST,
                        place = NotificationActionPlace.HINT,
                    ),
                ),
            ),
        )
        val payload = NotificationTestPayload(
            actions = listOf(TestAction("完成", TestActionBehavior.Dismiss)),
        )
        val model = NotificationPreviewModelFactory.build(style, payload)
        assertEquals("已完成", model.hintContent)
        assertEquals("完成", model.hintAction?.title)
    }

    @Test
    fun `进度按跟随与固定策略换算`() {
        val payload = NotificationTestPayload(
            progressEnabled = true,
            progressCount = 1,
            progressTarget = 4,
        )
        val follow = NotificationPreviewModelFactory.build(
            NotificationStyle(
                mode = NotificationMode.ISLAND,
                island = NotificationIslandStyle(progress = hunoia.luno.config.model.notification.IslandProgressStyle()),
            ),
            payload,
        )
        assertEquals(25, follow.progressPercent)
        assertTrue(follow.hasProgress)

        val fixed = NotificationPreviewModelFactory.build(
            NotificationStyle(
                mode = NotificationMode.ISLAND,
                island = NotificationIslandStyle(
                    progress = hunoia.luno.config.model.notification.IslandProgressStyle(
                        mode = IslandProgressMode.FIXED,
                        fixedPercent = 75,
                    ),
                ),
            ),
            NotificationTestPayload(),
        )
        assertEquals(75, fixed.progressPercent)

        val off = NotificationPreviewModelFactory.build(
            NotificationStyle(
                mode = NotificationMode.ISLAND,
                island = NotificationIslandStyle(
                    progress = hunoia.luno.config.model.notification.IslandProgressStyle(mode = IslandProgressMode.OFF),
                ),
            ),
            payload,
        )
        assertNull(off.progressPercent)
    }

    @Test
    fun `收起态预览左右各自按来源取文案`() {
        val style = NotificationStyle(
            mode = NotificationMode.ISLAND,
            island = NotificationIslandStyle(
                layout = IslandLayout(
                    left = IslandLayoutSide(
                        slot = IslandLayoutSlot.ICON_TEXT,
                        titleTemplate = "{title}",
                        subtitleTemplate = "{body}",
                        frontTitleTemplate = "左",
                    ),
                    right = IslandLayoutSide(
                        slot = IslandLayoutSlot.TEXT,
                        titleTemplate = "{capsule}",
                    ),
                ),
            ),
        )
        val payload = NotificationTestPayload(
            title = "通知标题",
            text = "通知正文",
            capsule = "胶囊摘要",
        )
        val model = NotificationPreviewModelFactory.build(style, payload)
        assertEquals("左", model.collapsedLeft.frontTitle)
        assertEquals("通知标题", model.collapsedLeft.title)
        assertEquals("通知正文", model.collapsedLeft.subtitle)
        assertEquals("胶囊摘要", model.collapsedRight.title)
        assertEquals("", model.collapsedRight.subtitle)
    }
}
