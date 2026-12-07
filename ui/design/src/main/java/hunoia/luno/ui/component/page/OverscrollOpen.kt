package hunoia.luno.ui.component.page

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.OverscrollHintThreshold
import hunoia.luno.ui.theme.OverscrollOpenThreshold
import hunoia.luno.ui.theme.OverscrollShortPageFactor
import kotlin.math.abs

/** 越界方向：顶部（内容已到顶后继续下滑）/ 底部（已到底后继续上滑）。 */
enum class OverscrollEdge { Top, Bottom }

/** 越界指示要显示的目标页：图标 + 标题，由页面给出（组件层不认识一级 tab 枚举）。 */
@Immutable
data class OverscrollHint(
    val icon: LunoIcon,
    val label: String,
)

/**
 * 页面声明「边缘继续滑要做什么」。
 *
 * [hintOf] 返回 null = 这个方向不接管（没配目标 / 目标就是当前页）：既不画指示也不跳页。
 * 阈值、手势、指示的几何都由 [rememberOverscrollOpen] 统一实现（ui-guidelines §3.2），
 * 页面不得自建 `NestedScrollConnection`。
 */
@Immutable
class OverscrollOpenSpec(
    val hintOf: (OverscrollEdge) -> OverscrollHint?,
    val onOpen: (OverscrollEdge) -> Unit,
)

/** 越界指示的视觉状态：由滚动容器写，由指示层读。 */
@Stable
class OverscrollIndicatorState {
    /** 0..1：0 = 还没到起算点（不画），1 = 已越过触发阈值。 */
    var progress by mutableFloatStateOf(0f)
        internal set

    /** 当前越界方向；null = 不在越界中。 */
    var edge by mutableStateOf<OverscrollEdge?>(null)
        internal set

    /** 已越过触发阈值：松手就进。 */
    var armed by mutableStateOf(false)
        internal set

    /** 当前方向对应的目标页；null 时不画指示。 */
    var hint by mutableStateOf<OverscrollHint?>(null)
        internal set

    internal fun reset() {
        progress = 0f
        edge = null
        armed = false
        hint = null
    }
}

/**
 * 越界累积判定：只累积、只更新指示，**松手才结算**。
 *
 * 判据全部来自嵌套滚动的消费量 / 未消费量：
 * - 内容真被滚动了（`consumedY != 0`）→ 离开边缘，指示收回、重新计；
 * - 到边后剩下的 `availableY` 才是越界距离，中部拖动它恒为 0，天然不累积；
 * - 越过触发阈值只是「武装」（指示变实），`onRelease` 才真正跳页 ——
 *   否则指示刚浮现页面就被换掉，看起来像误触；
 * - 内容不满一屏时阈值翻 [OverscrollShortPageFactor] 倍（见 `onScroll`）。
 */
internal class OverscrollOpenState(
    private val hintThresholdPx: Float,
    private val openThresholdPx: Float,
    private val indicator: OverscrollIndicatorState,
    private val hintOf: (OverscrollEdge) -> OverscrollHint?,
    private val onCommit: (OverscrollEdge) -> Unit,
) {
    private var accumulated = 0f
    private var edge: OverscrollEdge? = null
    private var armed = false

    fun onScroll(
        consumedY: Float,
        availableY: Float,
        scrollable: Boolean,
    ) {
        // 内容真的滚动了 = 已经离开边缘，指示收回、重新计。
        if (consumedY != 0f) {
            clear()
            return
        }
        // 列表静止时的重复回调（available 恒 0）不该把已有指示清掉。
        if (availableY == 0f) return

        if (accumulated != 0f && (accumulated > 0f) != (availableY > 0f)) accumulated = 0f
        accumulated += availableY
        val direction = if (accumulated > 0f) OverscrollEdge.Top else OverscrollEdge.Bottom
        // 该方向没配目标：整条不接管，也不画指示。
        val hint = hintOf(direction)
        if (hint == null) {
            clear()
            return
        }
        // 内容不满一屏时每次拖动都是越界，没有「正常滚动」做对照，所以要求拖得更远才武装；
        // 指示层照常浮出，用户看得见松手会发生什么，误触代价只是「看到提示再拖回去」。
        val openThreshold = if (scrollable) {
            openThresholdPx
        } else {
            openThresholdPx * OverscrollShortPageFactor
        }
        val distance = abs(accumulated)
        edge = direction
        armed = distance >= openThreshold
        // 起算点之前不出指示：贴边回弹是常态，一碰就浮一个胶囊会非常吵。
        val span = (openThreshold - hintThresholdPx).coerceAtLeast(1f)
        indicator.progress = ((distance - hintThresholdPx) / span).coerceIn(0f, 1f)
        indicator.edge = direction
        indicator.armed = armed
        indicator.hint = hint
    }

    /** 松手 / 惯性开始：武装了才提交，否则只收回指示。 */
    fun onRelease() {
        val committed = edge?.takeIf { armed }
        clear()
        committed?.let(onCommit)
    }

    private fun clear() {
        accumulated = 0f
        edge = null
        armed = false
        indicator.reset()
    }
}

/**
 * 越界连接：只认手指拖动，**惯性不算**（甩到底顺手把页面切走是误触）。
 * 不消费位移 —— 系统回弹照常播，本连接只旁观。
 */
private class OverscrollOpenConnection(
    private val state: OverscrollOpenState,
    private val scrollable: () -> Boolean,
) : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        state.onScroll(consumed.y, available.y, scrollable())
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        // 抬手：先结算再让惯性照常跑。惯性本身不参与越界判定。
        state.onRelease()
        return Velocity.Zero
    }
}

/** [LazyListState] 版：列表页（`list { }` / 自持 [LazyListState] 的页面）。 */
@Composable
// ModifierFactoryExtensionFunction：这是 remember 工厂，返回 Modifier 但需要 state 参数，
// 做成 Modifier 扩展会破坏 `remember` 语义。
@android.annotation.SuppressLint("ModifierFactoryExtensionFunction")
fun rememberOverscrollOpen(
    state: LazyListState,
    spec: OverscrollOpenSpec?,
    indicator: OverscrollIndicatorState,
): Modifier {
    val scrollable = { state.canScrollBackward || state.canScrollForward }
    return rememberOverscrollOpenModifier(state, spec, indicator, scrollable)
}

/** [LazyStaggeredGridState] 版：瀑布流页面（`raw { }` + `LazyVerticalStaggeredGrid`）。 */
@Composable
@android.annotation.SuppressLint("ModifierFactoryExtensionFunction")
fun rememberOverscrollOpen(
    state: LazyStaggeredGridState,
    spec: OverscrollOpenSpec?,
    indicator: OverscrollIndicatorState,
): Modifier {
    val scrollable = { state.canScrollBackward || state.canScrollForward }
    return rememberOverscrollOpenModifier(state, spec, indicator, scrollable)
}

/** [ScrollState] 版：短页面（`column { }`）。 */
@Composable
@android.annotation.SuppressLint("ModifierFactoryExtensionFunction")
fun rememberOverscrollOpen(
    state: ScrollState,
    spec: OverscrollOpenSpec?,
    indicator: OverscrollIndicatorState,
): Modifier {
    val scrollable = { state.maxValue > 0 }
    return rememberOverscrollOpenModifier(state, spec, indicator, scrollable)
}

@Composable
@android.annotation.SuppressLint("ModifierFactoryExtensionFunction")
private fun rememberOverscrollOpenModifier(
    scrollStateKey: Any,
    spec: OverscrollOpenSpec?,
    indicator: OverscrollIndicatorState,
    scrollable: () -> Boolean,
): Modifier {
    if (spec == null) return Modifier
    val density = LocalDensity.current
    val hintPx = with(density) { OverscrollHintThreshold.toPx() }
    val openPx = with(density) { OverscrollOpenThreshold.toPx() }
    val currentSpec by rememberUpdatedState(spec)
    val currentScrollable by rememberUpdatedState(scrollable)
    val state = remember(hintPx, openPx, scrollStateKey) {
        OverscrollOpenState(
            hintThresholdPx = hintPx,
            openThresholdPx = openPx,
            indicator = indicator,
            hintOf = { edge -> currentSpec.hintOf(edge) },
            onCommit = { edge -> currentSpec.onOpen(edge) },
        )
    }
    val connection = remember(state) {
        OverscrollOpenConnection(state) { currentScrollable() }
    }
    return Modifier.nestedScroll(connection)
}
