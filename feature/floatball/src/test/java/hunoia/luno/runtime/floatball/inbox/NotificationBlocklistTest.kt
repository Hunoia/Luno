package hunoia.luno.runtime.floatball.inbox

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [blocklistBlocks]：通知黑名单按裸包名精确匹配。
 */
class NotificationBlocklistTest {

    @Test
    fun `bare package name is blocked`() {
        assertTrue(blocklistBlocks(listOf("com.a", "com.b"), "com.a"))
    }

    @Test
    fun `unrelated package is not blocked`() {
        assertFalse(blocklistBlocks(listOf("com.a", "com.b"), "com.c"))
        assertFalse(blocklistBlocks(emptyList(), "com.a"))
    }
}
