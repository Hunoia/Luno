package hunoia.luno.ui.home

import hunoia.luno.config.model.OverscrollPageSettings
import hunoia.luno.config.model.ruleFor
import hunoia.luno.ui.component.page.OverscrollEdge

/**
 * 「从哪一页越界滑过来的」：只记一层，够滑回去，不做真导航栈。
 *
 * 只记一层是刻意的：越界打开是「顺手瞥一眼」，不是逐级深入；记成栈会让返回路径
 * 与底栏 / 返回键的语义打架，而用户真正想要的只是「退回来处」。
 *
 * **不记方向**：回原页的手势与动画都统一从顶部（见 [decideOverscroll]），
 * 记方向只会让「从底部滑进来的页要它从顶部滑回去」这种约定多一个分支。
 */
data class OverscrollNav(
    val origin: MainTab,
)

/**
 * 一次越界滑动的结算结果。
 *
 * [edge] 只对**新开**有意义（决定新页从哪一侧滑入）；回原页统一从顶部，不看这个字段。
 */
data class OverscrollDecision(
    val target: MainTab,
    val edge: OverscrollEdge,
    /** 结算后新的越界来路；回原页时清空。 */
    val nextNav: OverscrollNav?,
)

/**
 * 越界滑动该去哪：**顶部越界优先回原页**，其余按当前页配置新开。
 *
 * 回原页的手势统一是「在顶部继续下滑」，与当初从顶部还是底部滑进来无关 ——
 * 动画也从顶部进来，手势与动画必须同向，否则「统一从顶部」只是画面上的说法。
 *
 * 返回 null = 不动作（目标为空、目标就是当前页、或来路已失效）。
 */
fun decideOverscroll(
    current: MainTab,
    edge: OverscrollEdge,
    settings: OverscrollPageSettings,
    nav: OverscrollNav?,
): OverscrollDecision? {
    // 有来路 + 顶部越界 = 回原页。来路与当前页重合说明状态已经过期，不动作。
    if (nav != null && edge == OverscrollEdge.Top) {
        if (nav.origin == current) return null
        return OverscrollDecision(
            target = nav.origin,
            edge = OverscrollEdge.Top,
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
        nextNav = OverscrollNav(origin = current),
    )
}
