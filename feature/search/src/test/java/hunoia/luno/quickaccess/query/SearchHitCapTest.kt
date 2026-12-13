package hunoia.luno.quickaccess.query

import hunoia.luno.core.domain.AppInfo
import hunoia.luno.quickaccess.query.catalog.RANK_COMPARATOR
import hunoia.luno.quickaccess.query.catalog.TieredMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 结果上限的纯函数行为：只留排序前 N，固定结果旁路保留但不改顺序。 */
class SearchHitCapTest {

    private fun hit(url: String, tier: Int, offset: Int = 0, usage: Double = 0.0) = RankedHit(urlResultRow("https://$url"), tier, 0, offset, usage)

    private fun appHit(pkg: String, tier: Int, offset: Int = 0, usage: Double = 0.0) = RankedHit(
        AppInfo(pkg, "Main", pkg).toResult(disabled = false),
        tier,
        0,
        offset,
        usage,
        groupKey = pkg,
        groupLeader = true,
    )

    private fun RankedHit.url(): String = ((result.primary as SearchAction.OpenUrl).url)

    @Test
    fun `cap keeps only top n by shared order`() {
        val hits = listOf(
            hit("low", tier = 0, offset = 3),
            hit("anchor", tier = 2),
            hit("degraded", tier = 1),
        )
        val capped = capHits(hits, 2, emptySet())
        assertEquals(setOf("https://anchor", "https://degraded"), capped.map { it.url() }.toSet())
    }

    @Test
    fun `pinned hit survives cap and does not consume its quota`() {
        val pinned = appHit("com.pinned", tier = 0, offset = 9)
        val hits = listOf(hit("anchor", tier = 2), hit("degraded", tier = 1), pinned)
        val capped = capHits(hits, 1, setOf(pinned.result.key))
        assertTrue("pinned should survive", capped.any { it.result === pinned.result })
        assertEquals(2, capped.size)
    }

    @Test
    fun `pinned hit survives cap but still sorts by rank`() {
        // 固定只保证不被截断，不改变最终顺序：低档固定仍排在匹配度更高的结果后面。
        val pinned = appHit("com.pinned", tier = 0, offset = 9)
        val top = hit("anchor", tier = 2)
        val capped = capHits(listOf(top, pinned), 1, setOf(pinned.result.key))
        val sorted = capped.sortedWith(RANK_COMPARATOR)
        assertEquals(listOf(top.result.key, pinned.result.key), sorted.map { it.result.key })
    }

    @Test
    fun `non pinnable hit does not bypass cap`() {
        // URL 行不参与结果级固定（与 isPinnable 同口径），不能借固定键逃过裁剪。
        val pinned = hit("pinned", tier = 0, offset = 9)
        val hits = listOf(hit("anchor", tier = 2), hit("mid", tier = 1), pinned)
        val capped = capHits(hits, 1, setOf(pinned.result.key))
        assertFalse(capped.any { it.result === pinned.result })
        assertEquals("https://anchor", capped.single().url())
    }

    @Test
    fun `empty pinned set and small list returns same list`() {
        val hits = listOf(hit("a", tier = 1), hit("b", tier = 0))
        assertTrue(capHits(hits, 10, emptySet()) === hits)
    }

    @Test
    fun `bestOfFirst skips second field when first is already max`() {
        val max = TieredMatch(tier = 2, span = 1, offset = 0)
        var secondCalled = false
        val result = bestOfFirst(max) {
            secondCalled = true
            TieredMatch(tier = 0, span = 1, offset = 5)
        }
        assertEquals(max, result)
        assertFalse(secondCalled)
    }
}
