package hunoia.luno.config.model.notification

import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 预设按钮槽位解析：来源 / 排序 / 显隐 / 去重 / 覆盖（不碰模板渲染）。 */
class NotificationActionResolutionTest {
    private fun caller(key: String) = NotificationActionSpec(
        key = key,
        title = key,
        target = NotificationActionTarget.Broadcast("intent://$key"),
    )

    private val callerActions = listOf(caller("done"), caller("snooze"))

    @Test
    fun `默认槽位按调用方顺序且都不实底`() {
        val resolved = NotificationActionStyle().resolveActions(callerActions)
        assertEquals(listOf("done", "snooze"), resolved.map { it.action.key })
        assertEquals(
            listOf(NotificationActionButtonStyle.PLAIN, NotificationActionButtonStyle.PLAIN),
            resolved.map { it.buttonStyle },
        )
        // 槽位默认不强制收起，交回动作语义。
        assertEquals(listOf(null, null), resolved.map { it.collapseOnClick })
    }

    @Test
    fun `隐藏槽位让后面的槽位上移`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST, visible = false),
                NotificationActionSlot(source = NotificationActionSource.CALLER_SECOND),
            ),
        )
        assertEquals(listOf("snooze"), style.resolveActions(callerActions).map { it.action.key })
    }

    @Test
    fun `交换来源就是排序`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(
                    source = NotificationActionSource.CALLER_SECOND,
                    buttonStyle = NotificationActionButtonStyle.FILLED_SYSTEM,
                ),
                NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST),
            ),
        )
        val resolved = style.resolveActions(callerActions)
        assertEquals(listOf("snooze", "done"), resolved.map { it.action.key })
        assertEquals(NotificationActionButtonStyle.FILLED_SYSTEM, resolved.first().buttonStyle)
    }

    @Test
    fun `预设动作可以顶替调用方按钮`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(source = NotificationActionSource.PRESET_FIRST),
                NotificationActionSlot(source = NotificationActionSource.PRESET_SECOND),
            ),
            presetActions = listOf(
                PresetAction(title = "关掉"),
                PresetAction(title = "收起", kind = PresetActionKind.COLLAPSE),
            ),
        )
        val resolved = style.resolveActions(callerActions)
        assertEquals(listOf("关掉", "收起"), resolved.map { it.action.title })
        assertEquals(NotificationActionTarget.Dismiss, resolved[0].action.target)
        assertEquals(NotificationActionTarget.Collapse, resolved[1].action.target)
        // 「收起岛」靠 SystemUI 收尾：动作自身必须是「点击后收起」。
        assertEquals(true, resolved[1].action.collapseOnClick)
    }

    @Test
    fun `来源缺失时跳过该槽位`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(source = NotificationActionSource.CALLER_SECOND),
                NotificationActionSlot(source = NotificationActionSource.PRESET_FIRST),
            ),
        )
        assertEquals(0, style.resolveActions(listOf(caller("only"))).size)
    }

    @Test
    fun `同来源不会重复出现`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST),
                NotificationActionSlot(source = NotificationActionSource.CALLER_FIRST),
            ),
        )
        assertEquals(1, style.resolveActions(callerActions).size)
    }

    @Test
    fun `槽位覆盖图标与文案模板且未设置时跟随动作`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(
                    source = NotificationActionSource.CALLER_FIRST,
                    iconPath = "/tmp/a.png",
                    titleTemplate = "{name}",
                ),
                NotificationActionSlot(source = NotificationActionSource.CALLER_SECOND),
            ),
        )
        val resolved = style.resolveActions(callerActions)
        assertEquals("/tmp/a.png", resolved[0].iconPath)
        assertEquals("{name}", resolved[0].titleTemplate)
        assertNull(resolved[1].iconPath)
    }

    @Test
    fun `槽位收起三态原样透传`() {
        val style = NotificationActionStyle(
            slots = listOf(
                NotificationActionSlot(
                    source = NotificationActionSource.CALLER_FIRST,
                    collapseOnClick = false,
                ),
            ),
        )
        assertEquals(false, style.resolveActions(callerActions).first().collapseOnClick)
    }

    @Test
    fun `预设动作图标作为来源图标`() {
        val style = NotificationActionStyle(
            slots = listOf(NotificationActionSlot(source = NotificationActionSource.PRESET_FIRST)),
            presetActions = listOf(PresetAction(title = "执行", iconPath = "/tmp/p.png")),
        )
        assertEquals("/tmp/p.png", style.resolveActions(emptyList()).first().iconPath)
    }

    @Test
    fun `按钮配置可以序列化往返`() {
        val style = NotificationStyle(
            actions = NotificationActionStyle(
                slots = listOf(
                    NotificationActionSlot(
                        source = NotificationActionSource.PRESET_FIRST,
                        buttonStyle = NotificationActionButtonStyle.FILLED_CUSTOM,
                        backgroundColor = 0xFF123456.toInt(),
                        textColor = 0xFFFFFFFF.toInt(),
                        titleTemplate = "{name}",
                        collapseOnClick = false,
                    ),
                    NotificationActionSlot(
                        source = NotificationActionSource.CALLER_SECOND,
                        visible = false,
                    ),
                ),
                presetActions = listOf(
                    PresetAction(
                        title = "收起",
                        kind = PresetActionKind.COLLAPSE,
                        iconPath = "/tmp/p.png",
                    ),
                ),
            ),
        )
        val restored = JsonSerializer.decodeFromString<NotificationStyle>(
            JsonSerializer.encodeToString(style),
        )
        assertEquals(style, restored)
    }

    @Test
    fun `旧配置缺槽位字段时落默认槽位`() {
        val restored = JsonSerializer.decodeFromString<NotificationActionStyle>(
            """{"defaultCollapseOnClick":false}""",
        )
        assertEquals(NotificationActionStyle.DEFAULT_SLOTS, restored.slots)
        assertEquals(false, restored.defaultCollapseOnClick)
        assertEquals(emptyList<PresetAction>(), restored.presetActions)
    }
}
