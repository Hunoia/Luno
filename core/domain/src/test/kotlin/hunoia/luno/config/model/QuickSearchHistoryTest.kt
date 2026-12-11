package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索历史门槛：写入（recordQuery）与展示（空态 / 搜索态 matches）共用一份判据，
 * 门槛只在这里改一次，避免三处各写一遍长度比较。
 */
class QuickSearchHistoryTest {
    @Test
    fun `blank and short queries are not worthy`() {
        assertFalse("".isSearchHistoryWorthy())
        assertFalse("      ".isSearchHistoryWorthy())
        assertFalse("abcde".isSearchHistoryWorthy())
        assertTrue("abcdef".isSearchHistoryWorthy())
        // 首尾空格不计入长度，但要足够长。
        assertTrue("  abcdef  ".isSearchHistoryWorthy())
    }

    @Test
    fun `visible history filters by the same threshold`() {
        val settings =
            QuickSearchSettings(
                recentQueries = listOf("abc", "   ", "abcdef", "list-app"),
            )
        assertEquals(listOf("abcdef", "list-app"), settings.visibleHistory())
    }
}
