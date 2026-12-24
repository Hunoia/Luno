package hunoia.luno.runtime.recognition

import hunoia.luno.config.model.recognition.LinkMatchType
import hunoia.luno.config.model.recognition.LinkMissMode
import hunoia.luno.config.model.recognition.RecognitionBuiltin
import hunoia.luno.config.model.recognition.RecognitionDefaults
import hunoia.luno.config.model.recognition.RecognitionDisplay
import hunoia.luno.config.model.recognition.RecognitionMatch
import hunoia.luno.config.model.recognition.RecognitionNotifySpec
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.recognition.RecognitionRule
import hunoia.luno.config.model.recognition.RecognitionSettings
import hunoia.luno.config.model.recognition.RecognitionSource
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 识别器门禁：**输入 → 规则 → 输出**的唯一判定路径。
 *
 * 钉死的是「谁都不许自己判规则」：规则顺序、来源过滤、链接提取、输出透传、
 * 敏感判定、动作参数替换。消费者（胶囊 / 识屏工具条 / 外部入口）只消费这些结论。
 */
class RecognizerTest {

    private fun textRule(
        id: String = "r-text",
        pattern: String,
        sources: Set<RecognitionSource> = RecognitionSource.Default,
        output: RecognitionOutput = RecognitionOutput.Builtin(RecognitionBuiltin.Copy),
        enabled: Boolean = true,
    ) = RecognitionRule(
        id = id,
        name = id,
        enabled = enabled,
        sources = sources,
        match = RecognitionMatch.Text(pattern),
        output = output,
    )

    private fun linkRule(
        id: String = "r-link",
        pattern: String,
        matchType: LinkMatchType = LinkMatchType.CONTAINS,
        sources: Set<RecognitionSource> = RecognitionSource.Default,
        output: RecognitionOutput = RecognitionOutput.Builtin(RecognitionBuiltin.OpenLink),
        template: String = "",
        excludes: List<String> = emptyList(),
        missAction: LinkMissMode? = null,
        enabled: Boolean = true,
    ) = RecognitionRule(
        id = id,
        name = id,
        enabled = enabled,
        sources = sources,
        match = RecognitionMatch.Link(
            matchType = matchType,
            pattern = pattern,
            template = template,
            excludes = excludes,
            missAction = missAction,
        ),
        output = output,
    )

    private fun compiled(vararg rules: RecognitionRule) = Recognizer.compile(RecognitionSettings(rules = rules.toList()))

    // ---- 基本形态 ----

    @Test
    fun `text rule takes the first capture group`() {
        val items = compiled(textRule(pattern = "验证码\\s*(\\d{6})"))
            .match(RecognitionInput(RecognitionSource.Clipboard, "验证码 123456"))

        assertEquals(1, items.size)
        assertEquals("123456", items.single().value)
        assertTrue(items.single().urls.isEmpty())
    }

    @Test
    fun `text rule keeps every capture group while value stays group one`() {
        val items = compiled(
            textRule(
                pattern = "(?is)(?:取件码|取货码|提货码|取餐码|取件号)\\D{0,15}" +
                    "([0-9A-Za-z][0-9A-Za-z-]{2,15}).*?([0-9A-Z]+)号柜",
            ),
        ).match(
            RecognitionInput(
                RecognitionSource.Clipboard,
                "【丰巢】凭取件码98911448至江湾绿苑大门口内超市东侧丰巢柜2号柜取件。",
            ),
        )

        assertEquals(1, items.size)
        assertEquals("98911448", items.single().value)
        assertEquals(listOf("98911448", "2"), items.single().groups)
    }

    @Test
    fun `text rule without groups leaves the group list empty`() {
        val items = compiled(textRule(pattern = "验证码\\s*\\d{6}"))
            .match(RecognitionInput(RecognitionSource.Clipboard, "验证码 123456"))

        assertEquals(1, items.size)
        assertEquals("验证码 123456", items.single().value)
        assertTrue(items.single().groups.isEmpty())
    }

    @Test
    fun `empty first group still skips the hit`() {
        // 第 1 组是主值；它为空时不能拿第 2 组顶替，否则规则语义会悄悄漂移。
        val items = compiled(textRule(pattern = "验证码\\s*(\\d+)?\\s*(备用)?"))
            .match(RecognitionInput(RecognitionSource.Clipboard, "验证码 备用"))

        assertTrue(items.isEmpty())
    }

    @Test
    fun `text rule without a group takes the whole match`() {
        val items = compiled(textRule(pattern = "订单\\d{6}"))
            .match(RecognitionInput(RecognitionSource.Clipboard, "您的订单123456已发货"))

        assertEquals("订单123456", items.single().value)
    }

    @Test
    fun `link rule yields urls and value`() {
        val items = compiled(linkRule(pattern = "b23.tv"))
            .match(RecognitionInput(RecognitionSource.Clipboard, "看这个 https://b23.tv/abc 好玩"))

        assertEquals(listOf("https://b23.tv/abc"), items.single().urls)
        assertEquals("https://b23.tv/abc", items.single().value)
    }

    @Test
    fun `empty link pattern matches any dispatchable link`() {
        val items = compiled(linkRule(pattern = ""))
            .match(RecognitionInput(RecognitionSource.Clipboard, "https://example.com/x"))

        assertEquals(1, items.size)
    }

    @Test
    fun `multiple links collapse into a single item with all urls`() {
        val items = compiled(linkRule(pattern = "example.com"))
            .match(
                RecognitionInput(
                    RecognitionSource.Clipboard,
                    "https://example.com/a 和 https://example.com/b",
                ),
            )

        assertEquals(1, items.size)
        assertEquals(2, items.single().urls.size)
        assertEquals("https://example.com/a", items.single().value)
    }

    // ---- 顺序与会话 ----

    @Test
    fun `rules run in table order`() {
        val items = compiled(
            textRule(id = "first", pattern = "(\\d{4})"),
            textRule(id = "second", pattern = "(\\d{4})"),
        ).match(RecognitionInput(RecognitionSource.Clipboard, "code 5678"))

        assertEquals(listOf("first", "second"), items.map { it.ruleId })
    }

    @Test
    fun `text rule hit consumes the url so the link rule does not repeat it`() {
        val url = "https://b23.tv/abc"
        val items = compiled(
            textRule(id = "grab", pattern = "(https://b23\\.tv/\\S+)"),
            linkRule(pattern = "b23.tv"),
        ).match(RecognitionInput(RecognitionSource.Clipboard, "看看 $url"))

        assertEquals(listOf("grab"), items.map { it.ruleId })
    }

    @Test
    fun `sources gate the rule`() {
        val rule = textRule(pattern = "(\\d{6})", sources = setOf(RecognitionSource.Notification))
        val recognizer = compiled(rule)

        assertTrue(
            recognizer.match(RecognitionInput(RecognitionSource.Clipboard, "123456")).isEmpty(),
        )
        assertEquals(
            1,
            recognizer.match(RecognitionInput(RecognitionSource.Notification, "123456")).size,
        )
    }

    @Test
    fun `disabled rules and invalid regex are skipped without throwing`() {
        val recognizer = compiled(
            textRule(id = "off", pattern = "(\\d+)", enabled = false),
            textRule(id = "bad", pattern = "([unclosed"),
            textRule(id = "ok", pattern = "(\\d+)"),
        )
        val items = recognizer.match(RecognitionInput(RecognitionSource.Clipboard, "42"))

        assertEquals(listOf("ok"), items.map { it.ruleId })
    }

    @Test
    fun `empty rule table recognizes nothing`() {
        // 没有总开关：规则全删 = 什么都不识别（少一个状态，语义唯一）。
        val recognizer = Recognizer.compile(RecognitionSettings(rules = emptyList()))
        assertTrue(recognizer.isEmpty)
        assertTrue(
            recognizer.match(RecognitionInput(RecognitionSource.Clipboard, "验证码 123456")).isEmpty(),
        )
    }

    // ---- 链接语义 ----

    @Test
    fun `domain match rejects lookalike suffix domains`() {
        val rule = linkRule(pattern = "bilibili.com", matchType = LinkMatchType.DOMAIN)
        assertEquals(
            1,
            compiled(rule).match(
                RecognitionInput(RecognitionSource.Clipboard, "https://www.bilibili.com/x"),
            ).size,
        )
        assertTrue(
            compiled(rule).match(
                RecognitionInput(RecognitionSource.Clipboard, "https://bilibili.com.evil.com/x"),
            ).isEmpty(),
        )
    }

    @Test
    fun `excludes skip the rule`() {
        val rule = linkRule(pattern = "example.com", excludes = listOf("/img/"))
        assertTrue(
            compiled(rule).match(
                RecognitionInput(RecognitionSource.Clipboard, "https://example.com/img/1"),
            ).isEmpty(),
        )
    }

    @Test
    fun `template rewrites the value used for dispatch`() {
        val items = compiled(linkRule(pattern = "b23.tv", template = "app://open?u={url_enc}"))
            .match(RecognitionInput(RecognitionSource.Clipboard, "https://b23.tv/abc"))

        assertTrue(items.single().value.startsWith("app://open?u="))
        // 原链接仍在 urls 里：分发 / 选择页需要真实地址。
        assertEquals(listOf("https://b23.tv/abc"), items.single().urls)
    }

    @Test
    fun `bare domains are allowed for scene and screen pick but not clipboard`() {
        val rule = linkRule(pattern = "")
        val text = "看 github.com/Hunoia/Luno"
        assertTrue(
            compiled(rule).match(RecognitionInput(RecognitionSource.Clipboard, text)).isEmpty(),
        )
        assertEquals(
            1,
            compiled(rule).match(RecognitionInput(RecognitionSource.Scene, text)).size,
        )
        assertEquals(
            1,
            compiled(rule).match(RecognitionInput(RecognitionSource.ScreenPick, text)).size,
        )
    }

    // ---- 输出 ----

    @Test
    fun `action output is passed through untouched`() {
        val action = StoredAction.of("app.launch", "packageName" to "com.example")
        val items = compiled(
            textRule(pattern = "(\\d{6})", output = RecognitionOutput.Action(action)),
        ).match(RecognitionInput(RecognitionSource.Clipboard, "123456"))

        assertEquals(action, items.single().action)
        assertNull(items.single().builtin)
    }

    @Test
    fun `fillRecognition substitutes the captured value into params`() {
        val action = StoredAction.of(
            "intent.openUrl",
            "url" to "https://example.com/code?c=%q&h={host}",
        )
        val item = RecognizedItem(
            ruleId = "r",
            ruleName = "r",
            value = "123456",
            urls = listOf("https://example.com/x"),
            output = RecognitionOutput.Action(action),
        )

        val filled = action.fillRecognition(item)
        val url = filled.params["url"]!!.jsonPrimitive.content
        assertEquals("https://example.com/code?c=123456&h=example.com", url)
    }

    @Test
    fun `encoded placeholder is url encoded`() {
        val action = StoredAction.of("intent.shareText", "text" to "%s")
        val item = RecognizedItem(
            ruleId = "r",
            ruleName = "r",
            value = "a b&c",
            urls = emptyList(),
            output = RecognitionOutput.Action(action),
        )

        assertEquals("a+b%26c", action.fillRecognition(item).params["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun `captured value containing placeholders is not substituted twice`() {
        val action = StoredAction.of("intent.shareText", "text" to "{value}|{rule}|{2}")
        val item = RecognizedItem(
            ruleId = "r",
            ruleName = "取件码",
            value = "含{rule}和{2}",
            urls = emptyList(),
            output = RecognitionOutput.Action(action),
            groups = listOf("含{rule}和{2}", "第二组"),
        )

        assertEquals(
            "含{rule}和{2}|取件码|第二组",
            action.fillRecognition(item).params["text"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun `rule placeholder prefers rule name and falls back to id`() {
        val action = StoredAction.of("intent.shareText", "text" to "{rule}")
        val named = RecognizedItem("r1", "取件码", "x", emptyList(), RecognitionOutput.Action(action))
        val unnamed = RecognizedItem("r1", "", "x", emptyList(), RecognitionOutput.Action(action))

        assertEquals("取件码", action.fillRecognition(named).params["text"]!!.jsonPrimitive.content)
        assertEquals("r1", action.fillRecognition(unnamed).params["text"]!!.jsonPrimitive.content)
    }

    @Test
    fun `builtin output kinds survive projection`() {
        val recognizer = compiled(
            textRule(
                id = "copy",
                pattern = "(\\d+)",
                output = RecognitionOutput.Builtin(RecognitionBuiltin.Copy),
            ),
            linkRule(id = "open", pattern = "example.com"),
        )
        val items = recognizer.match(
            RecognitionInput(RecognitionSource.Clipboard, "42 https://example.com/x"),
        )

        assertEquals(RecognitionBuiltin.Copy, items.first { it.ruleId == "copy" }.builtin)
        assertEquals(RecognitionBuiltin.OpenLink, items.first { it.ruleId == "open" }.builtin)
    }

    // ---- 默认规则 ----

    @Test
    fun `default rules recognize codes and links out of the box`() {
        val recognizer = Recognizer.compile(RecognitionSettings())

        val code = recognizer.match(RecognitionInput(RecognitionSource.Clipboard, "验证码 654321"))
        assertEquals(RecognitionDefaults.CodeRuleIdZh, code.single().ruleId)

        val link = recognizer.match(
            RecognitionInput(RecognitionSource.Clipboard, "https://example.com/a"),
        )
        assertEquals(RecognitionDefaults.LinkRuleId, link.single().ruleId)
    }

    @Test
    fun `default sources are narrowed per match kind`() {
        // 文本规则不含外部 Intent（那里只有链接）；链接规则不含通知（点了走系统自己那套）。
        assertFalse(RecognitionSource.ExternalIntent in RecognitionSource.TextDefault)
        assertFalse(RecognitionSource.Notification in RecognitionSource.LinkDefault)
        assertTrue(RecognitionSource.Clipboard in RecognitionSource.TextDefault)
        assertTrue(RecognitionSource.Clipboard in RecognitionSource.LinkDefault)

        val recognizer = Recognizer.compile(RecognitionSettings())
        assertTrue(
            recognizer.match(RecognitionInput(RecognitionSource.ExternalIntent, "验证码 123456"))
                .isEmpty(),
        )
    }

    @Test
    fun `compilation is cached per rule table and invalidates on change`() {
        val settings = RecognitionSettings()
        val first = Recognizer.compile(settings)
        // 同一份规则表：复用同一个编译结果（识屏每次识别成形都会取一次）。
        assertTrue(first === Recognizer.compile(RecognitionSettings()))
        // 规则表一变：必须重新编译，否则改了规则不生效。
        val changed = Recognizer.compile(settings.copy(rules = settings.rules.take(1)))
        assertFalse(first === changed)
    }

    @Test
    fun `default table and presets share one definition`() {
        // 默认表 = 常用表前 N 条 + 链接规则：不允许出现两处各写一份正则而漂移。
        val defaults = RecognitionDefaults.rules
        val all = RecognitionDefaults.textPresets
        assertTrue(defaults.size == 3)
        defaults.filter { it.match is RecognitionMatch.Text }.forEach { rule ->
            assertEquals(
                all.first { it.id == rule.id }.match.pattern,
                rule.match.pattern,
            )
        }
        assertTrue(all.size >= 5)
        assertEquals(all.size, all.map { it.id }.distinct().size)
    }

    @Test
    fun `preset table catches the common chinese codes`() {
        // 常用规则必须真能抓到典型文本，否则「添加常用规则」就是个摆设。
        val recognizer = compiled(*RecognitionDefaults.textPresets.toTypedArray())
        fun hit(text: String): String? = recognizer
            .match(RecognitionInput(RecognitionSource.Clipboard, text))
            // 复制类输出有两种（Copy / CopyAndClear），预设一律走后者。
            .firstOrNull {
                it.builtin == RecognitionBuiltin.Copy ||
                    it.builtin == RecognitionBuiltin.CopyAndClear
            }
            ?.value

        assertEquals("123456", hit("【某某】验证码 123456，5 分钟内有效"))
        assertEquals("778899", hit("Your verification code is 778899"))
        assertEquals("8-1-2024", hit("取件码 8-1-2024，请到菜鸟驿站"))
        assertEquals("SF1234567890", hit("快递单号 SF1234567890 已发出"))
        assertEquals("2024011500123", hit("订单号：2024011500123"))
        // 尾号类规则已删除：需求是拿完整内容，只要后四位没有实际用处。
        assertEquals(null, hit("银行卡尾号 6688"))
        assertEquals(null, hit("您的临时密码为 Ab12Cd34"))
        // 纯粹的裸数字串不该被任何预设抓走（否则每条短信都会弹建议）。
        assertEquals(null, hit("今天 2024 年，气温 26 度，编号 1234"))
    }

    @Test
    fun `island presets produce notify output instead of copy`() {
        val recognizer = compiled(*RecognitionDefaults.islandPresets.toTypedArray())
        val items = recognizer.match(
            RecognitionInput(RecognitionSource.Clipboard, "验证码 654321，5 分钟内有效"),
        )
        assertEquals(1, items.size)
        assertTrue(items.single().output is RecognitionOutput.Notify)
        assertEquals("654321", items.single().value)
        // 通知输出恒为直执行：命中即发通知，不进结果胶囊（effectiveDisplay 单点口径）。
        assertEquals(RecognitionDisplay.Direct, items.single().display)
    }

    @Test
    fun `json round trip of rules keeps match sources and output`() {
        val rule = RecognitionRule(
            id = "r1",
            name = "取件码",
            sources = setOf(RecognitionSource.Clipboard, RecognitionSource.Notification),
            match = RecognitionMatch.Link(
                matchType = LinkMatchType.DOMAIN,
                pattern = "b23.tv",
                missAction = LinkMissMode.BROWSER,
            ),
            output = RecognitionOutput.Action(StoredAction.of("app.launch")),
        )
        val json = JsonSerializer.encodeToString(listOf(rule))
        val decoded = JsonSerializer.decodeFromString<List<RecognitionRule>>(json)

        assertEquals(listOf(rule), decoded)
    }

    @Test
    fun `notify rule json round trip keeps spec and preset reference`() {
        val rule = RecognitionRule(
            id = "r-notify",
            name = "取件码",
            sources = setOf(RecognitionSource.Clipboard),
            match = RecognitionMatch.Text("""\d{6}"""),
            output = RecognitionOutput.Notify(
                RecognitionNotifySpec(
                    title = "取件码",
                    text = "{value}",
                    presetId = "island-style",
                ),
            ),
            directPromptText = "已复制 {value}",
            directPromptIcon = "content_copy",
            directPromptIconPath = "/data/icon.png",
        )
        val json = JsonSerializer.encodeToString(listOf(rule))
        val decoded = JsonSerializer.decodeFromString<List<RecognitionRule>>(json)
        assertEquals(listOf(rule), decoded)
    }

    @Test
    fun `notify rule with null preset round trips as follow type`() {
        // presetId 缺省为 null：跟随识别提醒类型。空 spec 也必须能完整往返。
        val rule = RecognitionRule(
            id = "r-notify",
            name = "取件码",
            sources = setOf(RecognitionSource.Clipboard),
            match = RecognitionMatch.Text("""\d{6}"""),
            output = RecognitionOutput.Notify(RecognitionNotifySpec()),
        )
        val json = JsonSerializer.encodeToString(listOf(rule))
        val decoded = JsonSerializer.decodeFromString<List<RecognitionRule>>(json)
        assertEquals(listOf(rule), decoded)
        val spec = (decoded.single().output as RecognitionOutput.Notify).spec
        assertNull(spec.presetId)
    }

    @Test
    fun `legacy notify spec drops removed fields and mode`() {
        // 旧版 spec 带显示字段（autoExpand/expandedSeconds/timeoutSeconds/keepInShade）
        // 与 mode；前者早已删除，mode 已被 presetId 取代。ignoreUnknownKeys 应静默丢弃。
        val expected = RecognitionRule(
            id = "r-notify",
            name = "取件码",
            sources = setOf(RecognitionSource.Clipboard),
            match = RecognitionMatch.Text("""\d{6}"""),
            output = RecognitionOutput.Notify(
                RecognitionNotifySpec(
                    title = "取件码",
                    text = "{value}",
                    capsuleText = "取件码",
                    presetId = "legacy-style",
                ),
            ),
        )
        val root = Json.parseToJsonElement(JsonSerializer.encodeToString(listOf(expected))).jsonArray
        val item = (root[0] as JsonObject).toMutableMap()
        val output = (item.getValue("output") as JsonObject).toMutableMap()
        val spec = (output.getValue("spec") as JsonObject).toMutableMap()
        spec["autoExpand"] = JsonPrimitive(true)
        spec["expandedSeconds"] = JsonPrimitive(5)
        spec["timeoutSeconds"] = JsonPrimitive(0)
        spec["keepInShade"] = JsonPrimitive(true)
        spec["mode"] = JsonPrimitive("LIVE")
        output["spec"] = JsonObject(spec)
        item["output"] = JsonObject(output)
        val legacy = JsonArray(listOf(JsonObject(item))).toString()

        val decoded = JsonSerializer.decodeFromString<List<RecognitionRule>>(legacy)
        assertEquals(listOf(expected), decoded)
    }
}
