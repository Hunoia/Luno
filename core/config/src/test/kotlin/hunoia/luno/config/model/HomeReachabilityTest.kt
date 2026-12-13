package hunoia.luno.config.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 必达页可达性：主页与设置必须能打开（ui-guidelines §4.2）。
 *
 * 判据不是普通闭包 —— **顶部入口只在没有越界来路时可用**（有来路的页顶部是回原页），
 * 所以只有底栏页能吃掉自己的 `top`，越界出去之后只能沿 `bottom` 继续走。
 */
class HomeReachabilityTest {

    private fun dock(vararg tabs: HomeTab) = HomeDockTabs(left = tabs.toList(), right = emptyList())

    private fun rules(vararg rules: OverscrollPageRule) = OverscrollPageSettings(rules = rules.toList())

    @Test
    fun `主页和设置都在底栏时天然满足`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings, HomeTab.Ledger)
        assertTrue(unreachableRequiredTabs(dock, OverscrollPageSettings()).isEmpty())
    }

    @Test
    fun `底栏满了六页时这六页全可达`() {
        // 一级页已多于底栏容量（每组 0–3）：满编排覆盖六页，落单页由越界入口或设置页兜底。
        val dock = HomeDockTabs(left = HomeTab.entries.take(3), right = HomeTab.entries.drop(3))
        val onDock = dock.sanitized().let { (it.left + it.right).toSet() }
        assertEquals(6, onDock.size)
        assertEquals(onDock, reachableTabs(dock, OverscrollPageSettings()))
    }

    @Test
    fun `未在底栏的设置靠底部入口可达`() {
        val dock = dock(HomeTab.Home, HomeTab.Records)
        val rules = rules(OverscrollPageRule(page = HomeTab.Records, bottom = HomeTab.Settings))
        assertTrue(unreachableRequiredTabs(dock, rules).isEmpty())
    }

    @Test
    fun `未在底栏的主页靠底栏页的顶部入口可达`() {
        // Settings 在底栏 → 它是干净节点，top 入口可用。
        val dock = dock(HomeTab.Settings, HomeTab.Ledger)
        val rules = rules(OverscrollPageRule(page = HomeTab.Settings, top = HomeTab.Home))
        assertTrue(unreachableRequiredTabs(dock, rules).isEmpty())
    }

    @Test
    fun `顶部入口在越界到达的页上被返回占用 不能继续延伸`() {
        // 底栏只有设置：设置.top → 记录 可达；到记录时来路是设置，记录的顶部只会回设置，
        // 所以 记录.top → 主页 实际走不到，主页不可达。
        val dock = dock(HomeTab.Settings)
        val rules = rules(
            OverscrollPageRule(page = HomeTab.Settings, top = HomeTab.Records),
            OverscrollPageRule(page = HomeTab.Records, top = HomeTab.Home),
        )
        assertEquals(setOf(HomeTab.Home), unreachableRequiredTabs(dock, rules))
    }

    @Test
    fun `底部链可以一直往下延伸`() {
        // 设置.bottom → 记录 → 主页：越界到达的页 top 失效，但 bottom 照常可用。
        val dock = dock(HomeTab.Settings)
        val rules = rules(
            OverscrollPageRule(page = HomeTab.Settings, bottom = HomeTab.Records),
            OverscrollPageRule(page = HomeTab.Records, bottom = HomeTab.Home),
        )
        assertTrue(unreachableRequiredTabs(dock, rules).isEmpty())
    }

    @Test
    fun `不可达页的入口不算路径`() {
        // 习惯不在底栏也没有入口：它配什么都救不了主页。
        val dock = dock(HomeTab.Settings)
        val rules = rules(OverscrollPageRule(page = HomeTab.Ledger, top = HomeTab.Home))
        assertEquals(setOf(HomeTab.Home), unreachableRequiredTabs(dock, rules))
    }

    @Test
    fun `自指规则不产生可达页`() {
        val dock = dock(HomeTab.ActionLibrary)
        val rules = rules(OverscrollPageRule(page = HomeTab.ActionLibrary, top = HomeTab.ActionLibrary))
        assertEquals(setOf(HomeTab.Home, HomeTab.Settings), unreachableRequiredTabs(dock, rules))
    }

    @Test
    fun `移除会让必达页打不开时被拒`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings)
        assertNull(dock.withoutTab(HomeTab.Home, OverscrollPageSettings()))
        assertNull(dock.withoutTab(HomeTab.Settings, OverscrollPageSettings()))
    }

    @Test
    fun `必达页还有别的入口时允许移除`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings, HomeTab.Records)
        val rules = rules(OverscrollPageRule(page = HomeTab.Records, bottom = HomeTab.Settings))
        assertEquals(
            listOf(HomeTab.Home, HomeTab.Records),
            dock.withoutTab(HomeTab.Settings, rules)?.left,
        )
    }

    @Test
    fun `非必达页随便移除`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings, HomeTab.Todos)
        assertEquals(listOf(HomeTab.Home, HomeTab.Settings), dock.withoutTab(HomeTab.Todos, OverscrollPageSettings())?.left)
    }

    @Test
    fun `移除底栏最后一页被拒`() {
        val dock = dock(HomeTab.Home)
        assertNull(dock.withoutTab(HomeTab.Home, OverscrollPageSettings()))
    }

    @Test
    fun `改入口会断开必达页时被拒`() {
        // 设置只在 记录.bottom 这一条入口上：把它改成别的页就不合法。
        val dock = dock(HomeTab.Home, HomeTab.Records)
        val rules = rules(OverscrollPageRule(page = HomeTab.Records, bottom = HomeTab.Settings))
        val settings = rules.ruleFor(HomeTab.Records)
        assertNull(
            rules.withRule(settings.copy(bottom = HomeTab.Todos), dock),
        )
        // 但补上另一条入口是允许的（同页只留一条规则，新值替换旧值）。
        assertEquals(
            HomeTab.Settings,
            rules.withRule(settings.copy(top = HomeTab.Settings), dock)
                ?.ruleFor(HomeTab.Records)?.top,
        )
    }

    @Test
    fun `必达页在底栏时改入口不受限`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings)
        val rules = rules(OverscrollPageRule(page = HomeTab.Home, bottom = HomeTab.Records))
        assertEquals(
            HomeTab.Ledger,
            rules.withRule(rules.ruleFor(HomeTab.Home).copy(bottom = HomeTab.Ledger), dock)
                ?.ruleFor(HomeTab.Home)?.bottom,
        )
    }

    @Test
    fun `存量非法配置下补入口会被放行`() {
        // 设置既不在底栏也没有入口：给它配一条入口是修复动作。
        val dock = dock(HomeTab.Home, HomeTab.Records)
        val settings = OverscrollPageSettings()
        assertFalse(unreachableRequiredTabs(dock, settings).isEmpty())
        assertEquals(
            HomeTab.Settings,
            settings.withRule(OverscrollPageRule(page = HomeTab.Home, bottom = HomeTab.Settings), dock)
                ?.ruleFor(HomeTab.Home)?.bottom,
        )
    }

    @Test
    fun `底栏满编排时只有落单的页无入口`() {
        val dock = HomeDockTabs(left = HomeTab.entries.take(3), right = HomeTab.entries.drop(3))
        assertEquals(listOf(HomeTab.Settings), pagesWithoutEntry(dock, OverscrollPageSettings()))
    }

    @Test
    fun `移出底栏且无越界路径的页算无入口`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings, HomeTab.Records)
        assertEquals(
            listOf(HomeTab.Ledger, HomeTab.Todos, HomeTab.Notes, HomeTab.ActionLibrary),
            pagesWithoutEntry(dock, OverscrollPageSettings()),
        )
    }

    @Test
    fun `有越界路径的页不算无入口`() {
        val dock = dock(HomeTab.Home, HomeTab.Settings, HomeTab.Records)
        val rules = rules(
            OverscrollPageRule(page = HomeTab.Records, bottom = HomeTab.Ledger),
            OverscrollPageRule(page = HomeTab.Ledger, bottom = HomeTab.Todos),
        )
        assertEquals(
            listOf(HomeTab.Notes, HomeTab.ActionLibrary),
            pagesWithoutEntry(dock, rules),
        )
    }

    @Test
    fun `非法配置下主页与设置也算无入口`() {
        // 主页 / 设置不可达时它们自己也在无入口列表里；UI 层会把设置自己滤掉
        // （设置页的入口救不了设置页自己）。
        val dock = dock(HomeTab.Records)
        assertEquals(
            listOf(
                HomeTab.Home,
                HomeTab.Ledger,
                HomeTab.Todos,
                HomeTab.Notes,
                HomeTab.ActionLibrary,
                HomeTab.Settings,
            ),
            pagesWithoutEntry(dock, OverscrollPageSettings()),
        )
    }

    @Test
    fun `合法的底栏与入口编排原样保留`() {
        val settings = AdvancedSettings()
        assertEquals(settings, settings.withValidHomeNavigation())
    }

    @Test
    fun `必达页不可达的编排读侧静默回默认`() {
        val settings =
            AdvancedSettings(
                homeDockTabs = dock(HomeTab.Records),
                overscrollPage = rules(OverscrollPageRule(page = HomeTab.Records, top = HomeTab.Todos)),
            )
        val fixed = settings.withValidHomeNavigation()
        assertEquals(HomeDockTabs(), fixed.homeDockTabs)
        assertEquals(OverscrollPageSettings(), fixed.overscrollPage)
    }
}
