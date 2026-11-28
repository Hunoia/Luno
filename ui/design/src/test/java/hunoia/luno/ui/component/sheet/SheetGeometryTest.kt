package hunoia.luno.ui.component.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 两段式 sheet 的几何与收口物理（ui-guidelines §4.4）：停靠点上限、单段判定、浮起 /
 * 缩放、橡皮筋、投影收口、弹簧闭式解。纯函数，JVM 单测覆盖。
 */
class SheetGeometryTest {
    private val screen = 800f
    private val topInset = 32f

    private fun caps(): SheetCaps = sheetCaps(
        screenHeightPx = screen,
        topInsetPx = topInset,
        bottomInsetPx = 0f,
        stretchExtentPx = 100f,
    )

    @Test
    fun `caps are 9 over 16 and 90 percent of the screen`() {
        val caps = caps()
        assertEquals(450f, caps.medium, 0.01f)
        assertEquals(720f, caps.large, 0.01f)
        assertEquals(768f, caps.available, 0.01f)
    }

    @Test
    fun `stretch is what is left above the tallest detent`() {
        // 800 - 32 = 768 可用，large 占 720，剩 48 给橡皮筋。
        assertEquals(48f, caps().stretch, 0.01f)
        // 余量多于 100dp 时夹到上限：高窗口不会拉出一大片。
        val tall = sheetCaps(
            screenHeightPx = 2000f,
            topInsetPx = 0f,
            bottomInsetPx = 0f,
            stretchExtentPx = 100f,
        )
        assertEquals(100f, tall.stretch, 0.01f)
        // 短窗口里 large 已经顶到可用高度：没有橡皮筋行程。
        val cramped = sheetCaps(
            screenHeightPx = 300f,
            topInsetPx = 32f,
            bottomInsetPx = 0f,
            stretchExtentPx = 100f,
        )
        assertEquals(0f, cramped.stretch, 0.01f)
    }

    @Test
    fun `keyboard clamps both caps above it`() {
        // 键盘 320：可用高度只剩 448，卡片停在键盘上沿。
        val caps = sheetCaps(
            screenHeightPx = screen,
            topInsetPx = topInset,
            bottomInsetPx = 320f,
            stretchExtentPx = 100f,
        )
        assertEquals(448f, caps.medium, 0.01f)
        assertEquals(448f, caps.large, 0.01f)
        assertEquals(0f, caps.span, 0.01f)
        assertEquals(0f, caps.stretch, 0.01f)
    }

    @Test
    fun `tiny window never produces negative caps`() {
        val caps = sheetCaps(
            screenHeightPx = 300f,
            topInsetPx = 32f,
            bottomInsetPx = 320f,
            stretchExtentPx = 100f,
        )
        assertEquals(0f, caps.medium, 0.01f)
        assertEquals(0f, caps.large, 0.01f)
        assertEquals(0f, caps.available, 0.01f)
    }

    @Test
    fun `short content is a single stop`() {
        val caps = caps()
        assertTrue(sheetSingle(cardHeightPx = 300f, caps))
        // 撑到中段上限 = 长内容：两段。
        assertFalse(sheetSingle(cardHeightPx = 450f, caps))
        assertFalse(sheetSingle(cardHeightPx = 600f, caps))
    }

    @Test
    fun `float progress is 1 at medium and 0 at large`() {
        val caps = SheetCaps(medium = 450f, large = 720f, available = 768f, stretch = 48f)
        assertEquals(1f, sheetFloatProgress(450f, caps), 0.001f)
        assertEquals(0f, sheetFloatProgress(720f, caps), 0.001f)
        assertEquals(0.5f, sheetFloatProgress(585f, caps), 0.001f)
        // 橡皮筋拉过 large：仍然是通栏。
        assertEquals(0f, sheetFloatProgress(760f, caps), 0.001f)
    }

    @Test
    fun `single stop is always a floating card`() {
        assertEquals(1f, sheetFloatProgress(448f, SheetCaps(448f, 448f, 448f, 0f)), 0.001f)
    }

    @Test
    fun `card scale insets both sides at medium`() {
        assertEquals(0.96f, sheetCardScale(float = 1f, widthPx = 400f, insetPx = 8f), 0.001f)
        assertEquals(1f, sheetCardScale(float = 0f, widthPx = 400f, insetPx = 8f), 0.001f)
        // 退化宽度不产生 NaN。
        assertEquals(1f, sheetCardScale(float = 1f, widthPx = 0f, insetPx = 8f), 0.001f)
    }

    @Test
    fun `rubber band resists more the further it is pulled`() {
        val extent = 48f
        // 单调递增，但有上限。
        val near = sheetRubberBand(overshootPx = 10f, extentPx = extent)
        val far = sheetRubberBand(overshootPx = 100f, extentPx = extent)
        assertTrue(near > 0f)
        assertTrue(far > near)
        assertTrue(far < extent)
        // 没拉 = 没位移。
        assertEquals(0f, sheetRubberBand(overshootPx = 0f, extentPx = extent), 0.001f)
        assertEquals(0f, sheetRubberBand(overshootPx = 10f, extentPx = 0f), 0.001f)
    }

    @Test
    fun `overshoot of inverts the rubber band so a grab does not jump`() {
        val extent = 48f
        for (overshoot in listOf(1f, 10f, 60f, 400f)) {
            val stretch = sheetRubberBand(overshoot, extent)
            assertEquals(overshoot, sheetOvershootOf(stretch, extent), 0.01f)
        }
        assertEquals(0f, sheetOvershootOf(stretchPx = 0f, extentPx = extent), 0.001f)
        assertEquals(0f, sheetOvershootOf(stretchPx = 10f, extentPx = 0f), 0.001f)
    }

    @Test
    fun `projection picks the nearest stop and closes when none is near`() {
        val stops = listOf(450f, 720f)
        // 停在 medium 附近：挑 medium。
        assertEquals(0, sheetProjectedStop(stops, projectedPx = 400f))
        // 甩过中点：挑 large。
        assertEquals(1, sheetProjectedStop(stops, projectedPx = 600f))
        // 离「关闭」（0）比两个停靠点都近：关闭。
        assertEquals(-1, sheetProjectedStop(stops, projectedPx = 100f))
        assertEquals(-1, sheetProjectedStop(stops, projectedPx = 0f))
    }

    @Test
    fun `launch drops a throw away from the target`() {
        // 朝反方向甩：直接丢掉初速，纯弹簧。
        val away = sheetLaunch(distancePx = 100f, velocityPx = -1000f, overshoots = true)
        assertEquals(0f, away.velocity, 0.001f)
        assertEquals(1f, away.ratio, 0.001f)
        // 静止松手：同样没有初速。
        assertEquals(0f, sheetLaunch(100f, 0f, overshoots = true).velocity, 0.001f)
    }

    @Test
    fun `launch keeps a moderate throw and overshoots with a softer ratio`() {
        val launch = sheetLaunch(distancePx = 100f, velocityPx = 1000f, overshoots = true)
        // 速度在「最狠」以下时原样保留。
        assertEquals(1000f, launch.velocity, 1f)
        // 收口用 0.8 阻尼比：冲过停靠点一点（iOS 同款）。
        assertEquals(0.8f, launch.ratio, 0.001f)
        // 进出场不冲过目标。
        assertEquals(1f, sheetLaunch(100f, 1000f, overshoots = false).ratio, 0.001f)
    }

    @Test
    fun `launch caps a violent throw at the hardest ratio`() {
        val launch = sheetLaunch(distancePx = 1f, velocityPx = 100_000f, overshoots = true)
        val omega = kotlin.math.sqrt(1000f / 3f)
        assertEquals(0.75f * omega * 1f, launch.velocity, 0.5f)
    }

    @Test
    fun `spring starts at the offset and lands exactly on target`() {
        val spring = SheetSpring(from = 100f, to = 0f, velocity = 0f, ratio = 1f)
        assertEquals(100f, spring.offset(0f), 0.001f)
        // 临界阻尼：位移单调衰减，最终精确落在 0。
        var previous = 100f
        var seconds = 0f
        while (seconds < 1f) {
            seconds += 0.016f
            val value = abs(spring.offset(seconds))
            assertTrue("offset should decay: $value > $previous", value <= previous + 0.001f)
            previous = value
        }
        assertTrue(spring.isDone(1f))
    }

    @Test
    fun `spring reports done only inside the tolerance`() {
        val spring = SheetSpring(
            from = 0f,
            to = 1f,
            velocity = 0f,
            ratio = 1f,
            distanceTolerance = 0.001f,
            velocityTolerance = 0.02f,
        )
        // 起点在 -1，远没有到。
        assertFalse(spring.isDone(0f))
        assertTrue(spring.isDone(2f))
    }
}
