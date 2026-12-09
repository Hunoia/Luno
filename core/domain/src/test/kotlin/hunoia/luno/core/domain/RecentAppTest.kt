package hunoia.luno.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** 最近应用条目：黑名单键统一 `pkg#userId`，主用户与分身都可区分。 */
class RecentAppTest {
    @Test
    fun `main user key includes zero user id`() {
        assertEquals("com.tencent.mm#0", RecentApp("com.tencent.mm").blockKey)
        assertEquals("com.tencent.mm#0", RecentApp.blockKey("com.tencent.mm", 0))
    }

    @Test
    fun `clone key appends the user id`() {
        assertEquals("com.tencent.mm#999", RecentApp("com.tencent.mm", 999).blockKey)
        assertEquals("com.tencent.mm#999", RecentApp.blockKey("com.tencent.mm", 999))
    }

    @Test
    fun `bare package name strips the user id suffix`() {
        assertEquals("com.tencent.mm", barePackageName("com.tencent.mm#0"))
        assertEquals("com.tencent.mm", barePackageName("com.tencent.mm#999"))
        assertEquals("com.tencent.mm", barePackageName("com.tencent.mm"))
        assertEquals("", barePackageName(""))
    }
}
