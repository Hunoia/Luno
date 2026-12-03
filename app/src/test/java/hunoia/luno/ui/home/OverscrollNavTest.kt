package hunoia.luno.ui.home

import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.OverscrollPageRule
import hunoia.luno.config.model.OverscrollPageSettings
import hunoia.luno.ui.component.page.OverscrollEdge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 越界滑动的落点判定：按页取规则、顶部越界回原页、其余按配置新开、目标为空 / 同页不动作。
 *
 * 关键约定：**回原页的手势统一是「顶部继续下滑」**，与当初从顶部还是底部滑进来无关。
 */
class OverscrollNavTest {

    /** 主页配了上下目标；习惯页什么都没配。 */
    private val settings = OverscrollPageSettings(
        rules = listOf(
            OverscrollPageRule(
                page = HomeTab.Home,
                top = HomeTab.Records,
                bottom = HomeTab.Settings,
            ),
        ),
    )

    @Test
    fun `该页没配目标不动作`() {
        assertNull(
            decideOverscroll(
                current = MainTab.Ledger,
                edge = OverscrollEdge.Top,
                settings = settings,
                nav = null,
            ),
        )
    }

    @Test
    fun `目标就是当前页不动作`() {
        assertNull(
            decideOverscroll(
                current = MainTab.Records,
                edge = OverscrollEdge.Top,
                settings = OverscrollPageSettings(
                    rules = listOf(OverscrollPageRule(page = HomeTab.Records, top = HomeTab.Records)),
                ),
                nav = null,
            ),
        )
    }

    @Test
    fun `同向越界新开并记下来路`() {
        val decision = decideOverscroll(
            current = MainTab.Home,
            edge = OverscrollEdge.Top,
            settings = settings,
            nav = null,
        )
        assertEquals(MainTab.Records, decision?.target)
        assertEquals(OverscrollEdge.Top, decision!!.edge)
        assertEquals(OverscrollNav(origin = MainTab.Home), decision.nextNav)
    }

    @Test
    fun `按当前页取规则 不是全局一对`() {
        val decision = decideOverscroll(
            current = MainTab.Ledger,
            edge = OverscrollEdge.Bottom,
            settings = settings,
            nav = null,
        )
        assertNull(decision)
    }

    @Test
    fun `顶部越界回原页`() {
        val decision = decideOverscroll(
            current = MainTab.Records,
            edge = OverscrollEdge.Top,
            settings = settings,
            nav = OverscrollNav(origin = MainTab.Home),
        )
        assertEquals(MainTab.Home, decision?.target)
        assertEquals(OverscrollEdge.Top, decision!!.edge)
        assertNull(decision.nextNav)
    }

    @Test
    fun `从底部滑进来的页也从顶部滑回`() {
        // 在主页从底部滑进设置；在设置页也是「顶部继续下滑」回主页，不需要滑到底部。
        val withSettings = OverscrollPageSettings(
            rules = listOf(OverscrollPageRule(page = HomeTab.Home, bottom = HomeTab.Settings)),
        )
        val opened = decideOverscroll(
            current = MainTab.Home,
            edge = OverscrollEdge.Bottom,
            settings = withSettings,
            nav = null,
        )
        assertEquals(MainTab.Settings, opened?.target)

        val back = decideOverscroll(
            current = MainTab.Settings,
            edge = OverscrollEdge.Top,
            settings = withSettings,
            nav = opened!!.nextNav,
        )
        assertEquals(MainTab.Home, back?.target)
        assertNull(back!!.nextNav)
    }

    @Test
    fun `回原页优先于本页配置`() {
        // Records 页底部配了设置页，但有来路时顶部越界仍然回 Home。
        val withRecords = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(
                    page = HomeTab.Records,
                    top = HomeTab.Ledger,
                    bottom = HomeTab.Settings,
                ),
            ),
        )
        val decision = decideOverscroll(
            current = MainTab.Records,
            edge = OverscrollEdge.Top,
            settings = withRecords,
            nav = OverscrollNav(origin = MainTab.Home),
        )
        assertEquals(MainTab.Home, decision?.target)
    }

    @Test
    fun `有来路时底部越界仍按配置新开`() {
        // 回原页只占顶部方向；底部方向继续按当前页配置走（可以连着滑开下一页）。
        val withRecords = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(page = HomeTab.Records, bottom = HomeTab.Settings),
            ),
        )
        val decision = decideOverscroll(
            current = MainTab.Records,
            edge = OverscrollEdge.Bottom,
            settings = withRecords,
            nav = OverscrollNav(origin = MainTab.Home),
        )
        assertEquals(MainTab.Settings, decision?.target)
        assertEquals(OverscrollNav(origin = MainTab.Records), decision!!.nextNav)
    }

    @Test
    fun `来路与当前页重合时不动作`() {
        // 状态过期（已回到来路页但没清来路）时不该再弹一次。
        assertNull(
            decideOverscroll(
                current = MainTab.Home,
                edge = OverscrollEdge.Top,
                settings = settings,
                nav = OverscrollNav(origin = MainTab.Home),
            ),
        )
    }

    @Test
    fun `空配置任何页都不动作`() {
        for (tab in MainTab.entries) {
            for (edge in OverscrollEdge.entries) {
                assertNull(
                    decideOverscroll(
                        current = tab,
                        edge = edge,
                        settings = OverscrollPageSettings(),
                        nav = null,
                    ),
                )
            }
        }
    }
}
