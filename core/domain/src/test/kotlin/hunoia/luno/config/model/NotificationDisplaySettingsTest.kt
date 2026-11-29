package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 通用通知设置：按类型覆盖优先、缺省继承全局（`NotificationKind` 加类型时回归这里）。 */
class NotificationDisplaySettingsTest {
    @Test
    fun `缺省全局标准且无覆盖`() {
        val settings = NotificationDisplaySettings()
        assertEquals(NotificationMode.STANDARD, settings.global.mode)
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.HABIT).mode)
        assertEquals(NotificationMode.STANDARD, settings.styleFor(NotificationKind.TREND).mode)
    }

    @Test
    fun `覆盖优先于全局`() {
        val settings =
            NotificationDisplaySettings(
                global = NotificationStyle(mode = NotificationMode.LIVE),
                overrides = mapOf(NotificationKind.BACKUP to NotificationStyleOverride(mode = NotificationMode.ISLAND)),
            )
        assertEquals(NotificationMode.LIVE, settings.styleFor(NotificationKind.HABIT).mode)
        assertEquals(NotificationMode.ISLAND, settings.styleFor(NotificationKind.BACKUP).mode)
    }

    @Test
    fun `每个类型都能独立取到模式`() {
        for (kind in NotificationKind.entries) {
            val settings =
                NotificationDisplaySettings(
                    overrides = mapOf(kind to NotificationStyleOverride(mode = NotificationMode.ISLAND)),
                )
            assertEquals(NotificationMode.ISLAND, settings.styleFor(kind).mode)
        }
    }

    @Test
    fun `只覆盖模式时其余字段继承全局`() {
        val settings =
            NotificationDisplaySettings(
                global = NotificationStyle(
                    island = NotificationIslandStyle(autoExpand = true, timeoutSeconds = 300),
                    titleTemplate = "{value}",
                    capsuleMaxChars = 12,
                    icon = "copy",
                    iconPath = "/tmp/global.png",
                ),
                overrides = mapOf(NotificationKind.TODO to NotificationStyleOverride(mode = NotificationMode.ISLAND)),
            )
        val todo = settings.styleFor(NotificationKind.TODO)
        assertEquals(NotificationMode.ISLAND, todo.mode)
        assertTrue(todo.island.autoExpand)
        assertEquals(300, todo.island.timeoutSeconds)
        assertEquals("{value}", todo.titleTemplate)
        assertEquals(12, todo.capsuleMaxChars)
        assertEquals("copy", todo.icon)
        assertEquals("/tmp/global.png", todo.iconPath)
    }

    @Test
    fun `覆盖的岛与通道是整块替换`() {
        val settings =
            NotificationDisplaySettings(
                global = NotificationStyle(
                    island = NotificationIslandStyle(autoExpand = true, outerGlow = true),
                ),
                overrides = mapOf(
                    NotificationKind.HABIT to NotificationStyleOverride(
                        island = NotificationIslandStyle(dragShare = true),
                        channel = NotificationChannelStyle(sound = false),
                    ),
                ),
            )
        val habit = settings.styleFor(NotificationKind.HABIT)
        assertFalse(habit.island.autoExpand)
        assertFalse(habit.island.outerGlow)
        assertTrue(habit.island.dragShare)
        assertEquals(false, habit.channel.sound)
        // 全局不受影响。
        assertTrue(settings.global.island.autoExpand)
    }

    @Test
    fun `空串图标 = 显式用默认图标，null = 继承`() {
        val base = NotificationStyle(icon = "copy", iconPath = "/tmp/a.png")
        val cleared =
            NotificationDisplaySettings(
                global = base,
                overrides = mapOf(
                    NotificationKind.TREND to NotificationStyleOverride(icon = "", iconPath = null),
                ),
            ).styleFor(NotificationKind.TREND)
        assertEquals("", cleared.icon)
        assertNull(cleared.iconPath)

        val inherited =
            NotificationDisplaySettings(
                global = base,
                overrides = mapOf(NotificationKind.TREND to NotificationStyleOverride(mode = NotificationMode.LIVE)),
            ).styleFor(NotificationKind.TREND)
        assertEquals("copy", inherited.icon)
        assertEquals("/tmp/a.png", inherited.iconPath)
    }

    @Test
    fun `通道重要级缺省按类型：提醒类高、一次性事件普通`() {
        val settings = NotificationDisplaySettings()
        assertEquals(NotificationChannelImportance.HIGH, settings.importanceFor(NotificationKind.HABIT))
        assertEquals(NotificationChannelImportance.HIGH, settings.importanceFor(NotificationKind.TODO))
        assertEquals(NotificationChannelImportance.HIGH, settings.importanceFor(NotificationKind.RECOGNITION))
        assertEquals(NotificationChannelImportance.DEFAULT, settings.importanceFor(NotificationKind.BACKUP))
        assertEquals(NotificationChannelImportance.DEFAULT, settings.importanceFor(NotificationKind.TREND))
        assertEquals(NotificationChannelImportance.DEFAULT, settings.importanceFor(NotificationKind.INCIDENT))
    }

    @Test
    fun `显式重要级覆盖类型默认`() {
        val settings =
            NotificationDisplaySettings(
                global = NotificationStyle(
                    channel = NotificationChannelStyle(importance = NotificationChannelImportance.LOW),
                ),
            )
        assertEquals(NotificationChannelImportance.LOW, settings.importanceFor(NotificationKind.HABIT))
    }

    @Test
    fun `岛默认值：不展开、停留 5 秒、保留通知栏、不带外发光与拖拽`() {
        val island = NotificationDisplaySettings().global.island
        assertEquals(false, island.autoExpand)
        assertEquals(NotificationIslandStyle.DEFAULT_EXPAND_SECONDS, island.expandSeconds)
        assertEquals(true, island.keepShadeNotification)
        assertEquals(false, island.outerGlow)
        assertEquals(false, island.dragShare)
        assertEquals(0, island.timeoutSeconds)
    }

    @Test
    fun `停留档位都落在可选区间内`() {
        // 面板只提供 3 / 5 / 10，默认值必须在档位里，否则列表选不中。
        assertTrue(NotificationIslandStyle.EXPAND_SECONDS_OPTIONS.contains(NotificationIslandStyle.DEFAULT_EXPAND_SECONDS))
        assertTrue(NotificationIslandStyle.DISCONNECT_MS_OPTIONS.contains(NotificationIslandStyle.DEFAULT_DISCONNECT_MS))
        assertTrue(NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.contains(NotificationStyle.DEFAULT_CAPSULE_MAX_CHARS))
        assertTrue(
            NotificationDisplaySettings.PROGRESS_DISMISS_SECONDS_OPTIONS
                .contains(NotificationDisplaySettings.DEFAULT_PROGRESS_DISMISS_SECONDS),
        )
    }

    @Test
    fun `用到岛时才需要鉴权预热`() {
        assertFalse(NotificationDisplaySettings().usesIsland())
        assertTrue(
            NotificationDisplaySettings(global = NotificationStyle(mode = NotificationMode.ISLAND)).usesIsland(),
        )
        assertTrue(
            NotificationDisplaySettings(
                overrides = mapOf(NotificationKind.TODO to NotificationStyleOverride(mode = NotificationMode.ISLAND)),
            ).usesIsland(),
        )
    }
}
