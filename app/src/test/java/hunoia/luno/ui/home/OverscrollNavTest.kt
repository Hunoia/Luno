package hunoia.luno.ui.home

import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.OverscrollPageRule
import hunoia.luno.config.model.OverscrollPageSettings
import hunoia.luno.ui.component.page.OverscrollEdge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 越界滑动的落点判定：按页取规则、反向回原页、同向新开、目标为空 / 同页不动作、只记一层。 */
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
                current = MainTab.Habits,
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
        assertEquals(OverscrollNav(origin = MainTab.Home, edge = OverscrollEdge.Top), decision.nextNav)
    }

    @Test
    fun `按当前页取规则 不是全局一对`() {
        // 习惯页没配，即使主页配了也不该被用到。
        val decision = decideOverscroll(
            current = MainTab.Habits,
            edge = OverscrollEdge.Bottom,
            settings = settings,
            nav = null,
        )
        assertNull(decision)
    }

    @Test
    fun `反向越界回原页并清空来路`() {
        val decision = decideOverscroll(
            current = MainTab.Records,
            edge = OverscrollEdge.Bottom,
            settings = settings,
            nav = OverscrollNav(origin = MainTab.Home, edge = OverscrollEdge.Top),
        )
        assertEquals(MainTab.Home, decision?.target)
        assertNull(decision!!.nextNav)
    }

    @Test
    fun `反向越界优先于配置的目标`() {
        // Records 页底部配了设置页，但在 Records 上反向滑应该回 Home，而不是再开设置页。
        val withRecords = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(
                    page = HomeTab.Records,
                    top = HomeTab.Habits,
                    bottom = HomeTab.Settings,
                ),
            ),
        )
        val decision = decideOverscroll(
            current = MainTab.Records,
            edge = OverscrollEdge.Bottom,
            settings = withRecords,
            nav = OverscrollNav(origin = MainTab.Home, edge = OverscrollEdge.Top),
        )
        assertEquals(MainTab.Home, decision?.target)
    }

    @Test
    fun `同向再次越界仍是新开 不叠栈`() {
        // 已经在 Records（从 Home 越界来的），再往同方向越界：仍按该页配置新开，
        // 来路换成「从 Records 出发」，不保留更早的 Home。
        val withRecords = OverscrollPageSettings(
            rules = listOf(
                OverscrollPageRule(page = HomeTab.Records, top = HomeTab.Habits),
            ),
        )
        val decision = decideOverscroll(
            current = MainTab.Records,
            edge = OverscrollEdge.Top,
            settings = withRecords,
            nav = OverscrollNav(origin = MainTab.Home, edge = OverscrollEdge.Top),
        )
        assertEquals(MainTab.Habits, decision?.target)
        assertEquals(OverscrollNav(origin = MainTab.Records, edge = OverscrollEdge.Top), decision!!.nextNav)
    }

    @Test
    fun `来路与当前页重合时反向不动作`() {
        // 状态过期（已回到来路页但没清 nav）时不该再弹一次。
        assertNull(
            decideOverscroll(
                current = MainTab.Home,
                edge = OverscrollEdge.Bottom,
                settings = settings,
                nav = OverscrollNav(origin = MainTab.Home, edge = OverscrollEdge.Top),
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
        assertTrue(true)
    }
}
