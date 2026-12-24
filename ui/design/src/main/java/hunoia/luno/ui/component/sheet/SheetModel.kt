package hunoia.luno.ui.component.sheet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
     * 键盘高度（px）——只参与**绘制层**的抬升，**不进布局**。
     *
     * 为什么是普通字段而不是快照状态：它在 [dragBy] / [dragEnd] 里读，一旦是快照状态就会把
     * 每一帧的 IME 动画变成重排。抬升量按「键盘底 − 导航栏」算，上限由调用方夹在「卡片顶
     * 不钻进状态栏」。绘制层读它 + 乘 `unfloat` 见 `LunoSheet` 的 `graphicsLayer`。
     */
    var keyboardPx: Float = 0f
        private set

    /**
     * 键盘抬升量（px）：**快速弹簧追随实时 [keyboardPx]**，`LunoSheet` 的
     * `graphicsLayer.translationY` 读它把卡片抬到键盘上沿。
     *
     * 为什么是弹簧、而不是直通 [keyboardPx]：MIUI **收**键盘的 inset 行为不一致——有时逐帧
     * 动画下滑（直通跟得同步），有时**瞬移**（`px` 一帧跳 0，直通会让卡片瞬间砸回原位 =
     * 卡一下）。快速弹簧对平滑输入紧跟（滞后小、与键盘同步起降），对瞬移跳变抹成短滑落
     * （不砸）。
     *
     * 为什么不用 `imeVisible` 布尔门控：布尔要等 inset **完全归 0** 才翻 false，用它驱动会让
     * sheet 比键盘晚 ~300ms 才开始降（实测键盘 220ms 滑完、sheet 才起步）——「键盘先收、
     * sheet 才弹下来」。追随实时 inset 没有这个门控延迟，键盘一开始动 sheet 就跟着动。
     *
     * 读在 `graphicsLayer` 只让图层绘制失效，不重测 / 重排；scale 另在绘制层冻结（见
     * `LunoSheet`），所以弹起 / 收起都只剩这条刚性平移通道，选区手柄不被拖。
     */
    val keyboardLift: Float get() = keyboardLiftAnimatable.value

    /** 追随 [keyboardPx] 的快速弹簧（单实例，目标变就换目标、从当前值继续追）。 */
    private val keyboardLiftAnimatable = Animatable(0f)

    /**
     * 键盘抬升会话的峰值（px）：`updateKeyboard` 里只涨不跌，键盘彻底收起后清零。
     * 收起时 [keyboardLift] 从峰值落回 0，reshape = lift/峰值 由此从 1 连续降到 0。
     */
    var keyboardLiftBase: Float = 0f
        private set

    /**
     * 抬升弹簧是否还在动（弹起 / 收起途中 true，落定 false）。驱动 sheet 在 reshape 动画期间
     * **隐藏选区手柄**：卡片此时逐帧缩放（transformOrigin 在底边），选区手柄按窗口坐标单独
     * 定位、每帧随图层变换重算 → 抖 / 闪。藏掉、稳定恢复。光标不藏（画在输入框自己的 canvas
     * 里，随图层平滑缩放，不抖）。在 `animateKeyboardLiftTo` 里弹簧一动就置 true（同步、早于
     * 首个 inset 帧的重组）。读在组合期（提供 CompositionLocal），故是快照状态。
     */
    var keyboardLiftAnimating by mutableStateOf(false)
        private set

    /**
     * 是否隐藏选区手柄（光标不受影响）：**动画中或键盘不在场就藏**，只在「键盘到位、弹簧
     * 落定」后显示。
     *
     * - `keyboardLiftAnimating`：弹起 / 收起动画中 → 藏（scale 逐帧动会拖着手柄抖）。
     * - `keyboardPx <= 0`：键盘还没起（点击那一刻首个 inset 帧未到）也藏 → 消除「点击先显示
     *   1-2 帧再隐藏」的空窗。
     * 键盘到位、弹簧落定后两者皆否 → 显示。
     */
    val keyboardHandlesHidden: Boolean get() = keyboardLiftAnimating || keyboardPx <= 0f

    /**
     * 键盘 reshape 进度：0 = 浮卡宽（无键盘），1 = 通栏全宽（键盘在场）。
     *
     * = [keyboardLift] / [keyboardLiftBase]，随抬升弹簧**两侧都连续**变：
     * - **收起**：base 冻在峰值、lift 从峰值落回 0 → reshape 从 1 **连续降到 0**，「两侧缩窄」
     *   与下降同一个弹簧驱动、同步跑（瞬切会让缩窄拖到落定才 pop、和下降脱节）。
     * - **弹起**：base 随会话新高涨、lift 追着涨 → reshape 从 0 连续升到 1，卡片两侧随键盘
     *   上滑同步展开。scale 逐帧动会拖得选区手柄抖，靠动画期间**隐藏手柄**
     *   （见 [keyboardHandlesHidden]）解决；光标保留可见。
     */
    val keyboardReshape: Float
        get() {
            if (keyboardLiftBase <= 0f) return 0f
            return (keyboardLift / keyboardLiftBase).coerceIn(0f, 1f)
        }

    /** 卡片可用高度（屏高扣掉状态栏 / 顶边距 / 导航栏）：绘制层夹抬升量用。 */
    val available: Float get() = caps.available

    private var activity: SheetActivity = SheetActivity.Resting(0)
    private var settleJob: Job? = null

    /**
     * 进出场弹簧的**唯一写者**：`presentation` 同一时刻只允许一条帧循环写。
     *
     * 两条 [runPresentationSpring]（进场 / 退场 / 回弹）并发时，各自每帧都拿**共享**的
     * `presentation` 当起点、朝相反方向推进，净增量在约 0.46 处互相抵消，两条弹簧都永远
     * 不 `isDone`：卡片半开卡死，`closing` 已为 true，遮罩点击 / 返回键 / 下拉全变成空操作，
     * 全屏 Dialog 把整页吞住。所以任何新动画都必须先取消旧动画；
     * [presentationGeneration] 是双保险——被取消的循环即使还有一帧在途，也不许再写。
     */
    private var presentationJob: Job? = null
    private var presentationGeneration = 0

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
        // 追会话峰值（只涨不跌）：reshape = lift/峰值 两侧都连续（弹起展开、收起缩窄）。
        if (next > keyboardLiftBase) keyboardLiftBase = next
        animateKeyboardLiftTo(next)
    }

    /**
     * 抬升走快速弹簧追实时 inset（见 [keyboardLift] 的注释）。目标逐帧变（IME 动画）时反复
     * 调用只是换弹簧目标、从当前值继续追，不叠多个动画；瞬移跳变被弹簧抹成短滑落。
     *
     * 弹簧一动就同步置 [keyboardLiftAnimating] = true（早于首个 inset 帧的重组，从点击那一帧
     * 就隐藏指示器、不留「先显示再隐藏」空窗）、落定回 false。目标 == 当前值时早退、不动标志
     * （静止打字不误藏）。
     */
    private fun animateKeyboardLiftTo(target: Float) {
        if (keyboardLiftAnimatable.value == target) return
        keyboardLiftAnimating = true
        scope.launch {
            keyboardLiftAnimatable.animateTo(
                target,
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 1000f,
                ),
            )
            keyboardLiftAnimating = false
            if (target == 0f) keyboardLiftBase = 0f
        }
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
        // 短内容收成单段后不存在 large 停靠点：detent 必须同步回 medium，否则返回键
        // 判断 detent == Large → settleToDetent(Medium) 会被 single 短路吞掉。
        if (single) detent = SheetDetent.Medium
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

    /**
     * 进场：落到 [target]（内容太短时退化成 medium），并从当前位移弹到 1。
     *
     * 调用方先 `await` 一帧再调（§5.1），所以卡片第一帧是 `presentation = 0`。
     * `closing` 之后不再起播：否则进场会把刚起的退场顶掉，退场永远播不完。
     */
    fun open(target: SheetDetent) {
        if (closing) return
        rest(if (target == SheetDetent.Large && !single) 1 else 0)
        launchPresentation(1f)
    }

    /** 回到 medium（返回键两段的第一段 / 手柄点按）。 */
    fun settleToDetent(target: SheetDetent) {
        if (single || closing) return
        settleTo(if (target == SheetDetent.Large) 1 else 0, 0f)
    }

    /** 手柄点按：medium ↔ large。 */
    fun toggleDetent() {
        if (single || closing) return
        settleTo(if (detent == SheetDetent.Large) 0 else 1, 0f)
    }

    /** 开始关闭：播退场，播完由宿主拆窗（`presentation` 到 0 时）。 */
    fun close(velocity: Float = 0f) {
        if (closing) return
        closing = true
        settleJob?.cancel()
        // 取消在途的进场 / 回弹：退场必须是 `presentation` 的唯一写者。
        launchPresentation(0f, velocity)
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
                // 回弹也是一条 `presentation` 弹簧：走同一入口，取消可能还在跑的进场动画。
                launchPresentation(1f, if (extent > 0f) velocity / extent else 0f)
            }

            else -> settleTo(target, velocity)
        }
    }

    /** 鼠标滚轮：一次滚动翻一段（正数 = 下一段更高），返回是否真的动了。 */
    fun settleTowards(direction: Float): Boolean {
        if (closing || direction == 0f || stops.lastIndex == 0) return false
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

    /** 新按下：把停靠弹簧冻在当前位移（之后 [dragBy] 从这里继续）。closing 后不再改模型。 */
    fun stop() {
        if (closing) return
        val settlingActivity = activity as? SheetActivity.Settling ?: return
        settleJob?.cancel()
        overshoot = 0f
        activity = SheetActivity.Resting(settlingActivity.stop)
        held = stops[settlingActivity.stop.coerceIn(0, stops.lastIndex)] +
            settlingActivity.offset
    }

    /** 取消在途的进出场弹簧（新动画 / 手指接管 / 关闭）。 */
    private fun cancelPresentation() {
        presentationJob?.cancel()
        presentationJob = null
        presentationGeneration++
    }

    /**
     * 起播一条新的进出场弹簧：**后来者取消前者**，保证 `presentation` 只有一个写者
     * （见 [presentationJob] 的注释）。
     */
    private fun launchPresentation(target: Float, velocity: Float = 0f) {
        cancelPresentation()
        val generation = presentationGeneration
        presentationJob = scope.launch { runPresentationSpring(target, velocity, generation) }
    }

    /**
     * 进出场：弹簧动画 [presentation]，播完才返回。
     *
     * 只允许经 [launchPresentation] 起播。每帧先核对 [generation]：对不上说明已被更新的
     * 动画 / 手指接管取消，立刻退出，不再写 `presentation`。
     */
    private suspend fun runPresentationSpring(target: Float, velocity: Float, generation: Int) {
        val launch = sheetLaunch(target - presentation, velocity, overshoots = false)
        var currentVelocity = launch.velocity
        // 首帧只记时基：dt 一律取**相邻帧**的差。用 `System.nanoTime()` 当初值时，起播
        // 到首帧之间的调度延迟会算进第一帧（卡顿时卡片会跳一格），也依赖帧时钟与
        // `nanoTime` 同一时基（单测的帧钟不保证）。
        var last = 0L
        while (true) {
            var done = false
            withFrameNanos { frameTime ->
                if (generation != presentationGeneration) return@withFrameNanos
                if (last == 0L) {
                    last = frameTime
                    return@withFrameNanos
                }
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
            if (generation != presentationGeneration || done) return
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
        // detent 立刻设成**目标**停靠点，不等弹簧落定：nested-scroll 路由（onPreScroll /
        // onPreFling）靠它判断「正朝哪」——medium 上滑展开的弹簧还在跑时，下一次上滑就该归
        // 内容（detent 已是 Large），而不是又被判成 Medium 段喂给 sheet。语义从「已落在哪」
        // 变成「正朝哪 / 已落在哪」，对所有消费者（路由 / 返回键两段 / 顶栏手柄）都更对。
        detent = if (index == 1) SheetDetent.Large else SheetDetent.Medium
        val offset = height - target
        if (abs(offset) < SettleDistanceTolerance && abs(velocity) < SettleVelocityTolerance) {
            rest(index)
            return
        }
        val launch = sheetLaunch(-offset, velocity, overshoots = true)
        activity = SheetActivity.Settling(index, offset, launch.velocity, launch.ratio)
        settleJob?.cancel()
        settleJob = scope.launch {
            // 首帧只记时基，理由同 [runPresentationSpring]。
            var last = 0L
            while (true) {
                var finished = false
                withFrameNanos { frameTime ->
                    if (last == 0L) {
                        last = frameTime
                        return@withFrameNanos
                    }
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
    }

    private fun rest(index: Int) {
        settleJob?.cancel()
        overshoot = 0f
        activity = SheetActivity.Resting(index)
        detent = if (index == 1) SheetDetent.Large else SheetDetent.Medium
        held = stops[index.coerceIn(0, stops.lastIndex)]
    }

    private fun hold(dragged: Boolean) {
        val current = activity
        if (current is SheetActivity.Holding && current.dragged == dragged) return
        // 手指开始拖 = 接管位移：掐掉在途的进场 / 回弹弹簧，否则它每帧还会把 `presentation`
        // 推向 1，和 [dragBy] 抢同一个值（卡片在手指下自己往上跳）。
        // `dragged = false` 只来自 [dragEnd] 的 closing 分支，**不能**取消退场。
        if (dragged) cancelPresentation()
        settleJob?.cancel()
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
