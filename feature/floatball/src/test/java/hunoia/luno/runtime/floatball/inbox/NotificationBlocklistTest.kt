package hunoia.luno.runtime.floatball.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [blocklistBlocks] / [normalizeBlockedPackage]：通知黑名单按裸包名匹配，兼容历史 `pkg#userId`。
 *
 * 回归「设置了黑名单通知还弹」：设置页曾把条目存成 `com.a#0`，而消费方按 `com.a` 比较。
 */
class NotificationBlocklistTest {

    @Test
    fun `normalize strips user suffix and keeps bare name`() {
        assertEquals("com.a", normalizeBlockedPackage("com.a#0"))
        assertEquals("com.a", normalizeBlockedPackage("com.a#10"))
        assertEquals("com.a", normalizeBlockedPackage("com.a"))
    }

    @Test
    fun `bare package name is blocked`() {
        assertTrue(blocklistBlocks(listOf("com.a", "com.b"), "com.a"))
    }

    @Test
    fun `legacy pkg-userId key still blocks`() {
        assertTrue(blocklistBlocks(listOf("com.a#0"), "com.a"))
    }

    @Test
    fun `unrelated package is not blocked`() {
        assertFalse(blocklistBlocks(listOf("com.a#0", "com.b"), "com.c"))
        assertFalse(blocklistBlocks(emptyList(), "com.a"))
    }
}
