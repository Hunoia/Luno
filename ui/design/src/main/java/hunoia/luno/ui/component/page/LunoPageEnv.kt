package hunoia.luno.ui.component.page

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import hunoia.luno.ui.component.LunoTopBarScrollBehavior
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 页面骨架向内容层提供的唯一环境。
 *
 * 页面不再自己量顶栏 / 底栏、不再自己算 `contentPadding`：内容助手从这里读
 * [topPadding]（顶栏含状态栏让位后的实测高）与 [bottomPadding]（悬浮底栏实测高）。
 * [hazeState] 是整屏唯一的采样源，[nestedScrollConnection] 由顶栏收拢行为提供。
 */
data class LunoPageEnv(
    val topPadding: Dp = 0.dp,
    val bottomPadding: Dp = 0.dp,
    val hazeState: HazeState? = null,
    val nestedScrollConnection: NestedScrollConnection? = null,
    /** 顶栏滚动行为本体：需要「回到顶部自动展开」的滚动容器用它，不只用连接。 */
    val topBarBehavior: LunoTopBarScrollBehavior? = null,
    /** 有悬浮底栏时，内容底部留白由框架负责（底栏实测高 + 内容呼吸区）。 */
    val hasBottomBar: Boolean = false,
    /** 边缘继续滑打开页面的声明；null = 本页不接管。由滚动容器助手挂到列表上。 */
    val overscrollOpen: OverscrollOpenSpec? = null,
    /** 越界指示的共享状态：容器写、指示层读；null = 本页不画指示。 */
    val overscrollIndicator: OverscrollIndicatorState? = null,
)

/**
 * 把顶栏绑定到「内容位置」：进页 / 切 tab 先对齐一次，之后回到顶部才展开。
 *
 * [LunoPageList] / [LunoPageColumn] 已内建；`raw { }` 自持滚动的页面把自己的
 * [LazyListState] / [ScrollState] 传进来即可。
 * 收拢本身由 nestedScroll 的实际消费量驱动（中部滚动不弹开），这里只管两件事：
 * - 首次（进页 / 切到该 tab）按恢复的滚动位置对齐：中部就收拢，不要顶着展开态；
 * - 之后 `canScrollBackward` 变回 false（内容回顶）时平滑展开。
 */
@Composable
fun LunoPageEnv.bindTopBarExpand(listState: LazyListState) {
    val behavior = topBarBehavior ?: return
    LaunchedEffect(behavior, listState) {
        var synced = false
        snapshotFlow { listState.canScrollBackward }
            .distinctUntilChanged()
            .collect { canScrollBack ->
                if (!synced) {
                    // 首次 = 进页 / 切到该 tab：先按恢复的滚动位置对齐一次。
                    synced = true
                    behavior.syncToContent(atTop = !canScrollBack)
                } else if (!canScrollBack) {
                    behavior.expandFromTop()
                }
            }
    }
}

/**
 * 把顶栏绑定到「内容位置」的瀑布流版：与 [LazyListState] 版同语义（首帧对齐 + 回顶展开），
 * 供 `LazyVerticalStaggeredGrid` 自持滚动的页面使用。
 */
@Composable
fun LunoPageEnv.bindTopBarExpand(gridState: LazyStaggeredGridState) {
    val behavior = topBarBehavior ?: return
    LaunchedEffect(behavior, gridState) {
        var synced = false
        snapshotFlow { gridState.canScrollBackward }
            .distinctUntilChanged()
            .collect { canScrollBack ->
                if (!synced) {
                    synced = true
                    behavior.syncToContent(atTop = !canScrollBack)
                } else if (!canScrollBack) {
                    behavior.expandFromTop()
                }
            }
    }
}

/**
 * 把顶栏绑定到「内容位置」的 `column { }` 版：滚动容器是 [ScrollState]，没有
 * `canScrollBackward`，用 `value > 0` 判「不在顶部」——语义与 [LazyListState] 版一致
 * （首帧对齐 + 回顶平滑展开），甩动（惯性）回顶也展开。
 */
@Composable
fun LunoPageEnv.bindTopBarExpand(scrollState: ScrollState) {
    val behavior = topBarBehavior ?: return
    LaunchedEffect(behavior, scrollState) {
        var synced = false
        snapshotFlow { scrollState.value > 0 }
            .distinctUntilChanged()
            .collect { canScrollBack ->
                if (!synced) {
                    synced = true
                    behavior.syncToContent(atTop = !canScrollBack)
                } else if (!canScrollBack) {
                    behavior.expandFromTop()
                }
            }
    }
}

@PublishedApi
internal val LocalLunoPageEnv = compositionLocalOf<LunoPageEnv?> { null }
