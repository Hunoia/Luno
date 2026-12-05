package hunoia.luno.ui.navigation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** 「打开胶囊设置页」一次性导航意图的回归：请求 → 消费一次即清空，不重放。 */
class PendingCapsuleSettingsTest {

    @Test
    fun `consume clears the pending request so it is not replayed`() = runBlocking {
        PendingCapsuleSettings.request(CapsuleTarget.NOTIFICATION)
        assertEquals(CapsuleTarget.NOTIFICATION, PendingCapsuleSettings.requested.value)
        PendingCapsuleSettings.consume()
        assertEquals(null, PendingCapsuleSettings.requested.value)
        // 再消费一次不应抛错，也不应把旧目标翻回来。
        PendingCapsuleSettings.consume()
        assertEquals(null, PendingCapsuleSettings.requested.value)
    }

    @Test
    fun `latest request wins`() {
        PendingCapsuleSettings.request(CapsuleTarget.NOTIFICATION)
        PendingCapsuleSettings.request(CapsuleTarget.RESULT)
        assertEquals(CapsuleTarget.RESULT, PendingCapsuleSettings.requested.value)
        PendingCapsuleSettings.consume()
    }

    @Test
    fun `a subscriber sees the request then the clear`() = runBlocking {
        val seen = mutableListOf<CapsuleTarget?>()
        val job = launch(Dispatchers.Unconfined) { PendingCapsuleSettings.requested.collect { seen += it } }
        try {
            PendingCapsuleSettings.request(CapsuleTarget.RESULT)
            PendingCapsuleSettings.consume()
            // StateFlow 先回放当前值（null），随后才是本次请求与消费。
            assertEquals(listOf(null, CapsuleTarget.RESULT, null), seen)
        } finally {
            job.cancel()
        }
    }
}
