package hunoia.luno.ui.component

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.chrisbanes.haze.HazeState
import hunoia.luno.design.R
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.TopBarBlurRadius
import hunoia.luno.ui.theme.TopBarCapsuleBlurRadius
import hunoia.luno.ui.theme.TopBarCapsuleHazeAlpha
import hunoia.luno.ui.theme.TopBarHazeAlpha
import hunoia.luno.ui.theme.TopBarTitlePadding
import hunoia.luno.ui.theme.appHazeEffect
import hunoia.luno.ui.theme.hazeSurfaceColor
import hunoia.luno.ui.theme.pageSurfaceColor
import hunoia.luno.ui.theme.raisedSurfaceColor
import hunoia.luno.ui.theme.topBarMask
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 悬浮顶栏宿主：把顶栏画在内容**之上**，并量出它（含自身状态栏让位）的完整高度
 * 回报给调用方，作为内容层自己的 top padding。
 *
 * 内容层必须铺满整屏、**不**被顶栏占位裁掉视口：否则滚动内容会在顶栏下沿直接消失，
 * 模糊顶栏底下也没有内容可糊，看起来像「顶栏被内容夹没」。这样内容从顶栏底下穿过，
 * 模糊层才有东西可糊；顶栏收拢时高度实时回传，内容顶部让位跟着收，不空出一段
 * （ui-guidelines §4.4 顶栏条目）。
 */
@Composable
internal fun FloatingTopBar(
    onHeightChange: (Dp) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onHeightChange(with(density) { it.height.toDp() }) },
    ) {
        content()
    }
}

/**
 * 顶栏收拢状态：`fraction` 0=完全展开（112dp）、1=完全收拢（64dp）。
 *
 * 不用 M3 单行 `TopAppBar` 的滚动行为——单行没有收拢区间，`exitUntilCollapsedScrollBehavior`
 * 在它上面退化成「整根顶栏随内容上滑滚出」，这就是「顶栏全部隐藏」的根因。这里由
 * [rememberLunoTopBarScrollBehavior] 挂 `nestedScrollConnection`，内容上滑把 fraction 推大
 * （跟手）；下滑只在内容到顶后推小，顶栏高度与模糊背景 alpha 都读它。
 */
class LunoTopBarScrollBehavior(
    internal val state: LunoTopBarState,
    val nestedScrollConnection: NestedScrollConnection,
    /** 内容回到顶部时把顶栏平滑展开（`LunoPageList` / `bindTopBarExpand` 调用）。 */
    internal val expandFromTop: () -> Unit,
) {
    /** 0..1，收拢进度（实时读 state，滚动时组合读到此值会重组）。 */
    val collapsedFraction: Float get() = state.fraction

    /**
     * 进页 / 切 tab 时把收拢进度直接对齐内容位置（不播动画）：恢复的滚动位置在中部就
     * 保持收拢，不要顶着「展开态 + 内容从标题底下穿过」。
     */
    internal fun syncToContent(atTop: Boolean) {
        state.expandJob?.cancel()
        val target = if (atTop) 0f else 1f
        if (state.fraction != target) state.fraction = target
    }
}

class LunoTopBarState {
    var fraction by mutableFloatStateOf(0f)
        internal set

    /** 「回到顶部自动展开」的动画句柄：任何新滚动都先取消它，手势永远优先。 */
    internal var expandJob: Job? = null
}

/**
 * 顶栏滚动行为：**跟着内容位置**收拢 / 展开，不消费滚动（顶栏是装饰性 overlay，
 * 内容照常滚，不占滚动量）。收拢区间 = 展开高 − 收起高。
 *
 * 判据全部取自嵌套滚动的**实际消费量**，不看手势方向：
 * - 内容滚走（`consumed.y < 0`）→ 跟手收拢。内容滚不动（一屏装得下 / 已到边界）时
 *   `consumed` 为 0，顶栏不动 —— 不可滚动页面里怎么上滑都不会把顶栏收起。
 * - 内容到顶后剩余的**下滑量**（`available.y > 0`）→ 才展开；中部下滑被内容吃掉，
 *   顶栏保持收拢。回到顶部还会由调用方（`bindTopBarExpand`）平滑展开。
 *
 * 只看手势方向会犯两个错：中部下滑把顶栏弹开、不可滚动页面也能把顶栏滑走。
 */
@Composable
fun rememberLunoTopBarScrollBehavior(): LunoTopBarScrollBehavior {
    val state = remember { LunoTopBarState() }
    val density = LocalDensity.current
    val collapseRangePx = with(density) {
        (TopAppBarDefaults.MediumAppBarExpandedHeight - TopAppBarDefaults.MediumAppBarCollapsedHeight)
            .toPx()
    }
    val scope = rememberCoroutineScope()
    val connection = remember(state, collapseRangePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 只有「把内容往回卷（离开顶部）」才抢走展开动画。往顶部滑（`available.y > 0`）
                // 不能打断它：惯性滑到顶时 `bindTopBarExpand` 刚拉起展开，下一帧就被这里取消，
                // 表现就是「惯性滑到顶也不展开」。
                if (available.y < 0f) state.expandJob?.cancel()
                // 本连接不预消费：预消费意味着「内容还没滚就把顶栏推走」。
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // 程序化滚动（SideEffect/scrollTo）不推顶栏；手势与惯性跟内容走。
                if (source != NestedScrollSource.Drag && source != NestedScrollSource.Fling) {
                    return Offset.Zero
                }
                when {
                    // 内容真的滚走（离开顶部）：跟手收拢。不可滚动页面 consumed=0，顶栏不动。
                    consumed.y < 0f -> {
                        state.expandJob?.cancel()
                        val target = (state.fraction - consumed.y / collapseRangePx)
                            .coerceIn(0f, 1f)
                        if (target != state.fraction) state.fraction = target
                    }

                    // 到顶后的剩余下滑量：展开。（中部下滑会被内容吃光，available=0。）
                    // 自动展开正在跑时交给它，别和它抢同一个 fraction。
                    source == NestedScrollSource.Drag &&
                        available.y > 0f &&
                        state.expandJob?.isActive != true -> {
                        val target = (state.fraction - available.y / collapseRangePx)
                            .coerceIn(0f, 1f)
                        if (target != state.fraction) state.fraction = target
                    }
                }
                return Offset.Zero
            }
        }
    }
    val expandFromTop: () -> Unit = remember(state, scope) {
        {
            state.expandJob?.cancel()
            state.expandJob = scope.launch {
                animate(
                    initialValue = state.fraction,
                    targetValue = 0f,
                    animationSpec = tween(MotionSubtle),
                ) { value, _ -> state.fraction = value }
            }
        }
    }
    return remember(state, connection, expandFromTop) {
        LunoTopBarScrollBehavior(state, connection, expandFromTop)
    }
}

/**
 * 顶栏提供的模糊上下文：收拢进度 + haze，供 [TopBarActionGroup] 读。
 * 页面在顶栏动作槽里自建的动作组（如删除胶囊）也自动跟随，无需逐页传参。
 */
@Immutable
internal class TopBarBlurState(
    val hazeState: HazeState?,
    val collapsedFraction: Float,
)

internal val LocalTopBarBlur = compositionLocalOf<TopBarBlurState?> { null }

/**
 * 顶栏动作单胶囊组（FlClash 顶栏动作组同款）：多个 icon-only 动作共享一个
 * 胶囊底，不逐按钮画圆底。恒可见、不随滚动淡出；收拢标题时
 * 动作组照常停在右上。返回键也用本组（单按钮胶囊，与动作组同款底）。
 *
 * 胶囊底随收拢淡入（FlClash `SurfaceLevel`）：展开（未收起）= 无底（全透明，图标直接
 * 坐在页面上，不再铺一层页色），收起 = 抬升层模糊（独立可调模糊 / 不透明度，
 * §2.5「顶栏胶囊模糊」），随收拢线性淡入。模糊参数读 [LocalTopBarBlur]（由 [TopBar]
 * 提供），不在顶栏上下文时退回实色底（如 sheet 内的动作组）。
 *
 * 何时不用：动作里含文字按钮（如「保存」）时，文字按钮留在组外（页面传
 * `groupActions = false` 或自行只把图标包进本组）。
 */
@Composable
fun TopBarActionGroup(
    modifier: Modifier = Modifier,
    /** 胶囊底色：仅收拢后使用（展开态透明）；随收拢在 `pageSurfaceColor`(页面) ↔ `raisedSurfaceColor`(抬升) 间过渡。 */
    color: Color = raisedSurfaceColor(),
    content: @Composable RowScope.() -> Unit,
) {
    val blurState = LocalTopBarBlur.current
    val background = if (blurState != null && blurState.hazeState != null) {
        val fraction = blurState.collapsedFraction
        // 展开（fraction=0）时胶囊底全透明、不铺页色；仅收拢后淡入模糊。
        // 收起态目标不透明度：关掉模糊（0 档）时必须不透明，半透明没糊反而更花。
        val collapsedAlpha = if (TopBarCapsuleBlurRadius <= 0.dp) 1f else TopBarCapsuleHazeAlpha
        val alpha = collapsedAlpha * fraction
        Modifier.appHazeEffect(
            state = blurState.hazeState,
            background = color.copy(alpha = alpha),
            blurRadius = TopBarCapsuleBlurRadius * fraction,
            solidBackground = color.copy(alpha = alpha),
        )
    } else {
        Modifier.background(color)
    }
    Row(
        modifier = modifier
            .clip(CapsuleShape)
            .then(background),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * 单行收拢顶栏：112dp ↔ 64dp，标题/返回/动作组**常驻不隐藏**，只缩高度（FlClash 顶栏同款）。
 * 模糊背景 alpha = 0.7 × 收拢进度——**内容没上滑（fraction=0）时顶栏透明**，上滑后才
 * 淡入模糊（问题 3）。返回键与动作组收起后包进模糊单胶囊底（展开态无底，见
 * [TopBarActionGroup]）。
 *
 * 收拢动画全部由 [scrollBehavior] 驱动（跟手）；不用 M3 单行 `TopAppBar`（它会在滚动时把
 * 整根顶栏滚出，见 [LunoTopBarScrollBehavior]）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(
    modifier: Modifier = Modifier,
    title: String = "",
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    /** 把 [actions] 包进 [TopBarActionGroup] 单胶囊组；含文字按钮的页面传 false。 */
    groupActions: Boolean = true,
    showBackIcon: Boolean = true,
    onTitleClick: (() -> Unit)? = null,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    postfixTitle: (@Composable () -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    scrollBehavior: LunoTopBarScrollBehavior,
    hazeState: HazeState? = null,
) {
    val fraction = scrollBehavior.collapsedFraction
    val density = LocalDensity.current
    val statusBarInset = with(density) {
        TopAppBarDefaults.windowInsets.getTop(this).toDp()
    }
    val expandedHeight = TopAppBarDefaults.MediumAppBarExpandedHeight
    val collapsedHeight = TopAppBarDefaults.MediumAppBarCollapsedHeight
    val barHeight = statusBarInset + expandedHeight + (collapsedHeight - expandedHeight) * fraction
    // 模糊背景随收拢淡入：顶部（fraction=0）完全透明且**不模糊**（blur=0），上滑后才起模糊。
    val surfaceColor = hazeSurfaceColor(alpha = TopBarHazeAlpha * fraction)
    val blurRadius = TopBarBlurRadius * fraction
    // 1b：标题收拢时 titleLarge → titleMedium（只缩字号，不隐藏、不换行）。
    val collapsedTitle = MaterialTheme.typography.titleMedium
    val effectiveTitle = if (fraction <= 0f) {
        titleStyle
    } else {
        titleStyle.copy(
            fontSize = lerp(titleStyle.fontSize, collapsedTitle.fontSize, fraction),
            lineHeight = lerp(titleStyle.lineHeight, collapsedTitle.lineHeight, fraction),
        )
    }
    // 图标胶囊底色：未收起 = 页面底色（顶栏透明时它坐在页面上），收起 = 抬升层色
    // （= 顶栏模糊底，胶囊融进去），随收拢插值。
    val groupColor = lerp(pageSurfaceColor(), raisedSurfaceColor(), fraction)
    // 标题随收拢淡出：收起后只留返回 / 动作胶囊。模糊 0 档或弱模糊时，缩到 64dp 的标题
    // 会和从顶栏底下穿过的列表文字叠在一起（实测很脏）；收起态本来也不靠标题认页。
    val titleAlpha = (1f - fraction).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
            .appHazeEffect(
                state = hazeState,
                background = surfaceColor,
                blurRadius = blurRadius,
                mask = topBarMask(),
                // 0 档（关闭模糊）：底色按收拢比例淡入，不透明，不再羽化。
                solidBackground = raisedSurfaceColor().copy(alpha = fraction),
            ),
    ) {
        CompositionLocalProvider(
            LocalTopBarBlur provides TopBarBlurState(hazeState, fraction),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = statusBarInset, start = PageGutter, end = PageGutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBackIcon && onBack != null) {
                    // 返回键：与动作组同款单胶囊底（问题 2）。
                    TopBarActionGroup(color = groupColor) {
                        PressIconButton(onClick = onBack) {
                            Icon(
                                imageVector = LunoIcons.ArrowBack.vector,
                                contentDescription = stringResource(R.string.go_back),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = TopBarTitlePadding)
                        .alpha(titleAlpha),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (titleContent != null) {
                        titleContent()
                    } else {
                        Text(
                            modifier = Modifier.then(
                                if (onTitleClick == null) {
                                    Modifier
                                } else {
                                    Modifier.pressClickable(onClick = onTitleClick)
                                },
                            ),
                            text = title,
                            style = effectiveTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        postfixTitle?.invoke()
                    }
                }
                val act = actions
                if (act != null) {
                    if (groupActions) {
                        TopBarActionGroup(color = groupColor) { act() }
                    } else {
                        act()
                    }
                }
            }
        }
    }
}
