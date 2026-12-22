package hunoia.luno.runtime.overlay.core

import hunoia.luno.core.runtime.Events
import hunoia.luno.core.runtime.PanelDismissedEvent
import hunoia.luno.core.runtime.PanelShownEvent
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenPanelCounterTest {

    @Test
    fun `returns immediately when no panel is open`() = runBlocking {
        val counter = OpenPanelCounter(maxWaitMs = 100)
        try {
            assertTrue(counter.awaitDismissed())
        } finally {
            counter.close()
        }
    }

    @Test
    fun `waits until the last panel is dismissed`() = runBlocking {
        val counter = OpenPanelCounter(maxWaitMs = 500)
        try {
            Events.post(PanelShownEvent())
            Events.post(PanelShownEvent())
            val waiting = async { counter.awaitDismissed() }
            yield()
            assertFalse(waiting.isCompleted)

            Events.post(PanelDismissedEvent())
            yield()
            assertFalse(waiting.isCompleted)

            Events.post(PanelDismissedEvent())
            assertTrue(waiting.await())
        } finally {
            counter.close()
        }
    }

    @Test
    fun `times out while a panel is still open`() = runBlocking {
        val counter = OpenPanelCounter(maxWaitMs = 50)
        try {
            Events.post(PanelShownEvent())
            assertFalse(counter.awaitDismissed())
        } finally {
            Events.post(PanelDismissedEvent())
            counter.close()
        }
    }
}
