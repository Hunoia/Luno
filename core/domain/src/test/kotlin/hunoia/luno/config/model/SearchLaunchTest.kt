package hunoia.luno.config.model

import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.domain.StoredAction
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 搜索引擎打开方式：单真相源 launch、模板填词与长按可复制链接。 */
class SearchLaunchTest {
    @Test
    fun `fillSearchQuery encodes and replaces every placeholder`() {
        assertEquals("a+b", "%s".fillSearchQuery("a b"))
        assertEquals("x?a+b&b=a+b", "x?%s&b=%s".fillSearchQuery("a b"))
    }

    @Test
    fun `fillSearchQuery supports raw q and encoded s`() {
        assertEquals("a b", "%q".fillSearchQuery("a b"))
        assertEquals("a+b", "%s".fillSearchQuery("a b"))
        assertEquals("raw=a b&enc=a+b", "raw=%q&enc=%s".fillSearchQuery("a b"))
    }

    @Test
    fun `copyUrl uses template for url and chooser launches`() {
        assertEquals("https://a/?q=a+b", SearchLaunch.Url("https://a/?q=%s").copyUrl("a b"))
        assertEquals("https://c/?q=a+b", SearchLaunch.Chooser("https://c/?q=%s").copyUrl("a b"))
    }

    @Test
    fun `copyUrl prefers copyTemplate then action url for action launches`() {
        val withCopy =
            SearchLaunch.Action(
                action = StoredAction.of("app.launch", "packageName" to "com.example"),
                copyTemplate = "https://copy/?q=%s",
            )
        assertEquals("https://copy/?q=a+b", withCopy.copyUrl("a b"))

        val withUrlParam =
            SearchLaunch.Action(
                action = StoredAction.of("intent.openUrl", "url" to "https://param/?q=%s"),
            )
        assertEquals("https://param/?q=a+b", withUrlParam.copyUrl("a b"))

        assertNull(SearchLaunch.Action(StoredAction.of("app.launch")).copyUrl("a b"))
    }

    @Test
    fun `share launch has no copy url`() {
        assertNull(SearchLaunch.Share("%q", "com.example").copyUrl("a b"))
    }

    @Test
    fun `SearchEngine serializes launch and drops unknown urlTemplate json`() {
        val engine =
            SearchEngine(
                id = "e1",
                name = "Example",
                launch =
                SearchLaunch.Url(
                    template = "https://example.com/?q=%s",
                    packageName = "com.example.browser",
                    fallbackTemplate = "https://fallback/?q=%s",
                ),
            )
        val decoded =
            JsonSerializer.decodeFromString<SearchEngine>(
                JsonSerializer.encodeToString(engine),
            )
        assertEquals(engine, decoded)

        // 旧 JSON 只有 urlTemplate、没有 launch：不再兼容，launch 回落默认 Url("")。
        val legacy =
            JsonSerializer.decodeFromString<SearchEngine>(
                """{"id":"old","name":"Old","urlTemplate":"https://old/?q=%s"}""",
            )
        assertEquals(SearchLaunch.Url(""), legacy.launch)
    }

    @Test
    fun `StoredAction fillSearchQuery replaces nested string params only`() {
        val action =
            StoredAction(
                typeId = "test",
                params =
                kotlinx.serialization.json.buildJsonObject {
                    put("url", JsonPrimitive("https://x/?q=%s"))
                    put("count", JsonPrimitive(3))
                    put("raw", JsonPrimitive("%s"))
                },
            )
        val filled = action.fillSearchQuery("a b")
        assertEquals("https://x/?q=a+b", (filled.params["url"] as JsonPrimitive).content)
        assertEquals("3", (filled.params["count"] as JsonPrimitive).content)
        assertEquals("a+b", (filled.params["raw"] as JsonPrimitive).content)
        // 原对象不被修改。
        assertEquals("https://x/?q=%s", (action.params["url"] as JsonPrimitive).content)
    }
}
