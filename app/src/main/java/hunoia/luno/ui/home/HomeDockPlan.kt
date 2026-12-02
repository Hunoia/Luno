package hunoia.luno.ui.home

import hunoia.luno.config.model.HomeDockTabs
import hunoia.luno.config.model.sanitized
import hunoia.luno.ui.component.HomeDockSide

/**
 * 主页底栏的可执行编排：把落盘的 [HomeDockTabs] 解析成两个一级 tab 列表。
 *
 * 只描述「哪一页在哪一组」；球显示哪一页、胶囊是否展开、当前页被移出后落到哪，
 * 都由下面的纯函数从当前页推导，避免在 Composable 里散落 if。
 */
data class HomeDockPlan(
    val left: List<MainTab>,
    val right: List<MainTab>,
) {
    val all: List<MainTab> = left + right
    private val assigned: Set<MainTab> = all.toSet()
    val unassigned: List<MainTab> = MainTab.entries.filterNot { it in assigned }

    fun contains(tab: MainTab): Boolean = tab in assigned

    fun sideOf(tab: MainTab): HomeDockSide? = when {
        tab in left -> HomeDockSide.NAV
        tab in right -> HomeDockSide.SECONDARY
        else -> null
    }
}

fun HomeDockTabs.toPlan(): HomeDockPlan {
    val clean = sanitized()
    return HomeDockPlan(
        left = clean.left.map { it.toMainTab() },
        right = clean.right.map { it.toMainTab() },
    )
}

/**
 * 收起球显示哪一页：组内当前页 → 该组上次停留页 → 组内第一页。
 *
 * 空组没有导航球（槽位改画「全部页面」球），返回 null。
 */
fun collapsedBallTab(
    current: MainTab,
    groupTabs: List<MainTab>,
    lastTabInGroup: MainTab,
): MainTab? {
    if (groupTabs.isEmpty()) return null
    if (current in groupTabs) return current
    if (lastTabInGroup in groupTabs) return lastTabInGroup
    return groupTabs.first()
}

/** 只有 2–3 个 tab 且当前页在本组时才展开；单 tab 组永远只是直切球。 */
fun expandedSide(current: MainTab, plan: HomeDockPlan): HomeDockSide? = when {
    current in plan.left && plan.left.size >= 2 -> HomeDockSide.NAV
    current in plan.right && plan.right.size >= 2 -> HomeDockSide.SECONDARY
    else -> null
}

/** 配置变更把当前页移出底栏后：优先回默认主页（若仍分配），否则回第一个已分配页。 */
fun fallbackTab(plan: HomeDockPlan, homeTab: MainTab): MainTab = if (plan.contains(homeTab)) homeTab else plan.all.firstOrNull() ?: MainTab.Home

/**
 * 只是「配置变更导致当前页被移出」才自动跳；用户从「全部页面」主动打开的未分配页
 * 不在旧分配集合里，不会被弹走。
 */
fun shouldJumpAfterArrangementChange(
    previousAssigned: Set<MainTab>,
    next: HomeDockPlan,
    current: MainTab,
): Boolean = current in previousAssigned && !next.contains(current)
