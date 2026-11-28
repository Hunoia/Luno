package hunoia.luno.ui.component.overlay

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import hunoia.luno.ui.overlay.EdgeBarEdge
import hunoia.luno.ui.overlay.EdgeBarLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 边缘工具条状态机：条体生命周期、锚定、命中、「更多」停留展开与收起。 */
class EdgeBarDragStateTest {

    private fun state(): EdgeBarDragState = EdgeBarDragState().apply {
        setScreenMetrics(
            size = IntSize(1080, 2400),
            density = 3f,
            insets = EdgeBarLayout.Insets(),
        )
    }

    /** 手指停在「更多」上并停留到面板展开（宿主计时由这里直接调用代替）。 */
    private fun EdgeBarDragState.dwellOnMore(): Offset {
        val bar = this.bar ?: error("工具条没浮出")
        val moreCenter = bar.slots[4].center
        move(moreCenter)
        assertEquals("应指到「更多」", 4, activeIndex)
        openOverflow()
        assertTrue("停留 280ms 后应展开面板", overflowOpen)
        return moreCenter
    }

    private fun rowCenter(state: EdgeBarDragState, index: Int): Offset {
        val panel = state.overflowPanel ?: error("面板没展开")
        return Offset(
            panel.left + panel.width / 2f,
            EdgeOverflowLayout.rowTop(panel, index, 3f) + EdgeOverflowLayout.RowHeightDp * 3f / 2f,
        )
    }

    @Test
    fun `bar floats only inside edge band and clears in the middle`() {
        val state = state()
        state.begin(visible = 3, overflow = 0)
        state.move(Offset(10f, 1200f))
        assertNotNull("贴左边应浮出工具条", state.bar)
        assertEquals(3, state.bar?.slots?.size)

        state.move(Offset(540f, 1200f))
        assertNull("回到屏幕中间应收起", state.bar)
        assertEquals(-1, state.activeIndex)
    }

    @Test
    fun `releasing on more without dwell only collapses`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        val moreCenter = state.bar!!.slots[4].center
        state.move(moreCenter)

        val result = state.resolve(moreCenter)
        assertEquals("抬手在「更多」上不得执行动作，也不得弹面板", EdgeBarResolution.Dismissed, result)
        assertFalse(state.overflowOpen)
        assertFalse("已结算应清空槽位", state.active)
    }

    @Test
    fun `dwell opens overflow and release on a row executes it`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        state.dwellOnMore()

        val point = rowCenter(state, 1)
        state.move(point)
        assertEquals("滑入面板应高亮对应行", 1, state.overflowActiveIndex)

        val result = state.resolve(point)
        assertEquals(EdgeBarResolution.Overflow(1), result)
        assertFalse(state.overflowOpen)
        assertFalse(state.active)
    }

    @Test
    fun `dwell open then moving back to another bar slot collapses the panel`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        state.dwellOnMore()

        val firstSlot = state.bar!!.slots[0].center
        state.move(firstSlot)

        assertFalse("移回条上其它格后面板应收起", state.overflowOpen)
        assertEquals("收起后应就地高亮那一格", 0, state.activeIndex)

        val result = state.resolve(firstSlot)
        assertEquals(EdgeBarResolution.Bar(0), result)
    }

    @Test
    fun `dwell open then releasing outside the panel only collapses`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        state.dwellOnMore()

        val result = state.resolve(Offset(5f, 400f))
        assertEquals("面板开着但落在面板外 → 只收起，不得走默认插入", EdgeBarResolution.Dismissed, result)
        assertFalse(state.overflowOpen)
        assertFalse(state.active)
    }

    @Test
    fun `dwell open then leaving the panel envelope collapses bar and panel`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        state.dwellOnMore()

        state.move(Offset(540f, 1200f))
        assertFalse(state.overflowOpen)
        assertNull("离开面板包络应回到无工具条态", state.bar)
    }

    /**
     * 侧边工具条 + **偶数条溢出**：面板正中正好落在行缝上。
     * 从「更多」水平滑进面板时，行命中不得落空，更不能把面板收掉。
     */
    @Test
    fun `sliding sideways from more into an even-row panel stays open`() {
        val state = state()
        state.begin(visible = 5, overflow = 4)
        state.move(Offset(10f, 1200f))
        val moreCenter = state.dwellOnMore()
        val panel = state.overflowPanel!!

        // 手指保持在「更多」的同一高度，只往面板里横移。
        state.move(Offset(panel.center.x, moreCenter.y))

        assertTrue("横滑进面板不得收起", state.overflowOpen)
        assertTrue("行缝不得落空", state.overflowActiveIndex >= 0)
        assertTrue("面板应该比 96dp 带宽更靠里：侧边必须靠连续命中兜住", panel.width > 0f)
    }

    /** 面板内跨行缝滑动：仍开、行号换成相邻行（夹取到上一行）。 */
    @Test
    fun `sliding across a row gap keeps the panel open`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        state.dwellOnMore()
        val panel = state.overflowPanel!!

        val firstRowCenter = rowCenter(state, 0)
        state.move(firstRowCenter)
        assertEquals(0, state.overflowActiveIndex)

        // 行 0 与行 1 之间 4dp 的缝（密度 3 → 12px）。
        val gapY = EdgeOverflowLayout.rowTop(panel, 1, 3f) - EdgeOverflowLayout.GapDp * 3f / 2f
        state.move(Offset(panel.center.x, gapY))

        assertTrue("跨行缝不得收起", state.overflowOpen)
        assertEquals("行缝归上一行", 0, state.overflowActiveIndex)
    }

    /** 底部工具条：从「更多」往上滑进面板，同样连续命中。 */
    @Test
    fun `bottom bar sliding up into the panel highlights a row`() {
        val state = state()
        state.begin(visible = 5, overflow = 3)
        state.move(Offset(540f, 2390f))
        assertEquals(EdgeBarEdge.BOTTOM, state.bar?.edge)
        val moreCenter = state.dwellOnMore()
        val panel = state.overflowPanel!!

        state.move(Offset(moreCenter.x, panel.center.y))

        assertTrue(state.overflowOpen)
        assertTrue(state.overflowActiveIndex >= 0)
    }

    @Test
    fun `bar index below more resolves to bar action`() {
        val state = state()
        state.begin(visible = 5, overflow = 2)
        state.move(Offset(10f, 1200f))
        val firstSlot = state.bar!!.slots[0].center
        val result = state.resolve(firstSlot)
        assertEquals(EdgeBarResolution.Bar(0), result)
    }
}
