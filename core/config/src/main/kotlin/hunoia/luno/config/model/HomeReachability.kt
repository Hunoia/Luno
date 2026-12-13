package hunoia.luno.config.model

/**
 * 必达页：删掉访问路径就会让用户彻底进不去的那几页。
 *
 * 只保主页与设置 —— 主页是返回键与「当前页被移出底栏」的落点，设置是全部配置的唯一入口。
 * 其余四个一级页允许被移出底栏且没有越界入口，代价由用户自己承担（ui-guidelines §4.2）。
 */
val RequiredTabs: Set<HomeTab> = setOf(HomeTab.Home, HomeTab.Settings)

/**
 * 从底栏出发，用户**实际**能走到的页面集合。
 *
 * 不能简单地对「底栏页 + 所有越界目标」做普通闭包：**顶部入口只在没有越界来路时可用**
 * （有来路的页顶部是回原页，见 `decideOverscroll`）。所以
 *
 * - 底栏页 = 干净节点：`top` / `bottom` 两个入口都能走；
 * - 越界到达的页 = 带上来路：只有 `bottom` 能继续延伸，`top` 只会回到来路（已经可达）。
 *
 * 例：底栏只有设置，`设置.top → 记录`、`记录.top → 主页`。到记录时的来路是设置，
 * 记录的顶部是回设置，所以**主页不可达** —— 普通闭包会误判成可达。
 *
 * 规则先过 [OverscrollPageSettings.sanitized]：自指已清成 `null`，不会假装提供了路径。
 */
fun reachableTabs(
    dock: HomeDockTabs,
    overscroll: OverscrollPageSettings,
): Set<HomeTab> {
    val clean = dock.sanitized()
    val onDock = (clean.left + clean.right).toSet()
    val rules = overscroll.sanitized().rules.associateBy { it.page }
    val reached = LinkedHashSet<HomeTab>(onDock)
    val queue = ArrayDeque(onDock)
    while (queue.isNotEmpty()) {
        val page = queue.removeFirst()
        val rule = rules[page] ?: continue
        val targets = if (page in onDock) {
            listOfNotNull(rule.top, rule.bottom)
        } else {
            listOfNotNull(rule.bottom)
        }
        targets.forEach { target ->
            if (reached.add(target)) queue.addLast(target)
        }
    }
    return reached
}

/** 必达页里哪些已经不可达；空集 = 编排合法。 */
fun unreachableRequiredTabs(
    dock: HomeDockTabs,
    overscroll: OverscrollPageSettings,
): Set<HomeTab> = RequiredTabs - reachableTabs(dock, overscroll)

/**
 * 不在底栏、也没有越界路径的页：只剩「设置 → 功能」组这一个入口。
 *
 * 设置页里的这个入口**救不了设置页自己**——它住在设置页里，设置页打不开时它也跟着消失。
 * 所以「主页 / 设置必达」那条约束仍然成立，不能拿它当绕过。
 */
fun pagesWithoutEntry(
    dock: HomeDockTabs,
    overscroll: OverscrollPageSettings,
): List<HomeTab> = HomeTab.entries.filterNot { it in reachableTabs(dock, overscroll) }

/**
 * 从底栏移除一页；会让必达页失去入口（或把底栏清空）时返回 `null`。
 *
 * 调用方据此禁用「移除」——不允许在设置里点出一个打不开主页 / 设置的编排。
 * 不在底栏的页是无操作，原样返回。
 */
fun HomeDockTabs.withoutTab(
    tab: HomeTab,
    overscroll: OverscrollPageSettings,
): HomeDockTabs? {
    val clean = sanitized()
    val candidate = when (tab) {
        in clean.left -> clean.copy(left = clean.left - tab)
        in clean.right -> clean.copy(right = clean.right - tab)
        else -> return clean
    }
    // 底栏不能清空：读侧对「两组都空」会回落到默认六页，那不是用户要的结果。
    if (candidate.left.isEmpty() && candidate.right.isEmpty()) return null
    return candidate.takeIf { unreachableRequiredTabs(it, overscroll).isEmpty() }
}

/**
 * 写入一条越界规则（覆盖同页旧规则）；会把必达页的入口断掉时返回 `null`。
 *
 * 反过来也成立：存量非法编排下，恰好补上缺失入口的那一次修改会被放行。
 */
fun OverscrollPageSettings.withRule(
    rule: OverscrollPageRule,
    dock: HomeDockTabs,
): OverscrollPageSettings? {
    val next = OverscrollPageSettings(
        rules = rules.filterNot { it.page == rule.page } + rule,
    ).sanitized()
    return next.takeIf { unreachableRequiredTabs(dock, it).isEmpty() }
}

/**
 * 读侧修复：旧备份 / 手改造成的「必达页不可达」编排静默回默认分组，不把非法状态带进 UI。
 *
 * 合法编排原样返回（只做 sanitize，不写回）；非法编排整组丢掉，避免在设置页再提示用户修。
 */
fun AdvancedSettings.withValidHomeNavigation(): AdvancedSettings {
    val dock = homeDockTabs.sanitized()
    val overscroll = overscrollPage.sanitized()
    if (unreachableRequiredTabs(dock, overscroll).isNotEmpty()) {
        return copy(homeDockTabs = HomeDockTabs(), overscrollPage = OverscrollPageSettings())
    }
    return if (dock == homeDockTabs && overscroll == overscrollPage) this else copy(homeDockTabs = dock, overscrollPage = overscroll)
}
