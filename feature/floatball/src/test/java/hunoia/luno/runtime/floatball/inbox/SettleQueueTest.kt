package hunoia.luno.runtime.floatball.inbox

import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [SettleQueue]：有界上限与同 key 取消。 */
class SettleQueueTest {

    private class FakeLauncher {
        val blocks = mutableListOf<suspend () -> Unit>()
        val jobs = mutableListOf<Job>()

        fun launch(block: suspend () -> Unit): Job {
            blocks += block
            return Job().also { jobs += it }
        }
    }

    @Test
    fun `rejects a new task once the queue is full`() {
        val launcher = FakeLauncher()
        val queue = SettleQueue(launcher::launch)

        repeat(SettleJobsMax) { queue.schedule("k$it", 300L) {} }

        assertFalse(queue.schedule("overflow", 300L) {})
        assertEquals(SettleJobsMax, launcher.blocks.size)
    }

    @Test
    fun `a new task for the same key cancels the old one`() {
        val launcher = FakeLauncher()
        val queue = SettleQueue(launcher::launch)

        assertTrue(queue.schedule("k", 300L) {})
        val first = launcher.jobs.single()
        assertTrue(queue.schedule("k", 300L) {})
        assertTrue(first.isCancelled)
        assertEquals(2, launcher.jobs.size)
    }

    @Test
    fun `cancel removes the job so the slot frees up`() {
        val launcher = FakeLauncher()
        val queue = SettleQueue(launcher::launch)
        repeat(SettleJobsMax) { queue.schedule("k$it", 300L) {} }

        queue.cancel("k0")

        assertTrue(queue.schedule("new", 300L) {})
    }
}
