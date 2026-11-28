package hunoia.luno.ui.component.overlay

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import hunoia.luno.ui.overlay.EdgeBar
import hunoia.luno.ui.overlay.EdgeBarEdge
import hunoia.luno.ui.overlay.EdgeBarLayout
import kotlin.math.min

/**
 * 面板开着时，手指离开「面板 ∪ 条体」多远才收起。条与面板之间本来就有 8dp 锚点间距，
 * 行缝只有 4dp；给 24dp 余量保证「在面板里滑动」永远不会被判成离开。
 */
private const val PanelSlopDp = 24f

/**
 * 工具条一次拖拽的结算结果：
 * - [Bar]：命中条上某格；
 * - [Overflow]：命中溢出面板某项；
 * - [Dismissed]：手指在「更多」上（或面板开着时落在面板外）松手 —— **只收起、不执行**，
 *   调用方不得把它当成「落空」去做默认动作（默认插入 / 默认复制）；
 * - [None]：完全落空（条体范围外松手，且从未碰过「更多」），调用方按自己的默认处理。
 */
sealed interface EdgeBarResolution {
    data class Bar(val index: Int) : EdgeBarResolution

    data class Overflow(val index: Int) : EdgeBarResolution

    data object Dismissed : EdgeBarResolution

    data object None : EdgeBarResolution
}

/**
 * 边缘动作条 + 溢出面板的共享状态机（ui-guidelines §4.2 / §4.4.1）。
 *
 * 三处共用：识屏长按幽灵卡、剪贴板部件拖拽、剪贴板页长按浮卡。只依赖
 * [EdgeBarLayout] 的纯几何，不认识具体动作与文案（槽内容由调用方提供）。
 *
 * 溢出规则：最多 [MaxSlots] 格；超过时前 [MaxSlots] - 1 格放动作，第 [MaxSlots] 格是
 * 「更多」。面板**只由停留展开**（手指停在「更多」上 280ms，由宿主组件计时），没有
 * 「抬手打开」这个态 —— 抬手只会收起，所以不存在「面板留着等点选」的半开状态。
 *
 * 收起有两条路，都不需要额外遮罩：
 * 1. 手指移回条上其它格 → 面板收起、那一格就地高亮（松手执行它）；
 * 2. 手指离开边缘带宽 → 面板与条一起收起，回到无工具条态。
 */
@Stable
class EdgeBarDragState {

    companion object {
        /** 动作条最多同时显示的格数（含第 5 格「更多」）。 */
        const val MaxSlots = 5
    }

    /** 条上可见格数（含「更多」）。0 = 未激活。 */
    var slotCount by mutableIntStateOf(0)
        private set

    /** 溢出面板里的动作数。 */
    var overflowCount by mutableIntStateOf(0)
        private set

    var screenPosition by mutableStateOf(Offset.Zero)
        private set

    var bar by mutableStateOf<EdgeBar?>(null)
        private set

    /** 条上当前格；溢出面板打开时不再更新。 */
    var activeIndex by mutableIntStateOf(-1)
        private set

    var overflowOpen by mutableStateOf(false)
        private set

    var overflowActiveIndex by mutableIntStateOf(-1)
        private set

    /** 溢出面板当前滚动量（px），由面板组件回写，用于命中换算。 */
    var overflowScrollPx by mutableFloatStateOf(0f)

    var overflowPanel by mutableStateOf<Rect?>(null)
        private set

    private var screenSize: IntSize = IntSize.Zero
    private var density: Float = 1f
    private var insets: EdgeBarLayout.Insets = EdgeBarLayout.Insets()
    private var edge: EdgeBarEdge? = null
    private var anchor: Offset? = null

    val active: Boolean get() = slotCount > 0

    /** 是否有溢出（第 5 格是「更多」）。 */
    val hasOverflow: Boolean get() = slotCount >= MaxSlots && overflowCount > 0

    /** 条上第几格是「更多」。 */
    val moreIndex: Int get() = if (hasOverflow) MaxSlots - 1 else -1

    fun setScreenMetrics(size: IntSize, density: Float, insets: EdgeBarLayout.Insets) {
        this.screenSize = size
        this.density = density
        this.insets = insets
        if (!overflowOpen) refreshBar()
    }

    /** 开始一次工具条：visible = 条上格数（调用方已按 4+更多 切好），overflow = 面板项数。 */
    fun begin(visible: Int, overflow: Int) {
        slotCount = visible.coerceIn(0, MaxSlots)
        overflowCount = overflow.coerceAtLeast(0)
        bar = null
        activeIndex = -1
        edge = null
        anchor = null
        closeOverflow(clearBar = false)
        refreshBar()
    }

    /** 只更新槽数（槽内容变化时用，不重置已有锚点）。 */
    fun setSlotCounts(visible: Int, overflow: Int) {
        val nextVisible = visible.coerceIn(0, MaxSlots)
        val nextOverflow = overflow.coerceAtLeast(0)
        if (nextVisible == slotCount && nextOverflow == overflowCount) return
        slotCount = nextVisible
        overflowCount = nextOverflow
        if (!overflowOpen) refreshBar()
    }

    /**
     * 拖拽中的手指位置：面板开着时只更新「指到哪一行」，并按需收起面板。
     *
     * 收起只认两件事：落在**条上其它格**（回到条体选那一格），或手指离开
     * 「面板 ∪ 条体」外扩 [PanelSlopDp] 的包络（回到屏幕中间之类）。
     * **不能**再看边缘带宽：侧边工具条的面板从 80dp 铺到 248dp，而带宽只有 96dp，
     * 手指一进面板就判成「离开边缘」，滑一次就误关（底部方向只是靠采样跳过行缝侥幸没踩到）。
     */
    fun move(position: Offset) {
        screenPosition = position
        if (!overflowOpen) {
            refreshBar()
            return
        }
        // 面板命中是连续的（行缝 / 内边距都归到最近一行），不会落空。
        val row = hitOverflow(position)
        if (row != null) {
            overflowActiveIndex = row
            return
        }
        overflowActiveIndex = -1
        val barHit = EdgeBarLayout.hit(bar, position)
        // 移回条上其它按钮：面板收起，回到条体（该格随即高亮，松手执行它）。
        if (barHit != null && barHit != moreIndex) {
            closeOverflow(clearBar = false)
            refreshBar()
            return
        }
        if (!insidePanelEnvelope(position)) {
            closeOverflow(clearBar = false)
            refreshBar()
        }
    }

    /** 手指是否还在「面板 ∪ 条体」外扩 [PanelSlopDp] 的范围内（收起的唯一几何条件）。 */
    private fun insidePanelEnvelope(position: Offset): Boolean {
        val slop = PanelSlopDp * density
        return overflowPanel?.inflate(slop)?.contains(position) == true ||
            bar?.bounds?.inflate(slop)?.contains(position) == true
    }

    /** 停留 280ms 后由宿主调用：展开可继续滑入的溢出面板。 */
    fun openOverflow() {
        if (overflowOpen || !hasOverflow) return
        val currentBar = bar ?: return
        if (screenSize.width <= 0 || screenSize.height <= 0) return
        overflowPanel = EdgeOverflowLayout.panel(
            bar = currentBar,
            moreIndex = moreIndex,
            count = overflowCount,
            screenSize = screenSize,
            density = density,
            insets = insets,
        ) ?: return
        overflowOpen = true
        overflowActiveIndex = -1
        overflowScrollPx = 0f
    }

    fun closeOverflow(clearBar: Boolean = true) {
        overflowOpen = false
        overflowActiveIndex = -1
        overflowPanel = null
        overflowScrollPx = 0f
        if (clearBar) {
            bar = null
            activeIndex = -1
            edge = null
            anchor = null
        }
    }

    /**
     * 松手结算：
     * - 面板开着 → 命中面板某行就执行，否则 [EdgeBarResolution.Dismissed]；
     * - 条上 → 命中动作格执行 / 命中「更多」只收起 / 落空 [EdgeBarResolution.None]。
     */
    fun resolve(position: Offset): EdgeBarResolution {
        screenPosition = position
        if (overflowOpen) {
            val index = hitOverflow(position)
            cancel()
            return if (index == null) EdgeBarResolution.Dismissed else EdgeBarResolution.Overflow(index)
        }
        val result = EdgeBarLayout.hit(bar, position)
        if (result == null) {
            cancel()
            return EdgeBarResolution.None
        }
        // 「更多」从不执行动作：停留不足就抬手 = 收起。
        // 注意先取 moreIndex：cancel() 会清零 slotCount，之后 hasOverflow 就不成立了。
        val more = moreIndex
        cancel()
        return if (result == more) EdgeBarResolution.Dismissed else EdgeBarResolution.Bar(result)
    }

    fun cancel() {
        closeOverflow(clearBar = false)
        slotCount = 0
        overflowCount = 0
        bar = null
        activeIndex = -1
        edge = null
        anchor = null
    }

    private fun hitOverflow(position: Offset): Int? {
        val panel = overflowPanel ?: return null
        return EdgeOverflowLayout.hit(panel, overflowCount, position, overflowScrollPx)
    }

    /** 手指是否还在某条边的带宽内（是则返回那条边）。 */
    private fun edgeForFinger(): EdgeBarEdge? {
        val size = screenSize
        if (size.width <= 0 || size.height <= 0) return null
        return EdgeBarLayout.edgeFor(
            finger = screenPosition,
            screenWidth = size.width.toFloat(),
            screenHeight = size.height.toFloat(),
            density = density,
            insets = insets,
        )
    }

    private fun refreshBar() {
        val size = screenSize
        if (size.width <= 0 || size.height <= 0 || slotCount <= 0 || overflowOpen) {
            if (!overflowOpen) bar = null
            return
        }
        val currentEdge = edgeForFinger()
        if (currentEdge == null) {
            bar = null
            activeIndex = -1
            edge = null
            anchor = null
            return
        }
        if (currentEdge != edge) {
            edge = currentEdge
            anchor = screenPosition
        }
        val axis = anchor?.let {
            if (currentEdge == EdgeBarEdge.LEFT || currentEdge == EdgeBarEdge.RIGHT) it.y else it.x
        }
        val next = EdgeBarLayout.bar(
            finger = screenPosition,
            screenWidth = size.width.toFloat(),
            screenHeight = size.height.toFloat(),
            count = slotCount,
            density = density,
            anchorAxis = axis,
            insets = insets,
        )
        bar = next
        activeIndex = EdgeBarLayout.hit(next, screenPosition) ?: -1
    }
}

/**
 * 溢出面板的纯几何（屏幕像素）。竖向短列表，贴在动作条内侧、围绕「更多」格摆放，
 * 超出屏高时由面板内部滚动（命中时扣 [scrollPx]）。
 */
object EdgeOverflowLayout {

    const val WidthDp = 168f
    const val RowHeightDp = 44f
    const val GapDp = 4f
    const val PaddingDp = 6f
    const val MarginDp = 8f
    const val AnchorGapDp = 8f

    fun panel(
        bar: EdgeBar,
        moreIndex: Int,
        count: Int,
        screenSize: IntSize,
        density: Float,
        insets: EdgeBarLayout.Insets = EdgeBarLayout.Insets(),
    ): Rect? {
        if (count <= 0 || screenSize.width <= 0 || screenSize.height <= 0) return null
        val width = WidthDp * density
        val row = RowHeightDp * density
        val gap = GapDp * density
        val pad = PaddingDp * density
        val margin = MarginDp * density
        val anchorGap = AnchorGapDp * density
        val naturalHeight = count * row + (count - 1) * gap + pad * 2
        val maxHeight = (screenSize.height - insets.top - insets.bottom - margin * 2).coerceAtLeast(row + pad * 2)
        val height = min(naturalHeight, maxHeight)
        val slot = bar.slots.getOrNull(moreIndex.coerceIn(0, (bar.slots.size - 1).coerceAtLeast(0)))
            ?: return null
        val (x, y) = when (bar.edge) {
            EdgeBarEdge.LEFT -> (bar.bounds.right + anchorGap) to (slot.center.y - height / 2f)
            EdgeBarEdge.RIGHT -> (bar.bounds.left - anchorGap - width) to (slot.center.y - height / 2f)
            EdgeBarEdge.TOP -> (slot.center.x - width / 2f) to (bar.bounds.bottom + anchorGap)
            EdgeBarEdge.BOTTOM -> (slot.center.x - width / 2f) to (bar.bounds.top - anchorGap - height)
        }
        val clampedX = x.coerceIn(
            (insets.left + margin),
            (screenSize.width - insets.right - margin - width).coerceAtLeast(insets.left + margin),
        )
        val clampedY = y.coerceIn(
            (insets.top + margin),
            (screenSize.height - insets.bottom - margin - height).coerceAtLeast(insets.top + margin),
        )
        return Rect(clampedX, clampedY, clampedX + width, clampedY + height)
    }

    fun hit(panel: Rect, count: Int, point: Offset, scrollPx: Float): Int? {
        if (count <= 0 || !panel.contains(point)) return null
        // 面板命中是连续的：只要点在面板矩形内就归到某一行。
        // 行缝（4dp）归上一行、顶部/底部内边距归首/末行、左右内边距不再算空 ——
        // 严格「行内才算」会让手指从「更多」水平滑进面板时（偶数条数时面板正中正好是行缝）
        // 一路落空，被调用方当成「离开边缘」把面板收掉。
        val densityIndependent = panel.width / WidthDp
        val pad = PaddingDp * densityIndependent
        val step = (RowHeightDp + GapDp) * densityIndependent
        val innerY = point.y - panel.top - pad + scrollPx
        return (innerY / step).toInt().coerceIn(0, count - 1)
    }

    /** 当前格中心相对面板顶的偏移（含内边距），供高亮定位与测试算行中心。 */
    fun rowTop(panel: Rect, index: Int, density: Float): Float = panel.top + PaddingDp * density + index * (RowHeightDp + GapDp) * density
}
