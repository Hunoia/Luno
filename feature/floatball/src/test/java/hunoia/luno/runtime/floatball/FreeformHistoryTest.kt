package hunoia.luno.runtime.floatball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * freeform 推荐历史摘除：只删目标包所在元素，其余元素与时间戳数组原样保留。
 */
class FreeformHistoryTest {

    private val sample =
        "[\n" +
            "  \"{com.eg.android.AlipayGphone=[1, 2]}\",\n" +
            "  \"{com.tencent.mm=[3]}\",\n" +
            "  \"{com.tencent.mobileqq=[4, 5]}\",\n" +
            "  \"{com.android.mms=[6]}\"\n" +
            "]"

    @Test
    fun `removes matching element and keeps the rest`() {
        assertEquals(
            "[\"{com.eg.android.AlipayGphone=[1, 2]}\",\"{com.tencent.mm=[3]}\",\"{com.android.mms=[6]}\"]",
            FreeformHistory.purge(sample, "com.tencent.mobileqq"),
        )
    }

    @Test
    fun `removes target inside a shared element without touching sibling entries`() {
        val shared = "[\"{com.a=[1], com.tencent.mobileqq=[2, 3], com.b=[4]}\"]"
        assertEquals(
            "[\"{com.a=[1], com.b=[4]}\"]",
            FreeformHistory.purge(shared, "com.tencent.mobileqq"),
        )
    }

    @Test
    fun `missing package or malformed value is left untouched`() {
        assertNull(FreeformHistory.purge(sample, "com.tencent.mobileqq2"))
        assertNull(FreeformHistory.purge("null", "com.tencent.mobileqq"))
        assertNull(FreeformHistory.purge("[]", "com.tencent.mobileqq"))
    }
}
