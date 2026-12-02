package hunoia.luno.ui.home

import hunoia.luno.config.model.OverscrollPageSettings
import hunoia.luno.config.model.ruleFor
import hunoia.luno.ui.component.page.OverscrollEdge

/**
 * 「从哪个方向、从哪一页越界打开的」：只记一层，够反向滑回去，不做真导航栈。
 *
 * 只记一层是刻意的：越界打开是「顺手瞥一眼」，不是逐级深入；记成栈会让返回路径
 * 与底栏 / 返回键的语义打架，而用户真正想要的只是「退回来处」。
 */
data class OverscrollNav(
    val origin: MainTab,
    val edge: OverscrollEdge,
)

/**
 * 一次越界滑动的结算结果。
 *
 * [edge] 是**打开方向**（决定新页从哪一侧滑入）。回原页时动画统一从顶部，不看这个字段。
 */
data class OverscrollDecision(
    val target: MainTab,
    val edge: OverscrollEdge,
    /** 结算后新的越界来路；回原页时清空。 */
    val nextNav: OverscrollNav?,
)

/**
 * 越界滑动该去哪：反向越界优先回原页，否则按配置新开。
 *
 * 返回 null = 不动作（目标为空、目标就是当前页、或反向越界但来路已失效）。
 * 纯函数：导航状态由调用方持有，这里只算落点，便于单测覆盖全部分支。
 */
fun decideOverscroll(
    current: MainTab,
    edge: OverscrollEdge,
    settings: OverscrollPageSettings,
    nav: OverscrollNav?,
): OverscrollDecision? {
    // 反向越界 = 回原页。来路与当前页重合说明状态已经过期，不动作。
    if (nav != null && edge != nav.edge) {
        if (nav.origin == current) return null
        return OverscrollDecision(
            target = nav.origin,
            edge = nav.edge,
            nextNav = null,
        )
    }
    val rule = settings.ruleFor(current.toHomeTab())
    val target = when (edge) {
        OverscrollEdge.Top -> rule.top
        OverscrollEdge.Bottom -> rule.bottom
    }?.toMainTab() ?: return null
    if (target == current) return null
    return OverscrollDecision(
        target = target,
        edge = edge,
        nextNav = OverscrollNav(origin = current, edge = edge),
    )
}
