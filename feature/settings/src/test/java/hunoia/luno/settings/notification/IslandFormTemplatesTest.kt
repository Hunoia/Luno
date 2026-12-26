package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationShadeStyle
import hunoia.luno.config.model.notification.NotificationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 岛形态模板：结构写入、形态推断与分区可见性。 */
class IslandFormTemplatesTest {

    @Test
    fun `纯信息形态关闭按钮与进度并固定为信息卡`() {
        val style = IslandFormTemplates.apply(
            IslandFormId.Info,
            NotificationStyle(
                mode = NotificationMode.STANDARD,
                shade = NotificationShadeStyle(titleTemplate = "{value}"),
            ),
        )
        assertEquals(NotificationMode.ISLAND, style.mode)
        assertEquals(IslandPropertyMode.INFO, style.island.islandProperty)
        assertEquals(IslandProgressMode.OFF, style.island.progress.mode)
        assertTrue(style.actionSlots().none { it.visible })
        // 内容字段保持不变
        assertEquals("{value}", style.shade.titleTemplate)
    }

    @Test
    fun `按钮形态写入两个整行按钮槽位`() {
        val style = IslandFormTemplates.initialStyle(IslandFormId.Action)
        val slots = style.actionSlots().filter { it.visible }
        assertEquals(2, slots.size)
        assertTrue(slots.all { it.place == NotificationActionPlace.ROW })
        assertEquals(IslandPropertyMode.ACTION, style.island.islandProperty)
    }

    @Test
    fun `底部操作形态只保留一个提示行按钮`() {
        val style = IslandFormTemplates.initialStyle(IslandFormId.HintAction)
        val slots = style.actionSlots().filter { it.visible }
        assertEquals(1, slots.size)
        assertEquals(NotificationActionPlace.HINT, slots.single().place)
    }

    @Test
    fun `进度形态跟随通知进度`() {
        val style = IslandFormTemplates.initialStyle(IslandFormId.Progress)
        assertEquals(IslandProgressMode.FOLLOW, style.island.progress.mode)
        assertTrue(style.actionSlots().none { it.visible })
    }

    @Test
    fun `自由组合不修改结构`() {
        val source = NotificationStyle(mode = NotificationMode.ISLAND)
        assertEquals(source, IslandFormTemplates.apply(IslandFormId.Custom, source))
    }

    @Test
    fun `形态推断覆盖四种结构与自由组合`() {
        assertEquals(IslandFormId.Info, IslandFormTemplates.detect(IslandFormTemplates.initialStyle(IslandFormId.Info)))
        assertEquals(IslandFormId.Action, IslandFormTemplates.detect(IslandFormTemplates.initialStyle(IslandFormId.Action)))
        assertEquals(
            IslandFormId.HintAction,
            IslandFormTemplates.detect(IslandFormTemplates.initialStyle(IslandFormId.HintAction)),
        )
        assertEquals(
            IslandFormId.Progress,
            IslandFormTemplates.detect(IslandFormTemplates.initialStyle(IslandFormId.Progress)),
        )
        assertEquals(
            IslandFormId.Custom,
            IslandFormTemplates.detect(NotificationStyle(mode = NotificationMode.STANDARD)),
        )
    }

    @Test
    fun `纯信息与进度形态不开放按钮槽位`() {
        assertFalse(IslandFormId.Info.supportsActions())
        assertFalse(IslandFormId.Progress.supportsActions())
        assertTrue(IslandFormId.Action.supportsActions())
        assertTrue(IslandFormId.HintAction.supportsActions())
    }

    @Test
    fun `每种形态都有示例试发参数`() {
        IslandFormId.entries.forEach { form ->
            val payload = NotificationTestPayload.forForm(form)
            assertEquals(NotificationKind.REMINDER, payload.kind)
            if (form == IslandFormId.Progress) {
                assertTrue(payload.progressEnabled)
            }
        }
    }
}
