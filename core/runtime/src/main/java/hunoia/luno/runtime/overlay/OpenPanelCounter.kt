package hunoia.luno.runtime.overlay.core

import hunoia.luno.core.runtime.Events
import hunoia.luno.core.runtime.PanelDismissedEvent
import hunoia.luno.core.runtime.PanelShownEvent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

/**
 * 在屏面板计数 + 「等面板退场」的共享实现，供 transient Surface（屏幕取点 / 识屏取链）使用。
 *
 * 面板（搜索、网格、动作面板）还在淡出时，底下应用的无障碍窗口内容取不到、截图也会拍到面板；
 * 两处都要等 `PanelDismissed` 或超时兜底，这里收口成一处。
 */
class OpenPanelCounter(
    private val maxWaitMs: Long = DEFAULT_MAX_WAIT_MS,
) : AutoCloseable {

    private val count = AtomicInteger(0)
    private val dismissedWaiters = ConcurrentLinkedQueue<CompletableDeferred<Unit>>()

    private val onShown: (PanelShownEvent) -> Unit = { count.incrementAndGet() }
    private val onDismissed: (PanelDismissedEvent) -> Unit = {
        if (count.updateAndGet { value -> (value - 1).coerceAtLeast(0) } == 0) {
            notifyDismissed()
        }
    }

    init {
        Events.subscribe(PanelShownEvent::class, onShown)
        Events.subscribe(PanelDismissedEvent::class, onDismissed)
    }

    val hasOpenPanels: Boolean get() = count.get() > 0

    /** 等到没有在屏面板或超时；返回是否等到全部退场。 */
    suspend fun awaitDismissed(): Boolean {
        if (count.get() == 0) return true
        val waiter = CompletableDeferred<Unit>()
        dismissedWaiters.add(waiter)
        // 入队后复查：若计数恰在「检查 → 入队」之间归零，onDismissed 已经扫过空队列。
        if (count.get() == 0) {
            dismissedWaiters.remove(waiter)
            waiter.complete(Unit)
        }
        withTimeoutOrNull(maxWaitMs) { waiter.await() }
        return count.get() == 0
    }

    private fun notifyDismissed() {
        while (true) {
            val waiter = dismissedWaiters.poll() ?: return
            waiter.complete(Unit)
        }
    }

    override fun close() {
        Events.unsubscribe(PanelShownEvent::class, onShown)
        Events.unsubscribe(PanelDismissedEvent::class, onDismissed)
        notifyDismissed()
    }

    companion object {
        const val DEFAULT_MAX_WAIT_MS = 800L
    }
}
