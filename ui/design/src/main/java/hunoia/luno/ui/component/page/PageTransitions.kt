package hunoia.luno.ui.component.page

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import hunoia.luno.ui.theme.MotionTabSwitch
import hunoia.luno.ui.theme.pageSlideSpec

/**
 * 二级页 push 时被它盖住的页后撤的屏宽比例。
 *
 * FlClash 卡片路由是 0.3（`page_transition.dart` 的 `coveredSlide`）；这里收一半到 0.15，
 * 少一点「整页被推走」的感觉，仍足以让两页的层次可见（§5.1）。
 */
private const val CoveredSlideFraction = 0.15f

/**
 * 二级页 push：新页**整页从侧边滑入**。
 *
 * 与 [pagePushExit] 用**同一个** [pageSlideSpec]、同帧起跑——两页的相对位移才不会被
 * 「一页先跑完一页还在走」拆成两次动作（真机上就是「顿一下再跳」的观感）。
 */
fun pagePushEnter(direction: Float): EnterTransition = slideInHorizontally(animationSpec = pageSlideSpec()) { full ->
    (full * direction).toInt()
}

/**
 * 二级页 push：被盖住的列表页**反向后撤** [CoveredSlideFraction] 屏宽（与进场同一条弹簧，不是匀速）。
 *
 * 只是位移：不缩放、不变暗、不加圆角。起点是当前位（0 偏移），所以第一帧就是 0，
 * 不存在「从 15% 处起跳」。
 */
fun pagePushExit(direction: Float): ExitTransition = slideOutHorizontally(animationSpec = pageSlideSpec()) { full ->
    (-full * CoveredSlideFraction * direction).toInt()
}

/** 二级页 pop：下层列表页从后撤位滑回原位（[pagePushExit] 的逆过程）。 */
fun pagePopEnter(direction: Float): EnterTransition = slideInHorizontally(animationSpec = pageSlideSpec()) { full ->
    (-full * CoveredSlideFraction * direction).toInt()
}

/** 二级页 pop：当前页整页滑出（[pagePushEnter] 的逆过程）。 */
fun pagePopExit(direction: Float): ExitTransition = slideOutHorizontally(animationSpec = pageSlideSpec()) { full ->
    (full * direction).toInt()
}

/**
 * 覆盖式二级页 push（ui-guidelines §5.1）：被盖住的页**原地不动**，只让新页整页滑入盖上来。
 *
 * 用于「顺手瞥一眼」的轻入口（当前只有记账左滑进资产）：后撤位会带来「记账页被推走」的
 * 重量感，与左滑的动作意图不符。进场仍用 [pagePushEnter]（同一份 [pageSlideSpec]、同帧
 * 起跑），只有下层从后撤改为原位；pop 用 [pageCoverPopEnter] 严格反向。**覆盖边只有一条**，
 * 新增入口先扩这里并在 §5.1 登记，不得在目的地各自写 `ExitTransition.None`。
 */
fun pageCoverExit(): ExitTransition = ExitTransition.None

/**
 * 覆盖式二级页 pop：当前页整页滑出（[pagePushEnter] 的逆过程），下层原地待着不回位。
 */
fun pageCoverPopEnter(): EnterTransition = EnterTransition.None

/** 一级 tab 切换：**整屏慢慢滑过去**（新页全宽滑入、旧页全宽滑出），不做视差、不做淡入淡出。 */
fun tabSwitchEnter(direction: Float): EnterTransition = slideInHorizontally(tween(MotionTabSwitch, easing = FastOutSlowInEasing)) { full ->
    (full * direction).toInt()
}

/** tab 切换时旧页：与 [tabSwitchEnter] 同速反向滑出，像翻一整页。 */
fun tabSwitchExit(direction: Float): ExitTransition = slideOutHorizontally(tween(MotionTabSwitch, easing = FastOutSlowInEasing)) { full ->
    (-full * direction).toInt()
}

/**
 * 一级 tab 的切换轴向。
 *
 * 越界滑开 / 回原页走**纵向**：观感与「继续往那个方向滑」连续。其余切换（底栏、
 * 返回键回默认主页）仍是横向翻页。
 */
sealed interface TabSwitchAxis {
    data object Horizontal : TabSwitchAxis

    /**
     * 纵向翻页。[fromTop] 同时决定新页从哪进、旧页往哪出 —— 两者必须同向，
     * 让位比例不同就会看见两页内容叠在一起。
     */
    data class Vertical(val fromTop: Boolean) : TabSwitchAxis
}

/**
 * 纵向翻页的进场：**与 [tabSwitchEnter] 同一份时长、曲线、整页位移**，只换轴。
 *
 * 不复用 `pageSlideSpec()`：那是二级页 push 的弹簧，纵向套上去会像「页面被弹出去」；
 * 也不做二级页那套 15% 让位 —— 让位比例不同就是两页同时可见、内容叠在一起。
 */
fun tabSwitchEnterVertical(fromTop: Boolean): EnterTransition = slideInVertically(tween(MotionTabSwitch, easing = FastOutSlowInEasing)) { full ->
    if (fromTop) -full else full
}

/** 纵向翻页的出场：整页滑出，方向与进场同侧（[tabSwitchEnterVertical] 的镜像）。 */
fun tabSwitchExitVertical(fromTop: Boolean): ExitTransition = slideOutVertically(tween(MotionTabSwitch, easing = FastOutSlowInEasing)) { full ->
    if (fromTop) full else -full
}
