package hunoia.luno.ui.component.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * 一级 tab 的切换容器：方向感知（序号变大从右进 / 变小从左进，RTL 镜像），
 * 走 [tabSwitchEnter] / [tabSwitchExit]（整屏慢慢滑过去 + 1/3 视差），不做尺寸过渡。
 *
 * [axis] 决定这一跳是横向翻页还是纵向滑入：越界滑开 / 回原页传 [TabSwitchAxis.Vertical]，
 * 页面从越界那一侧整页滑入，与「继续往那个方向滑」的手势连续。轴向由调用方按**本次切换的
 * 原因**决定，不由 tab 序号推导 —— 同一个 tab 既可能被横向翻到，也可能被越界滑进来。
 *
 * 只负责切页动画，不持有选中态：选中态仍由页面（如 HomeScreen 的 `mainTab`）持有。
 */
@Composable
fun <T> LunoTabPager(
    tabs: List<T>,
    selected: T,
    modifier: Modifier = Modifier,
    axis: TabSwitchAxis = TabSwitchAxis.Horizontal,
    content: @Composable (T) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    AnimatedContent(
        targetState = selected,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            when (axis) {
                is TabSwitchAxis.Vertical ->
                    tabSwitchEnterVertical(axis.fromTop) togetherWith
                        tabSwitchExitVertical(axis.fromTop)

                TabSwitchAxis.Horizontal -> {
                    val forward = tabs.indexOf(targetState) >= tabs.indexOf(initialState)
                    // RTL 下位移方向镜像（+1 恒为「从右侧进」的 LTR 语义）。
                    val direction = when {
                        rtl && forward -> -1f
                        rtl -> 1f
                        forward -> 1f
                        else -> -1f
                    }
                    tabSwitchEnter(direction) togetherWith tabSwitchExit(direction)
                }
            }
        },
        contentKey = { it },
        label = "lunoTabPager",
    ) { tab ->
        content(tab)
    }
}
