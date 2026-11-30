package hunoia.luno.ui.home

import hunoia.luno.config.model.HomeTab
import hunoia.luno.ui.component.HomeDockSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 主页外壳的选页规则（ui-guidelines §4.2）：
 * 两球都按各自组的「上次页」收起与落点；主页设置只决定启动与返回键落点。
 */
class HomeDockStateTest {
    @Test
    fun `六个页面分成两组`() {
        assertEquals(HomeDockSide.NAV, MainTab.Home.group)
        assertEquals(HomeDockSide.NAV, MainTab.ActionLibrary.group)
        assertEquals(HomeDockSide.NAV, MainTab.Settings.group)
        assertEquals(HomeDockSide.SECONDARY, MainTab.Habits.group)
        assertEquals(HomeDockSide.SECONDARY, MainTab.Todos.group)
        assertEquals(HomeDockSide.SECONDARY, MainTab.Records.group)
    }

    @Test
    fun `组内点球只展开，不改页`() {
        assertEquals(
            MainTab.ActionLibrary,
            collapsedBallTab(MainTab.ActionLibrary, HomeDockSide.NAV, MainTab.Home),
        )
        assertEquals(
            MainTab.Todos,
            collapsedBallTab(MainTab.Todos, HomeDockSide.SECONDARY, MainTab.Habits),
        )
    }

    @Test
    fun `组外点左球回上次导航页`() {
        assertEquals(
            MainTab.Settings,
            collapsedBallTab(MainTab.Habits, HomeDockSide.NAV, MainTab.Settings),
        )
        assertEquals(
            MainTab.ActionLibrary,
            collapsedBallTab(MainTab.Todos, HomeDockSide.NAV, MainTab.ActionLibrary),
        )
    }

    @Test
    fun `组外点中球回上次记录页`() {
        assertEquals(
            MainTab.Records,
            collapsedBallTab(MainTab.Home, HomeDockSide.SECONDARY, MainTab.Records),
        )
        assertEquals(
            MainTab.Todos,
            collapsedBallTab(MainTab.Settings, HomeDockSide.SECONDARY, MainTab.Todos),
        )
        assertEquals(
            MainTab.Habits,
            collapsedBallTab(MainTab.ActionLibrary, HomeDockSide.SECONDARY, MainTab.Habits),
        )
    }

    @Test
    fun `上次页不在本组时回默认页`() {
        assertEquals(
            MainTab.Home,
            collapsedBallTab(MainTab.Habits, HomeDockSide.NAV, MainTab.Records),
        )
        assertEquals(
            MainTab.Habits,
            collapsedBallTab(MainTab.Home, HomeDockSide.SECONDARY, MainTab.Settings),
        )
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
        assertNull(homeBackTargetTab(MainTab.Habits, overlayOpen = true, homeTab = MainTab.Home))
        assertNull(homeBackTargetTab(MainTab.Settings, overlayOpen = true, homeTab = MainTab.Records))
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
