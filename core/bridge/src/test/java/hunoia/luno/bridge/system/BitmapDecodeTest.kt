package hunoia.luno.bridge.system

import org.junit.Assert.assertEquals
import org.junit.Test

/** 采样系数纯函数：两套口径分别用于「不超过上限」与「不低于下限」的图标解码。 */
class BitmapDecodeTest {
    @Test
    fun sampleSizeAtMost_keepsLongestAtOrBelowLimit() {
        assertEquals(1, BitmapDecode.sampleSizeAtMost(longest = 1024, maxLongestPx = 1024))
        assertEquals(2, BitmapDecode.sampleSizeAtMost(longest = 1025, maxLongestPx = 1024))
        assertEquals(4, BitmapDecode.sampleSizeAtMost(longest = 4096, maxLongestPx = 1024))
        assertEquals(1, BitmapDecode.sampleSizeAtMost(longest = 100, maxLongestPx = 0))
    }

    @Test
    fun sampleSizeAtLeast_keepsLongestAtOrAboveLimit() {
        assertEquals(2, BitmapDecode.sampleSizeAtLeast(longest = 512, minLongestPx = 256))
        assertEquals(2, BitmapDecode.sampleSizeAtLeast(longest = 1000, minLongestPx = 256))
        assertEquals(8, BitmapDecode.sampleSizeAtLeast(longest = 2048, minLongestPx = 256))
        assertEquals(1, BitmapDecode.sampleSizeAtLeast(longest = 100, minLongestPx = 0))
    }
}
