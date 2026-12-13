package hunoia.luno.design.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点击跳转节流：过渡窗口内的重复点击只放行一次。
 *
 * 用注入时钟而不是真 sleep，边界（恰好窗口 / 差 1ms）才测得住。
 */
class NavTapGuardTest {

    @Test
    fun `窗口内第二次被拒`() {
        var now = 1_000L
        val guard = NavTapGuard(windowMillis = 350, clock = { now })
        assertTrue(guard.tryAcquire())
        now += 100
        assertFalse(guard.tryAcquire())
        now += 249
        assertFalse("差 1ms 仍应被拒", guard.tryAcquire())
    }

    @Test
    fun `到达窗口边界放行`() {
        var now = 1_000L
        val guard = NavTapGuard(windowMillis = 350, clock = { now })
        assertTrue(guard.tryAcquire())
        now += 350
        assertTrue(guard.tryAcquire())
    }

    @Test
    fun `连续三次只放行第一和最后一次`() {
        var now = 0L
        val guard = NavTapGuard(windowMillis = 350, clock = { now })
        assertTrue(guard.tryAcquire())
        now += 120
        assertFalse(guard.tryAcquire())
        now += 120
        assertFalse(guard.tryAcquire())
        now += 200
        assertTrue(guard.tryAcquire())
    }

    @Test
    fun `每次放行都刷新窗口`() {
        var now = 0L
        val guard = NavTapGuard(windowMillis = 350, clock = { now })
        assertTrue(guard.tryAcquire())
        now += 400
        assertTrue(guard.tryAcquire())
        // 上一轮放行在 400，这里 600 距它 200，应被拒。
        now += 200
        assertFalse(guard.tryAcquire())
    }
}
