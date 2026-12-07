package hunoia.luno.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DaemonRebindPolicy.shouldRebind] 的判据。
 *
 * 核心语义：只有「实例确实不在 + 有写权限 + 没有正在飞的重绑 + 过了冷却」才允许重绑。
 * 重绑是异步的，发起后实例不会立刻回来；漏掉任一条都会变成秒级重绑风暴。
 */
class DaemonRebindPolicyTest {
    private fun shouldRebind(
        instanceOnline: Boolean = false,
        hasPermission: Boolean = true,
        inFlight: Boolean = false,
        nowMs: Long = 100_000L,
        lastAttemptMs: Long = 0L,
    ): Boolean = DaemonRebindPolicy.shouldRebind(
        instanceOnline = instanceOnline,
        hasPermission = hasPermission,
        inFlight = inFlight,
        nowMs = nowMs,
        lastAttemptMs = lastAttemptMs,
    )

    @Test
    fun `首次掉线且条件满足时重绑`() {
        assertTrue(shouldRebind())
    }

    @Test
    fun `实例在线不重绑`() {
        assertFalse(shouldRebind(instanceOnline = true))
    }

    @Test
    fun `没有写权限不重绑`() {
        assertFalse(shouldRebind(hasPermission = false))
    }

    @Test
    fun `上一次重绑还在飞时不叠加`() {
        assertFalse(shouldRebind(inFlight = true))
    }

    @Test
    fun `冷却期内不重绑`() {
        assertFalse(
            shouldRebind(
                nowMs = 100_000L,
                lastAttemptMs = 100_000L - DaemonRebindPolicy.MIN_INTERVAL_MS + 1,
            ),
        )
    }

    @Test
    fun `冷却结束后允许重绑`() {
        assertTrue(
            shouldRebind(
                nowMs = 100_000L,
                lastAttemptMs = 100_000L - DaemonRebindPolicy.MIN_INTERVAL_MS,
            ),
        )
    }
}
