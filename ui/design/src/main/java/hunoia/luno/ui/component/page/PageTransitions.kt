package hunoia.luno.ui.component.page

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import hunoia.luno.ui.theme.MotionPageSlideSettle
import hunoia.luno.ui.theme.MotionTabSwitch
import hunoia.luno.ui.theme.pageSlideSpec
import kotlinx.coroutines.delay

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

/** 一级 tab 切换：**整屏慢慢滑过去**（新页全宽滑入、旧页全宽滑出），不做视差、不做淡入淡出。 */
fun tabSwitchEnter(direction: Float): EnterTransition = slideInHorizontally(tween(MotionTabSwitch, easing = FastOutSlowInEasing)) { full ->
    (full * direction).toInt()
}

/** tab 切换时旧页：与 [tabSwitchEnter] 同速反向滑出，像翻一整页。 */
fun tabSwitchExit(direction: Float): ExitTransition = slideOutHorizontally(tween(MotionTabSwitch, easing = FastOutSlowInEasing)) { full ->
    (-full * direction).toInt()
}

/**
 * 页面进场的「内容切换保护」：目的页滑入的这段时间里，**不许把加载态整块换成内容**。
 *
 * 异步列表（冻结页、最近应用黑名单、动作库条目）常常在滑入途中才拿到数据；那一帧要一次
 * 组合十几行（分组头、吸顶节、图标请求），滑入就被垫成「卡一下」。这里在进场窗口内冻结
 * 加载开关：进页时就在加载 → 继续显示加载态，滑入停下（[MotionPageSlideSettle]）后再按真实
 * 状态切换。进页时本来就有内容的页面不受影响（不会平白闪一下加载态）。
 *
 * 只在**进页确实在加载**时才延迟：数据在首帧之前就位（有进程缓存）的页面一秒都不等；
 * 进场之后的状态变化（刷新、搜索）一律立即生效。
 */
@Composable
fun entranceSettledLoading(loading: Boolean): Boolean {
    // 进页首帧的加载态：无 key 的 remember，只取第一次组合的值。
    val loadingAtEntry = remember { loading }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(MotionPageSlideSettle.toLong())
        settled = true
    }
    return if (!settled && loadingAtEntry) true else loading
}
