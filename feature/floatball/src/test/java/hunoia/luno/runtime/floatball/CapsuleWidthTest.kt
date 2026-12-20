package hunoia.luno.runtime.floatball

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * 胶囊窗口宽度的唯一口径：窗口宽 = 画面宽 + 中侧余量，任何上限都必须把余量和
 * 屏缘留白先扣掉，窗口才不越出屏幕（见 [CapsuleWidths]）。
 *
 * 内容上限已改成**用户可调的最大宽度**（dp，按来源各一份，默认同值）：内容短仍贴内容，
 * 超过上限才省略 / 滚动；上限本身仍受「屏宽 − 余量 − 留白」硬夹。覆盖用户上限生效、
 * 硬上限优先、同朝向折叠 / 分屏 / 改显示大小后旧宽值落在新屏上这几种来源。
 */
class CapsuleWidthTest {

    private val density = 3.4f
    private val centerMargin = 16 * density.roundToInt() // 中侧余量 = 辉光出血（不撑横滑橡皮筋）
    private val edgeInset = CapsuleWidths.edgeInsetPx(density)
    private val userCap = 250 * density.roundToInt()
    private val narrowCap = 140 * density.roundToInt()

    private fun assertFits(screen: Int, surface: Int) {
        val window = CapsuleWidths.windowWidthPx(surface, centerMargin, screen)
        assertTrue("window=$window screen=$screen", window <= screen)
        assertTrue("window=$window", window >= 1)
    }

    @Test
    fun `user cap applies when it fits on screen`() {
        // 宽屏：用户上限（250dp）小于硬上限，按用户值封顶。
        val surface = CapsuleWidths.cappedSurfaceWidthPx(1200, centerMargin, edgeInset, userCap)
        assertEquals(userCap, surface)
        assertFits(1200, surface)
    }

    @Test
    fun `screen hard bound wins over user cap`() {
        // 窄屏：硬上限（屏宽 − 余量 − 留白）小于用户上限，必须按硬上限收窄。
        for (screen in 480..900 step 60) {
            val surface = CapsuleWidths.cappedSurfaceWidthPx(screen, centerMargin, edgeInset, userCap)
            val hard = CapsuleWidths.maxSurfaceWidthPx(screen, centerMargin, edgeInset)
            assertTrue("surface=$surface hard=$hard screen=$screen", surface <= hard)
            assertFits(screen, surface)
        }
    }

    @Test
    fun `smaller user cap narrows the capsule`() {
        // 用户调小（140dp）时按用户值走，不被硬上限抬高。
        val surface = CapsuleWidths.cappedSurfaceWidthPx(1200, centerMargin, edgeInset, narrowCap)
        assertEquals(narrowCap, surface)
    }

    @Test
    fun `same-orientation display shrink clamps to new screen`() {
        // 旧屏 1200px 按用户上限算出 850px 内容宽，折叠到 600px 后必须重算且不越屏。
        val oldSurface = CapsuleWidths.cappedSurfaceWidthPx(1200, centerMargin, edgeInset, userCap)
        assertFits(1200, oldSurface)
        val newSurface = CapsuleWidths.cappedSurfaceWidthPx(600, centerMargin, edgeInset, userCap)
        assertTrue("newSurface=$newSurface", newSurface <= oldSurface)
        assertFits(600, newSurface)
    }

    @Test
    fun `window width hard clamp`() {
        // 旧宽 1007px 落在 600px 新屏：夹到 600，画面同步收窄。
        val clamped = CapsuleWidths.windowWidthPx(720, centerMargin, 600)
        assertEquals(600, clamped)
    }

    @Test
    fun `degenerate tiny screen stays positive`() {
        val surface = CapsuleWidths.cappedSurfaceWidthPx(200, centerMargin, edgeInset, userCap)
        assertTrue(surface >= 1)
        assertFits(200, surface)
    }

    @Test
    fun `notification surface width follows projected rows`() {
        // 分组折叠：组头窄，窗口收到最长行宽（这里 80 > 球宽 56）。
        assertEquals(80, CapsuleWidths.notificationSurfaceWidthPx(listOf(80, 80), rowHeightPx = 56))
        // 展开后成员更宽：跟随最宽行。
        assertEquals(240, CapsuleWidths.notificationSurfaceWidthPx(listOf(80, 240), rowHeightPx = 56))
        // 不能比收起圆还窄。
        assertEquals(56, CapsuleWidths.notificationSurfaceWidthPx(listOf(40, 40), rowHeightPx = 56))
        // 空行集合：回落到球宽。
        assertEquals(56, CapsuleWidths.notificationSurfaceWidthPx(emptyList(), rowHeightPx = 56))
    }

    @Test
    fun `row width caps content but keeps decoration`() {
        // 组头 / 通知行：装饰宽（图标+间距+内距）不可压，文本列夹到整行上限内。
        assertEquals(80, CapsuleWidths.cappedRowWidthPx(contentWidthPx = 40, decorationPx = 40, maxRowWidthPx = 200))
        assertEquals(200, CapsuleWidths.cappedRowWidthPx(contentWidthPx = 300, decorationPx = 40, maxRowWidthPx = 200))
        // 上限比装饰还窄时仍只保留装饰宽，不出现负文本宽。
        assertEquals(40, CapsuleWidths.cappedRowWidthPx(contentWidthPx = 30, decorationPx = 40, maxRowWidthPx = 20))
    }

    @Test
    fun `raising user cap widens long content but never widens short content`() {
        // 结果胶囊锁死的根因：行宽从被窗口夹过的实测宽反推，上限放大也放不宽。
        // 正确的口径是「无约束内容宽 + 上限」——下面钉死这条纯函数语义，防回归。
        val decoration = 40
        val capSmall = CapsuleWidths.cappedSurfaceWidthPx(1200, centerMargin, edgeInset, 140 * density.roundToInt())
        val capLarge = CapsuleWidths.cappedSurfaceWidthPx(1200, centerMargin, edgeInset, 400 * density.roundToInt())
        val longContent = capLarge + 120
        // 长内容：行宽跟着上限走，上限变大 → 行宽变大。
        val longSmall = CapsuleWidths.cappedRowWidthPx(longContent, decoration, capSmall)
        val longLarge = CapsuleWidths.cappedRowWidthPx(longContent, decoration, capLarge)
        assertEquals(capSmall, longSmall)
        assertEquals(capLarge, longLarge)
        assertTrue("longLarge=$longLarge longSmall=$longSmall", longLarge > longSmall)
        // 短内容：上限变化不改变行宽（仍贴内容）。
        val shortContent = 30
        assertEquals(
            CapsuleWidths.cappedRowWidthPx(shortContent, decoration, capSmall),
            CapsuleWidths.cappedRowWidthPx(shortContent, decoration, capLarge),
        )
    }
}
