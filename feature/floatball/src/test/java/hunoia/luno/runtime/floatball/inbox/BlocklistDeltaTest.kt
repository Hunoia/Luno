package hunoia.luno.runtime.floatball.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [addedBlockedPackages]：黑名单变更时的「新增」集合。
 *
 * 设置页保存黑名单后，服务据此清掉已在队列 / 屏上的该应用通知。首次读取（previous=null）
 * 不把存量当新增，避免服务启动即清理。
 */
class BlocklistDeltaTest {

    @Test
    fun `first read is not treated as newly added`() {
        assertTrue(addedBlockedPackages(null, listOf("a", "b")).isEmpty())
    }

    @Test
    fun `returns only newly added packages`() {
        assertEquals(setOf("b"), addedBlockedPackages(setOf("a"), setOf("a", "b")))
    }

    @Test
    fun `removal is not reported as added`() {
        assertTrue(addedBlockedPackages(setOf("a", "b"), setOf("a")).isEmpty())
    }

    @Test
    fun `duplicates collapse`() {
        assertEquals(setOf("c"), addedBlockedPackages(emptyList(), listOf("c", "c")))
    }
}
