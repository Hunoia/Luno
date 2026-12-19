package hunoia.luno.home

import hunoia.luno.config.model.HomeDockTabs
import hunoia.luno.config.model.HomeTab
import hunoia.luno.ui.component.HomeDockSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主页外壳的选页规则（ui-guidelines §4.2）：
 * 底栏编排来自 [HomeDockTabs]，球显示/展开/回退都由当前页与 plan 推导。
 */
class HomeDockStateTest {
    private val defaultPlan = HomeDockTabs().toPlan()

    @Test
    fun `默认编排沿用原分组`() {
        assertEquals(
            listOf(MainTab.Home, MainTab.ActionLibrary, MainTab.Settings),
            defaultPlan.left,
        )
        assertEquals(
            listOf(MainTab.Ledger, MainTab.Todos, MainTab.Records),
            defaultPlan.right,
        )
        // 一级页已多于底栏容量（两组各 0–3）：笔记通过记录中心 / 底栏编排加入，默认落单。
        assertEquals(listOf(MainTab.Notes), defaultPlan.unassigned)
    }

    @Test
    fun `未分配页没有所属组`() {
        val plan = HomeDockPlan(
            left = listOf(MainTab.Home),
            right = listOf(MainTab.Ledger),
        )
        assertEquals(HomeDockSide.NAV, plan.sideOf(MainTab.Home))
        assertEquals(HomeDockSide.SECONDARY, plan.sideOf(MainTab.Ledger))
        assertNull(plan.sideOf(MainTab.Settings))
        assertTrue(MainTab.Settings in plan.unassigned)
    }

    @Test
    fun `收起球按当前页上次页第一页回退`() {
        assertEquals(
            MainTab.Home,
            collapsedBallTab(MainTab.Home, defaultPlan.left, MainTab.Settings),
        )
        assertEquals(
            MainTab.Settings,
            collapsedBallTab(MainTab.Ledger, defaultPlan.left, MainTab.Settings),
        )
        assertEquals(
            MainTab.Home,
            collapsedBallTab(MainTab.Ledger, defaultPlan.left, MainTab.Ledger),
        )
        assertNull(collapsedBallTab(MainTab.Home, emptyList(), MainTab.Home))
    }

    @Test
    fun `2 到 3 tab 组当前页在组内才展开`() {
        assertEquals(HomeDockSide.NAV, expandedSide(MainTab.Home, defaultPlan))
        assertEquals(HomeDockSide.SECONDARY, expandedSide(MainTab.Ledger, defaultPlan))
        assertNull(expandedSide(MainTab.Settings, HomeDockPlan(listOf(MainTab.Home), emptyList())))
    }

    @Test
    fun `单 tab 组永远不展开`() {
        val plan = HomeDockPlan(
            left = listOf(MainTab.Home),
            right = listOf(MainTab.Ledger, MainTab.Todos),
        )
        assertNull(expandedSide(MainTab.Home, plan))
        assertEquals(HomeDockSide.SECONDARY, expandedSide(MainTab.Todos, plan))
    }

    @Test
    fun `未分配页不展开`() {
        val plan = HomeDockPlan(
            left = listOf(MainTab.Home, MainTab.ActionLibrary),
            right = listOf(MainTab.Ledger, MainTab.Todos),
        )
        assertNull(expandedSide(MainTab.Settings, plan))
        assertNull(expandedSide(MainTab.Records, plan))
    }

    @Test
    fun `配置变更移出当前页后回默认主页或第一页`() {
        val plan = HomeDockPlan(
            left = listOf(MainTab.Ledger),
            right = listOf(MainTab.Todos),
        )
        assertEquals(MainTab.Todos, fallbackTab(plan, MainTab.Todos))
        assertEquals(MainTab.Ledger, fallbackTab(plan, MainTab.Settings))
    }

    @Test
    fun `只有配置变更移出才自动跳`() {
        val previous = setOf(MainTab.Home, MainTab.Ledger)
        val next = HomeDockPlan(listOf(MainTab.Ledger), emptyList())
        assertTrue(shouldJumpAfterArrangementChange(previous, next, MainTab.Home))
        assertFalse(shouldJumpAfterArrangementChange(previous, next, MainTab.Ledger))
        // 主动从「全部页面」打开的未分配页：旧集合里本来就没有它。
        assertFalse(shouldJumpAfterArrangementChange(previous, next, MainTab.Settings))
    }

    @Test
    fun `非主页 tab 按返回回配置主页`() {
        for (homeTab in MainTab.entries) {
            for (tab in MainTab.entries.filter { it != homeTab }) {
                assertEquals(
                    "home=$homeTab tab=$tab",
                    homeTab,
                    homeBackTargetTab(tab, overlayOpen = false, homeTab = homeTab),
                )
            }
        }
    }

    @Test
    fun `配置主页按返回不拦截`() {
        for (homeTab in MainTab.entries) {
            assertNull(homeBackTargetTab(homeTab, overlayOpen = false, homeTab = homeTab))
        }
    }

    @Test
    fun `弹层打开时返回先关弹层`() {
        assertNull(homeBackTargetTab(MainTab.Ledger, overlayOpen = true, homeTab = MainTab.Home))
        assertNull(homeBackTargetTab(MainTab.Settings, overlayOpen = true, homeTab = MainTab.Records))
    }

    @Test
    fun `越界滑开的页返回先回原页`() {
        // 从 Home 越界滑到 Records：返回回 Home，而不是回配置主页。
        assertEquals(
            MainTab.Home,
            homeBackTargetTab(
                MainTab.Records,
                overlayOpen = false,
                homeTab = MainTab.Settings,
                overscrollOrigin = MainTab.Home,
            ),
        )
    }

    @Test
    fun `弹层比越界来路优先`() {
        assertNull(
            homeBackTargetTab(
                MainTab.Records,
                overlayOpen = true,
                homeTab = MainTab.Home,
                overscrollOrigin = MainTab.Home,
            ),
        )
    }

    @Test
    fun `越界来路与当前页相同时按普通规则`() {
        // 过期状态：来路就是当前页时不该再弹一次，落到常规返回逻辑。
        assertEquals(
            MainTab.Home,
            homeBackTargetTab(
                MainTab.Records,
                overlayOpen = false,
                homeTab = MainTab.Home,
                overscrollOrigin = MainTab.Records,
            ),
        )
    }

    @Test
    fun `页内跳转打开的一级页返回先回来源页`() {
        // 记录中心笔记卡 → 笔记 tab：返回回记录页，而不是配置主页。
        assertEquals(
            MainTab.Records,
            homeBackTargetTab(
                MainTab.Notes,
                overlayOpen = false,
                homeTab = MainTab.Home,
                linkOrigin = MainTab.Records,
            ),
        )
        // 来源页恰好是配置主页时结果相同；来源页不是配置主页时不能被配置主页抢走。
        assertEquals(
            MainTab.Settings,
            homeBackTargetTab(
                MainTab.Notes,
                overlayOpen = false,
                homeTab = MainTab.Home,
                linkOrigin = MainTab.Settings,
            ),
        )
    }

    @Test
    fun `页内跳转来路比越界来路优先`() {
        // 从 Home 越界到 Records，再从记录中心笔记卡进 Notes：返回先回 Records（刚离开的页），
        // 再从 Records 返回才按越界来路回 Home。
        assertEquals(
            MainTab.Records,
            homeBackTargetTab(
                MainTab.Notes,
                overlayOpen = false,
                homeTab = MainTab.Settings,
                overscrollOrigin = MainTab.Home,
                linkOrigin = MainTab.Records,
            ),
        )
        assertEquals(
            MainTab.Home,
            homeBackTargetTab(
                MainTab.Records,
                overlayOpen = false,
                homeTab = MainTab.Settings,
                overscrollOrigin = MainTab.Home,
                linkOrigin = MainTab.Records,
            ),
        )
    }

    @Test
    fun `页内跳转来路与当前页相同时按普通规则`() {
        assertEquals(
            MainTab.Home,
            homeBackTargetTab(
                MainTab.Records,
                overlayOpen = false,
                homeTab = MainTab.Home,
                linkOrigin = MainTab.Records,
            ),
        )
    }

    @Test
    fun `弹层比页内跳转来路优先`() {
        assertNull(
            homeBackTargetTab(
                MainTab.Notes,
                overlayOpen = true,
                homeTab = MainTab.Home,
                linkOrigin = MainTab.Records,
            ),
        )
    }

    @Test
    fun `主页枚举与一级 tab 一一对应`() {
        for (tab in MainTab.entries) {
            assertEquals(tab, tab.toHomeTab().toMainTab())
        }
        for (homeTab in HomeTab.entries) {
            assertEquals(homeTab, homeTab.toMainTab().toHomeTab())
        }
    }
}
