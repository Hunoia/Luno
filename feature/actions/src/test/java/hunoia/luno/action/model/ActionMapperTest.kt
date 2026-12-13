package hunoia.luno.action.model.actions

import hunoia.luno.action.model.Action
import hunoia.luno.action.model.RecentsPickerLayout
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.core.domain.QueryParam
import hunoia.luno.core.domain.StoredAction
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ActionMapperTest {

    @Test
    fun `app launch maps intent overrides`() {
        val action = ActionMapper.fromStored(
            StoredAction(
                "app.launch",
                buildJsonObject {
                    put("packageName", JsonPrimitive("com.example"))
                    put("className", JsonPrimitive("com.example.Main"))
                    put("intentAction", JsonPrimitive("android.intent.action.VIEW"))
                    put("data", JsonPrimitive("example://open"))
                    put("userId", JsonPrimitive("999"))
                    put(
                        "extras",
                        buildJsonObject {
                            put("id", JsonPrimitive("42"))
                            put("", JsonPrimitive("ignored"))
                        },
                    )
                },
            ),
        ) as Action.LaunchApp

        assertEquals("com.example", action.packageName)
        assertEquals("com.example.Main", action.className)
        assertEquals("android.intent.action.VIEW", action.intentAction)
        assertEquals("example://open", action.data)
        assertEquals(mapOf("id" to "42"), action.extras)
        assertEquals(999, action.userId)
    }

    @Test
    fun `app launch without overrides stays on defaults`() {
        val action = ActionMapper.fromStored(
            StoredAction("app.launch", buildJsonObject { put("packageName", JsonPrimitive("com.example")) }),
        ) as Action.LaunchApp

        assertEquals("", action.intentAction)
        assertEquals("", action.data)
        assertTrue(action.extras.isEmpty())
        assertFalse(action.miniWindow)
    }

    @Test
    fun `open url reads key value map and mini window`() {
        val action = ActionMapper.fromStored(
            StoredAction(
                "intent.openUrl",
                buildJsonObject {
                    put("url", JsonPrimitive("https://example.com"))
                    put("miniWindow", JsonPrimitive(true))
                    put(
                        "queryParameters",
                        buildJsonObject {
                            put("q", JsonPrimitive("luno"))
                            put("", JsonPrimitive("ignored"))
                        },
                    )
                },
            ),
        ) as Action.OpenUrl

        assertTrue(action.miniWindow)
        assertEquals(listOf(QueryParam("q", "luno")), action.queryParameters)
    }

    @Test
    fun `shell custom maps copy output`() {
        val action = ActionMapper.fromStored(
            StoredAction(
                "shell.custom",
                buildJsonObject {
                    put("command", JsonPrimitive("id"))
                    put("copyOutput", JsonPrimitive(true))
                },
            ),
        ) as Action.CustomCommand

        assertEquals("id", action.command)
        assertTrue(action.copyOutput)
        assertFalse(action.showToast)
        assertFalse(action.insertOutput)
    }

    @Test
    fun `shell custom maps insert output`() {
        val action = ActionMapper.fromStored(
            StoredAction.of(
                "shell.custom",
                "command" to "id",
                "insertOutput" to "true",
            ),
        ) as Action.CustomCommand

        assertTrue(action.insertOutput)
    }

    @Test
    fun `recents picker maps layout param with default`() {
        val horizontal = ActionMapper.fromStored(
            StoredAction(
                "internal.recentsPicker",
                buildJsonObject {
                    put("layout", JsonPrimitive("HORIZONTAL"))
                    put("sensitivityPercent", JsonPrimitive("250"))
                    put("iconSizeDp", JsonPrimitive("84"))
                },
            ),
        ) as Action.RecentsPicker
        assertEquals(RecentsPickerLayout.HORIZONTAL, horizontal.layout)
        assertEquals(250, horizontal.blankScrollSensitivityPercent)
        assertEquals(84, horizontal.iconSizeDp)

        // 未写 layout 落默认竖向，参数落 null（默认值由实现侧决定）。
        val fallback = ActionMapper.fromStored(
            StoredAction("internal.recentsPicker", JsonObject(emptyMap())),
        ) as Action.RecentsPicker
        assertEquals(RecentsPickerLayout.VERTICAL, fallback.layout)
        assertEquals(null, fallback.blankScrollSensitivityPercent)
        assertEquals(null, fallback.iconSizeDp)

        try {
            ActionMapper.fromStored(
                StoredAction(
                    "internal.recentsPicker",
                    buildJsonObject { put("layout", JsonPrimitive("NOPE")) },
                ),
            )
            fail("脏 layout 应抛 InvalidActionParameterException")
        } catch (expected: InvalidActionParameterException) {
            assertEquals("layout", expected.key)
        }
    }

    @Test
    fun `recents picker reads layout from action and feel from global config`() {
        val horizontal = StoredAction(
            "internal.recentsPicker",
            buildJsonObject {
                put("layout", JsonPrimitive("HORIZONTAL"))
                // 旧动作里的手感参数按约定忽略，运行时只认全局设置。
                put("sensitivityPercent", JsonPrimitive("250"))
                put("iconSizeDp", JsonPrimitive("84"))
            },
        )
        val config = horizontal.recentsPickerConfigOrDefault(
            sensitivityPercent = 180,
            iconSizeDp = 72,
        )
        assertEquals(RecentsPickerLayout.HORIZONTAL, config.layout)
        assertEquals(180, config.blankScrollSensitivityPercent)
        assertEquals(72, config.iconSizeDp)

        // 未写参数落默认布局，手感仍来自全局值。
        val default = StoredAction("internal.recentsPicker", JsonObject(emptyMap()))
        val defaultConfig = default.recentsPickerConfigOrDefault(
            sensitivityPercent = 130,
            iconSizeDp = 64,
        )
        assertEquals(RecentsPickerLayout.VERTICAL, defaultConfig.layout)
        assertEquals(130, defaultConfig.blankScrollSensitivityPercent)
        assertEquals(64, defaultConfig.iconSizeDp)

        // 非本动作类型读不到布局，也落默认。
        val other = StoredAction("internal.volumeScrub", JsonObject(emptyMap()))
        assertEquals(
            RecentsPickerLayout.VERTICAL,
            other.recentsPickerConfigOrDefault().layout,
        )
    }

    @Test
    fun `input text maps the text parameter`() {
        val action = ActionMapper.fromStored(
            StoredAction.of(Action.InputText.TYPE_ID, "text" to "123456"),
        ) as Action.InputText

        assertEquals("123456", action.text)
        // 缺省来源 = 固定文本：识别规则的捕获值动作不带 source。
        assertEquals(hunoia.luno.core.domain.InputTextSource.TEXT, action.source)
    }

    @Test
    fun `input text maps the dynamic source`() {
        val action = ActionMapper.fromStored(
            StoredAction.of(
                Action.InputText.TYPE_ID,
                "source" to hunoia.luno.core.domain.InputTextSource.CLIPBOARD.id,
            ),
        ) as Action.InputText

        assertEquals(hunoia.luno.core.domain.InputTextSource.CLIPBOARD, action.source)
        assertEquals("", action.text)
    }

    @Test
    fun `input text falls back to fixed text on unknown source`() {
        val action = ActionMapper.fromStored(
            StoredAction.of(Action.InputText.TYPE_ID, "source" to "nope"),
        ) as Action.InputText

        assertEquals(hunoia.luno.core.domain.InputTextSource.TEXT, action.source)
    }

    @Test
    fun `extras object with non primitive value falls back to empty string`() {
        val action = ActionMapper.fromStored(
            StoredAction(
                "app.launch",
                JsonObject(
                    mapOf(
                        "packageName" to JsonPrimitive("com.example"),
                        "extras" to buildJsonObject { put("nested", buildJsonObject { }) },
                    ),
                ),
            ),
        ) as Action.LaunchApp

        assertEquals(mapOf("nested" to ""), action.extras)
    }
}
