package hunoia.luno.ui.component.sheet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import hunoia.luno.ui.theme.SheetProjectionTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 两段式弹层的状态机（`LunoSheet` 专用，ui-guidelines §4.4）。
 *
 * 为什么不用 `AnchoredDraggableState`：它按 **offset** 存状态、用锚点**夹住**位移，
 * 装不下两件事——上拉越过 large 的橡皮筋、松手按投影挑最近停靠点。这里改成 FlClash
 * `_SheetModel` 的**高度**模型：
 *
 * - [height]：卡片高度上限（px）。`Layout` 用它当 `maxHeight`，卡片 = `min(内容高, height)`。
 *   越过 large 时它继续长（橡皮筋），所以滚动视口也跟着变高，不是把卡片拉变形。
 * - [presentation]：0..1，1 = 停在停靠点，0 = 整卡滑出屏幕。拖到 medium 以下时由拖拽
 *   直接写，遮罩与 `translationY` 都读它。
 *
 * 停靠 / 收口是一段**可从任意位移继续**的弹簧（[SheetSpring]）：每帧用当前残差重建、
 * 推进一帧的 `dt`，所以拖拽随时能打断（[stop]），松手也不会因为换段而跳。
 */
internal class SheetModel(
    private val scope: CoroutineScope,
    private val initialDetent: SheetDetent,
) {
    /** 1 = 停在停靠点，0 = 完全滑出。 */
    var presentation by mutableFloatStateOf(0f)
        private set

    /** 停靠弹簧还在动：期间内容不接收点击（[SheetSurface] 盖一层吞触摸的遮罩）。 */
    var settling by mutableStateOf(false)
        private set

    /** 短内容：两段合一，上拉没有行程。 */
    var single by mutableStateOf(false)
        private set

    /** 当前停在哪个停靠点（返回键两段用）。 */
    var detent by mutableStateOf(initialDetent)
        private set

    /** 关闭已开始：之后的拖拽全部忽略，避免和退场动画抢同一个位移。 */
    var closing by mutableStateOf(false)
        private set

    private var caps by mutableStateOf(SheetCaps(0f, 0f, 0f, 0f))
    private var stops by mutableStateOf(listOf(0f, 0f))
    private var held by mutableFloatStateOf(0f)
    private var overshoot by mutableFloatStateOf(0f)
    private var stretchExtent by mutableFloatStateOf(0f)

    /**
     * 键盘高度（px）：只参与拖拽的「滑出距离」，**不进布局**。
     *
     * 普通字段而不是快照状态：它在 [dragBy] / [dragEnd] 里读，一旦是快照状态就会把
     * 每一帧的 IME 动画变成重排（见 [updateKeyboard] 的注释）。
     */
    var keyboardPx: Float = 0f
        private set

    /**
     * 键盘高度（px）的**绘制层**副本：`LunoSheet` 只把它读进 `graphicsLayer.translationY`，
     * 用来把卡片抬到键盘上沿。
     *
     * 为什么另开一个快照状态：读在 `graphicsLayer` 里只会让图层的绘制失效，不会重测 / 重排；
     * 一旦让 [keyboardPx] 进 `Layout` 的 `maxHeight` / `place()`，MIUI 的 inset 回跳就会变成
     * 「整张卡上下抖 + 输入框重测」。抬升量按「键盘底 − 导航栏」算，上限由调用方夹在
     * 「卡片顶不钻进状态栏」。
     */
    var keyboardLift by mutableFloatStateOf(0f)
        private set

    /** 卡片可用高度（屏高扣掉状态栏 / 顶边距 / 导航栏）：绘制层夹抬升量用。 */
    val available: Float get() = caps.available

    private var activity: SheetActivity = SheetActivity.Resting(0)
    private var settleJob: Job? = null

    /** 卡片高度上限（px），含橡皮筋。`Layout` 的 `maxHeight` 取它。 */
    val height: Float
        get() = (held.coerceIn(0f, stops.last()) + sheetRubberBand(overshoot, stretchExtent))
            .coerceAtLeast(0f)

    /** 浮起进度：medium 浮卡，large 通栏。键盘解除浮起在绘制层再乘（[LunoSheet]）。 */
    val float: Float
        get() = sheetFloatProgress(height, caps)

    /**
     * 键盘高度只用于「拖到中段以下的滑出距离」，**绝不进布局**。
     *
     * 之前 `WindowInsets.ime` 在 `@Composable` 里读，每帧重组合 → 停靠点变 → 整张卡片
     *（含 `BasicTextField`）重测重摆；MIUI 认为窗口 inset 状态被反复改写，会取消 IME 的
     * 收起动画（logcat `onCancelled at PHASE_CLIENT_ANIMATION_CANCEL`），表现就是键盘收起时
     * 整张 sheet 上下抖、输入指示器闪烁。
     */
    fun updateKeyboard(px: Float) {
        val next = px.coerceAtLeast(0f)
        keyboardPx = next
        keyboardLift = next
    }

    /**
     * 布局阶段写回停靠点（**只依赖窗口几何，不含 IME**）：整个键盘动画里 `stops` 恒定，
     * 卡片不重测、不重摆。
     */
    fun updateLayout(caps: SheetCaps) {
        if (caps == this.caps) return
        this.caps = caps
        applyStops()
    }

    /**
     * 卡片实测高回填：短内容两段合一。
     *
     * 走 `onSizeChanged`（布局结束后回调）而不是在测量块里写状态——测量块里写、测量块里读
     * 会让每帧多跑一趟布局。
     */
    fun onCardMeasured(cardHeightPx: Float) {
        val next = sheetSingle(cardHeightPx, caps)
        if (next == single) return
        single = next
        applyStops()
    }

    private fun applyStops() {
        stretchExtent = if (single) 0f else caps.stretch
        val next = listOf(caps.medium, if (single) caps.medium else caps.large)
        if (next == stops) return
        stops = next
        held = when (val current = activity) {
            is SheetActivity.Resting -> next[current.stop.coerceIn(0, next.lastIndex)]
            else -> held.coerceIn(0f, next.last())
        }
        // 首帧：停靠点还没算出来，先站到中段，避免 0 高的一帧。
        if (held <= 0f && next.last() > 0f) {
            held = next[0]
        }
    }

    /** 进场：落到 [initialDetent]（内容太短时退化成 medium）。 */
    fun openAt(target: SheetDetent) {
        rest(if (target == SheetDetent.Large && !single) 1 else 0)
    }

    /** 回到 medium（返回键两段的第一段 / 手柄点按）。 */
    fun settleToDetent(target: SheetDetent) {
        if (single) return
        settleTo(if (target == SheetDetent.Large) 1 else 0, 0f)
    }

    /** 手柄点按：medium ↔ large。 */
    fun toggleDetent() {
        if (single) return
        settleTo(if (detent == SheetDetent.Large) 0 else 1, 0f)
    }

    /** 开始关闭：播退场，播完由宿主拆窗（`presentation` 到 0 时）。 */
    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        settleJob?.cancel()
        settling = false
        scope.launch { animatePresentation(0f, velocity) }
    }

    /**
     * 拖拽一段位移（正数 = 上拉 = 卡片变高），返回**实际消费**的部分。
     *
     * 未消费的余量交给调用方（内容继续滚），FlClash `_SheetContentDrag` 同款。
     */
    fun dragBy(grow: Float): Float {
        if (closing) return grow
        hold(dragged = true)
        val holding = activity as? SheetActivity.Holding ?: return grow
        val shortest = stops.first()
        val tallest = stops.last()
        val extent = shortest + keyboardPx
        var rest = grow
        if (rest < 0f) {
            // 缩小：先吃掉橡皮筋，再缩卡片；缩到 medium 以下开始滑出屏幕。
            val relax = maxOf(rest, -holding.overshoot)
            holding.overshoot += relax
            rest -= relax
            val shrink = maxOf(rest, minOf(shortest - holding.height, 0f))
            holding.height += shrink
            rest -= shrink
            if (rest < 0f && extent > 0f) {
                presentation = (presentation + rest / extent).coerceAtLeast(0f)
                rest = 0f
            }
        } else if (rest > 0f) {
            // 放大：先把已滑出的卡片拉回来，再长高，最后进橡皮筋。
            val shown = presentation
            if (shown < 1f && extent > 0f) {
                val restored = minOf(rest / extent, 1f - shown)
                presentation = shown + restored
                rest -= restored * extent
            }
            val growBy = minOf(rest, maxOf(tallest - holding.height, 0f))
            holding.height += growBy
            rest -= growBy
            if (rest > 0f && stretchExtent > 0f) {
                holding.overshoot += rest
                rest = 0f
            }
        }
        applyHolding(holding)
        return grow - rest
    }

    /** 松手：按投影挑最近停靠点；一个都不如「关闭」近就收掉。 */
    fun dragEnd(velocity: Float) {
        val holding = activity as? SheetActivity.Holding ?: return
        if (!holding.dragged) return
        if (closing) {
            hold(dragged = false)
            return
        }
        val shortest = stops.first()
        val extent = shortest + keyboardPx
        val shown = presentation
        val position = if (shown < 1f) extent * shown else keyboardPx + height
        val projected = position + velocity * SheetProjectionTime
        val target = sheetProjectedStop(stops.map { it + keyboardPx }, projected)
        when {
            target < 0 -> closeAt(velocity, extent)

            shown < 1f -> {
                rest(0)
                scope.launch { animatePresentation(1f, if (extent > 0f) velocity / extent else 0f) }
            }

            else -> settleTo(target, velocity)
        }
    }

    /** 鼠标滚轮：一次滚动翻一段（正数 = 下一段更高），返回是否真的动了。 */
    fun settleTowards(direction: Float): Boolean {
        if (direction == 0f || stops.lastIndex == 0) return false
        val current = height
        val target = when {
            direction > 0f -> stops.indexOfFirst { it > current + EpsilonPx }
                .let { if (it < 0) stops.lastIndex else it }

            else -> stops.indexOfLast { it < current - EpsilonPx }.coerceAtLeast(0)
        }
        val stop = (activity as? SheetActivity.Resting)?.stop
            ?: (activity as? SheetActivity.Settling)?.stop
        if (stop != null && stops[stop] == stops[target]) return false
        settleTo(target, 0f)
        return true
    }

    /** 新按下：把停靠弹簧冻在当前位移（之后 [dragBy] 从这里继续）。 */
    fun stop() {
        val settlingActivity = activity as? SheetActivity.Settling ?: return
        settleJob?.cancel()
        settling = false
        overshoot = 0f
        activity = SheetActivity.Resting(settlingActivity.stop)
        held = stops[settlingActivity.stop.coerceIn(0, stops.lastIndex)] +
            settlingActivity.offset
    }

    /** 进出场：弹簧动画 [presentation]，播完才返回。 */
    suspend fun animatePresentation(target: Float, velocity: Float = 0f) {
        val launch = sheetLaunch(target - presentation, velocity, overshoots = false)
        var currentVelocity = launch.velocity
        var last = System.nanoTime()
        while (true) {
            var done = false
            withFrameNanos { frameTime ->
                val seconds = ((frameTime - last) / NANOS_PER_SECOND).toFloat()
                last = frameTime
                val spring = SheetSpring(
                    from = presentation,
                    to = target,
                    velocity = currentVelocity,
                    ratio = launch.ratio,
                    distanceTolerance = PresentationDistanceTolerance,
                    velocityTolerance = PresentationVelocityTolerance,
                )
                if (spring.isDone(seconds)) {
                    presentation = target
                    done = true
                } else {
                    presentation = spring.x(seconds)
                    currentVelocity = spring.velocity(seconds)
                }
            }
            if (done) return
        }
    }

    private fun closeAt(velocity: Float, extent: Float) {
        if (presentation >= 1f && height > stops.first() + EpsilonPx) {
            settleTo(0, 0f)
        } else {
            rest(0)
        }
        close(if (extent > 0f) velocity / extent else 0f)
    }

    private fun settleTo(index: Int, velocity: Float) {
        val target = stops[index.coerceIn(0, stops.lastIndex)]
        val offset = height - target
        if (abs(offset) < SettleDistanceTolerance && abs(velocity) < SettleVelocityTolerance) {
            rest(index)
            return
        }
        val launch = sheetLaunch(-offset, velocity, overshoots = true)
        activity = SheetActivity.Settling(index, offset, launch.velocity, launch.ratio)
        settleJob?.cancel()
        settleJob = scope.launch {
            var last = System.nanoTime()
            while (true) {
                var finished = false
                withFrameNanos { frameTime ->
                    val seconds = ((frameTime - last) / NANOS_PER_SECOND).toFloat()
                    last = frameTime
                    val current = activity as? SheetActivity.Settling
                    if (current == null) {
                        finished = true
                        return@withFrameNanos
                    }
                    val spring = SheetSpring(
                        from = current.offset,
                        to = 0f,
                        velocity = current.velocity,
                        ratio = current.ratio,
                    )
                    if (spring.isDone(seconds)) {
                        rest(current.stop)
                        finished = true
                    } else {
                        activity = current.copy(
                            offset = spring.offset(seconds),
                            velocity = spring.velocity(seconds),
                        )
                        applySettling(current.stop, (activity as SheetActivity.Settling).offset)
                    }
                }
                if (finished) return@launch
            }
        }
        settling = true
    }

    private fun rest(index: Int) {
        settleJob?.cancel()
        settling = false
        overshoot = 0f
        activity = SheetActivity.Resting(index)
        detent = if (index == 1) SheetDetent.Large else SheetDetent.Medium
        held = stops[index.coerceIn(0, stops.lastIndex)]
    }

    private fun hold(dragged: Boolean) {
        val current = activity
        if (current is SheetActivity.Holding && current.dragged == dragged) return
        settleJob?.cancel()
        settling = false
        val currentHeight = height
        activity = SheetActivity.Holding(
            height = currentHeight.coerceIn(stops.first(), stops.last()),
            overshoot = sheetOvershootOf(currentHeight - stops.last(), stretchExtent),
            dragged = dragged,
        )
        applyHolding(activity as SheetActivity.Holding)
    }

    private fun applyHolding(holding: SheetActivity.Holding) {
        held = holding.height.coerceIn(0f, stops.last())
        overshoot = holding.overshoot.coerceAtLeast(0f)
    }

    private fun applySettling(index: Int, offset: Float) {
        held = (stops[index.coerceIn(0, stops.lastIndex)] + offset).coerceAtLeast(0f)
        overshoot = 0f
    }

    private sealed interface SheetActivity {
        data class Resting(val stop: Int) : SheetActivity

        class Holding(
            var height: Float,
            var overshoot: Float,
            val dragged: Boolean,
        ) : SheetActivity

        data class Settling(
            val stop: Int,
            val offset: Float,
            val velocity: Float,
            val ratio: Float,
        ) : SheetActivity
    }
}

/**
 * 手势归属锁存（FlClash `_SheetContentDrag.startedAtEdge` / `_sheetHeld` 的 Compose 版）。
 *
 * nested scroll 没有「手势开始」信号，所以用两个可观测的事实锁存：
 * - **上拉**：`onPreScroll` 阶段 sheet 先抢——medium 段整段手势归 sheet（含越过 large
 *   的橡皮筋），下一次从 large 起手才归内容。
 * - **下拉**：内容先滚。本次手势**第一条**下拉事件里内容没吃掉位移 = 内容本来就在顶，
 *   这一整段手势归 sheet；否则整段都不动 sheet（复刻「拖到顶也不收起」）。
 *
 * 每次 DOWN 清空（[onPress]）。拿不到 DOWN 时退化成「上拉 sheet 优先、下拉内容优先」，
 * 不会崩，只是少了锁存。
 */
internal class SheetGestureLatch {
    internal enum class Owner { None, Content, Sheet }

    private var owner = Owner.None

    val sheetHeld: Boolean get() = owner == Owner.Sheet

    val contentOwns: Boolean get() = owner == Owner.Content

    fun claimSheet() {
        owner = Owner.Sheet
    }

    fun claimContent() {
        owner = Owner.Content
    }

    fun onPress() {
        owner = Owner.None
    }
}

/**
 * nested scroll 三向接线（ui-guidelines §4.4）：
 * - 上拉 → `onPreScroll`：medium 段 sheet 优先；large 段归内容。
 * - 下拉 → `onPostScroll`：内容优先；首次事件定归属（[SheetGestureLatch]）。
 * - 松手 → `onPostFling`：按投影收口。
 */
internal class SheetNestedScroll(
    private val model: SheetModel,
    private val latch: SheetGestureLatch,
) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
        if (available.y < 0f) {
            // 上拉（手指向上）：medium 段手势**一律归 sheet**——内容在 medium 里本就
            // 不该滚（视口被卡高夹住），先滚再展开的协调层已删；到 large 后归内容。
            if (model.detent == SheetDetent.Large) {
                latch.claimContent()
                return Offset.Zero
            }
            latch.claimSheet()
            return Offset(0f, -model.dragBy(-available.y))
        }
        // 下拉：只有本次手势已经归 sheet 时才在预消费阶段抢（复刻 `_sheetHeld`）。
        if (!latch.sheetHeld) return Offset.Zero
        return Offset(0f, -model.dragBy(-available.y))
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        if (latch.sheetHeld) return Offset(0f, -model.dragBy(-available.y))
        if (!latch.contentOwns) {
            // 本次手势第一条下拉事件：内容没吃掉 = 本来就在顶。
            if (consumed.y == 0f) latch.claimSheet() else latch.claimContent()
        }
        if (!latch.sheetHeld) return Offset.Zero
        return Offset(0f, -model.dragBy(-available.y))
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        // 轻滑直展：手势归 sheet 且上滑甩速过阈值 → 不投影、不比距离，直接展开到 large。
        // `onPostFling` 只拿内容甩完的余速，轻滑时衰减到翻不过中点，弹回 medium。
        if (latch.sheetHeld && model.detent == SheetDetent.Medium &&
            -available.y > SheetFlickExpandVelocity
        ) {
            model.settleToDetent(SheetDetent.Large)
            return available
        }
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        model.dragEnd(-available.y)
        return Velocity.Zero
    }
}

private const val NANOS_PER_SECOND = 1_000_000_000.0

/** 停靠收口：位移 0.5px / 速度 10px·s⁻¹ 以内算落定（FlClash `_settleTolerance`）。 */
private const val SettleDistanceTolerance = 0.5f
private const val SettleVelocityTolerance = 10f

/**
 * 轻滑直展阈值：手势归 sheet 时上滑速度超过它直接展开到 large，不看位移、不投影。
 * nested scroll 的 `onPostFling` 拿到的是内容甩完后的余速、卡片 `draggable` 又被投影
 * 系数打折——轻划一下两个路径都翻不过 medium↔large 中点，表现是「展开一点又弹回」。
 */
internal const val SheetFlickExpandVelocity = 600f

/** 进出场：更紧，必须精确落在 0 / 1 上，否则退场最后一帧会闪。 */
private const val PresentationDistanceTolerance = 0.001f
private const val PresentationVelocityTolerance = 0.02f
