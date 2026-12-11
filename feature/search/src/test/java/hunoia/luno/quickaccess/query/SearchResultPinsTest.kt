package hunoia.luno.quickaccess.query

import hunoia.luno.config.model.MAX_PINS_PER_QUERY
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.SRC_CLIP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 结果级固定的纯函数口径：哪些来源可固定、固定键如何归一化与截断。 */
class SearchResultPinsTest {

    private fun result(key: String, source: String = "app") = SearchResult(
        key = key,
        source = source,
        title = key,
        subtitle = "",
        icon = SearchIcon.None,
        primary = SearchAction.Copy(key),
    )

    @Test
    fun `engines urls calculators and clips opt out`() {
        assertFalse(result("e", SOURCE_ENGINE).isPinnable())
        assertFalse(result("u", SOURCE_URL).isPinnable())
        assertFalse(result("c", SOURCE_CALC).isPinnable())
        assertFalse(result("clip", SRC_CLIP).isPinnable())
        assertTrue(result("a").isPinnable())
    }

    @Test
    fun `pinned keys normalize query and cap at max`() {
        val keys = (0 until MAX_PINS_PER_QUERY + 3).map { "k$it" }
        val settings = QuickSearchSettings(pinnedResults = mapOf("hello" to keys))

        assertEquals(keys.take(MAX_PINS_PER_QUERY), settings.pinnedKeyList(" HELLO "))
        assertTrue(settings.pinnedKeyList("other").isEmpty())
    }
}
