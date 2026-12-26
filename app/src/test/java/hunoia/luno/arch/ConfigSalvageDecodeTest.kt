package hunoia.luno.arch

import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.core.domain.JsonSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配置字段级容错解码门禁（architecture §11.2）。
 *
 * 整域解析失败时只丢弃真正解析失败的字段 / 列表元素 / Map 条目，兄弟字段保留；
 * 不做旧键别名 / 旧格式转换；无法恢复时仍抛异常交给 DataStore 整域回默认。
 */
class ConfigSalvageDecodeTest {

    @Test
    fun `valid json uses fast path`() {
        val json = JsonSerializer.encodeToString(AdvancedSettings(homeTab = HomeTab.Todos))
        val decoded = JsonSerializer.decodeWithSalvage<AdvancedSettings>(json)
        assertEquals(HomeTab.Todos, decoded.value.homeTab)
        assertTrue(decoded.droppedPaths.isEmpty())
        assertNull(decoded.sanitizedJson)
    }

    @Test
    fun `old island layout only drops layout fields and keeps siblings`() {
        val raw =
            """
            {
              "homeTab": "Todos",
              "hideLunoFromRecents": false,
              "notificationDisplay": {
                "presets": [
                  {
                    "id": "default",
                    "name": "自定义预设",
                    "style": {
                      "mode": "ISLAND",
                      "island": {
                        "autoExpand": true,
                        "layout": {
                          "left": "ICON_TEXT",
                          "right": "TEXT",
                          "titleSource": "CAPSULE",
                          "subtitleSource": "NONE",
                          "frontTitle": "x",
                          "highlightColor": true
                        }
                      },
                      "toastSeconds": 5
                    }
                  },
                  {
                    "id": "other",
                    "name": "其它预设",
                    "style": { "mode": "TOAST", "toastSeconds": 10 }
                  }
                ],
                "globalPresetId": "default",
                "kindPresetIds": { "PROMPT": "other" }
              }
            }
            """.trimIndent()

        val decoded = JsonSerializer.decodeWithSalvage<AdvancedSettings>(raw)
        val settings = decoded.value

        // 兄弟字段保留
        assertEquals(HomeTab.Todos, settings.homeTab)
        assertFalse(settings.hideLunoFromRecents)

        // 通知预设保留；只有旧形状的 layout.left / layout.right 被丢弃回默认
        assertEquals(2, settings.notificationDisplay.presets.size)
        val preset = settings.notificationDisplay.preset("default")!!
        assertEquals("自定义预设", preset.name)
        assertEquals(NotificationMode.ISLAND, preset.style.mode)
        assertEquals(5, preset.style.toastSeconds)
        assertTrue(preset.style.island.autoExpand)
        assertEquals(IslandLayoutSlot.ICON, preset.style.island.layout.left.slot)
        assertEquals(IslandLayoutSlot.TEXT, preset.style.island.layout.right.slot)
        assertTrue(preset.style.island.layout.highlightColor)
        assertEquals("其它预设", settings.notificationDisplay.preset("other")!!.name)
        assertEquals("other", settings.notificationDisplay.kindPresetIds[hunoia.luno.config.model.notification.NotificationKind.PROMPT])

        assertTrue(
            decoded.droppedPaths.contains("\$.notificationDisplay.presets[0].style.island.layout.left"),
        )
        assertTrue(
            decoded.droppedPaths.contains("\$.notificationDisplay.presets[0].style.island.layout.right"),
        )
        // 不做旧格式转换：旧 left=ICON_TEXT 不会被映射成新 slot
        assertNotNull(decoded.sanitizedJson)
    }

    @Test
    fun `invalid required preset field drops only that preset`() {
        val raw =
            """
            {
              "homeTab": "Settings",
              "notificationDisplay": {
                "presets": [
                  { "id": 123, "name": "坏预设" },
                  { "id": "ok", "name": "好预设", "style": { "mode": "STANDARD" } }
                ]
              }
            }
            """.trimIndent()

        val decoded = JsonSerializer.decodeWithSalvage<AdvancedSettings>(raw)
        assertEquals(HomeTab.Settings, decoded.value.homeTab)
        assertEquals(listOf("ok"), decoded.value.notificationDisplay.presets.map { it.id })
        assertTrue(
            decoded.droppedPaths.contains("\$.notificationDisplay.presets[0]"),
        )
    }

    @Test
    fun `wrong primitive field resets only that field`() {
        val raw =
            """
            {
              "homeTab": "Todos",
              "hideLunoFromRecents": "not-a-boolean",
              "listDividerVisible": false
            }
            """.trimIndent()

        val decoded = JsonSerializer.decodeWithSalvage<AdvancedSettings>(raw)
        assertEquals(HomeTab.Todos, decoded.value.homeTab)
        // 坏字段回默认值（默认 true），兄弟字段保留
        assertTrue(decoded.value.hideLunoFromRecents)
        assertFalse(decoded.value.listDividerVisible)
        assertEquals(listOf("\$.hideLunoFromRecents"), decoded.droppedPaths)
    }

    @Test
    fun `unrecoverable malformed json still throws for whole domain fallback`() {
        var failed = false
        try {
            JsonSerializer.decodeWithSalvage<AdvancedSettings>("not json")
        } catch (_: Exception) {
            failed = true
        }
        assertTrue("malformed JSON 必须抛出，交给 DataStore 整域回默认", failed)
    }
}
