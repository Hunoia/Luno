package hunoia.luno.ui.component.sheet

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.suspendCancellableCoroutine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.resume

/**
 * `presentation` 的单一写者约束（SheetModel）：进场 / 退场 / 回弹三条弹簧同一时刻只允许
 * 一条在写。
 *
 * 回归的是真机上的「点外部关不掉」：进场动画还在跑（约 0.5s）或下拉回弹途中点遮罩，
 * `close()` 与进场各起一条反向弹簧，每帧都拿共享的 `presentation` 当起点，净增量在
 * ~0.46 处抵消——两条都永不 `isDone`，卡片半开卡死，`closing` 已为 true，遮罩 / 返回键 /
 * 下拉全部失效。
 */
class SheetModelTest {
    private val scope = CoroutineScope(SupervisorJob() + ManualFrameClock() + Dispatchers.Unconfined)
    private val clock = scope.coroutineContext[MonotonicFrameClock] as ManualFrameClock

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun model(): SheetModel = SheetModel(scope, SheetDetent.Medium).apply {
        updateLayout(SheetCaps(medium = 450f, large = 720f, available = 768f, stretch = 48f))
        // 长内容：两段式，stops = [medium, large]。
        onCardMeasured(700f)
    }

    @Test
    fun `close during entrance still lands on zero`() {
        val model = model()
        model.open(SheetDetent.Medium)
        clock.advance(frames = 6)
        assertTrue(
            "entrance should be mid-flight: ${model.presentation}",
            model.presentation > 0.01f && model.presentation < 0.99f,
        )

        model.close()
        clock.advance(frames = 60)

        assertTrue(model.closing)
        assertEquals("close must not stall halfway", 0f, model.presentation, 0.0001f)
    }

    @Test
    fun `close during snap-back after a failed drag still lands on zero`() {
        val model = model()
        model.open(SheetDetent.Medium)
        clock.advance(frames = 40)

        // 下拉没关掉：卡片滑出到 medium 以下，松手回弹到 1。
        model.dragBy(-50f)
        assertTrue(model.presentation < 1f)
        model.dragEnd(0f)
        clock.advance(frames = 6)

        model.close()
        clock.advance(frames = 60)

        assertTrue(model.closing)
        assertEquals("snap-back must not fight the exit spring", 0f, model.presentation, 0.0001f)
    }

    @Test
    fun `open after close never restarts the entrance`() {
        val model = model()
        model.close()
        model.open(SheetDetent.Medium)

        clock.advance(frames = 30)
        assertTrue(model.closing)
        assertEquals(0f, model.presentation, 0.0001f)
    }

    @Test
    fun `collapsing to single stop resets detent so back closes`() {
        val model = model()
        model.open(SheetDetent.Large)
        clock.advance(frames = 60)
        assertEquals(SheetDetent.Large, model.detent)

        // 内容变短 → 两段合一；detent 必须同步回 medium，否则 LunoSheet 的返回键判断会被 single 短路。
        model.onCardMeasured(200f)
        assertTrue(model.single)
        assertEquals(SheetDetent.Medium, model.detent)
    }

    @Test
    fun `dragging takes presentation away from the entrance spring`() {
        val model = model()
        model.open(SheetDetent.Medium)
        clock.advance(frames = 6)

        val beforeDrag = model.presentation
        model.dragBy(-10f)
        val afterDrag = model.presentation
        assertTrue("the drag owns the offset: $beforeDrag -> $afterDrag", afterDrag < beforeDrag)
        clock.advance(frames = 30)

        assertFalse("entrance spring must be cancelled by the drag", model.closing)
        assertEquals(
            "the entrance spring must not keep writing presentation",
            afterDrag,
            model.presentation,
            0.0001f,
        )
    }
}

/**
 * 手动帧时钟：测试线程调用 [advance] 推进一帧，`withFrameNanos` 的续体在
 * `Dispatchers.Unconfined` 上原地恢复。不依赖 `kotlinx-coroutines-test` 或 Android 设备。
 */
private class ManualFrameClock : MonotonicFrameClock {
    // 弹簧用相邻帧的差算 dt（首帧只记时基），所以起点可以是任意常数。
    private var nowNanos = 0L
    private val pending = mutableListOf<(Long) -> Unit>()

    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R = suspendCancellableCoroutine { continuation ->
        val callback: (Long) -> Unit = { frameTime ->
            continuation.resume(onFrame(frameTime))
        }
        pending += callback
        continuation.invokeOnCancellation { pending.remove(callback) }
    }

    fun advance(frames: Int) {
        repeat(frames) {
            nowNanos += FrameNanos
            // 本帧回调先取快照：续体恢复后可能立刻登记下一帧，不能在本帧一起跑。
            val batch = pending.toList()
            pending.clear()
            batch.forEach { it(nowNanos) }
        }
    }

    private companion object {
        /** 60Hz 一帧（ns）。 */
        const val FrameNanos = 16_666_667L
    }
}
