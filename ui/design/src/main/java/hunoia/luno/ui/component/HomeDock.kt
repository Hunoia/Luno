package hunoia.luno.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.component.menu.lunoMenuTrigger
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.BottomBarIconSize
import hunoia.luno.ui.theme.BottomBarTabWidth
import hunoia.luno.ui.theme.DockBallSize
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockGap
import hunoia.luno.ui.theme.DockGutter
import hunoia.luno.ui.theme.DockTabHeight
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.MotionSwapOut
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.glassCapsule

/** 主页底栏当前展开的导航球。功能球永不展开，所以没有第三态。 */
enum class HomeDockSide { NAV, SECONDARY }

/** 导航球展开后的一个 tab：纯图标，名称只进无障碍描述。 */
@Immutable
class HomeDockTab(
    val id: String,
    val icon: LunoIcon,
    val label: String,
)

/**
 * 一颗球 / 一个胶囊的完整描述。
 *
 * - [tabs] 为空：槽位画「全部页面」球，点按 / 长按都打开页面列表；
 * - [tabs] 只有 1 个：槽位画该页图标，点按直接切页，不展开；
 * - [tabs] 有 2–3 个：收起时是球，当前页在本组时展开成胶囊。
 */
@Immutable
class HomeDockSlot(
    val tabs: List<HomeDockTab>,
    val selectedIndex: Int,
    val ballIcon: LunoIcon,
    val ballLabel: String,
    val ballClickLabel: String,
    val ballLongClickLabel: String,
    /** 单 tab 组：当前页就是这一页时高亮球图标。 */
    val ballActive: Boolean,
    val onBallClick: () -> Unit,
    val onBallLongClick: () -> Unit,
    val onTabSelected: (Int) -> Unit,
)

/**
 * 三球停靠栏的几何：宽屏限宽、窄屏压缩 tab。
 *
 * 每个槽位恒为「一颗 60dp 球」或「一个展开胶囊」：0 tab 用「全部页面」球占位，1 tab 用
 * 直切球，2–3 tab 收起时也是球。因此同一时刻只有一颗胶囊、另一侧恒有一颗球，tab 宽按
 * `[reservedWidth]` 扣掉「另一侧球 + 功能球」后均分，和旧三球布局的算术一致。
 *
 * 算术委托给 [FloatingBarLayout]，与类型 chip 底栏共用同一份；`BottomBarTabWidth` /
 * `TileInnerPadding` 由调用方传入，避免这里触发 `Dimension.kt` 的类初始化（见
 * DockDimension.kt 的说明）。
 */
object HomeDockLayout {
    /** 一个收起槽的固定宽度：60dp 球 + 6dp 间隙。 */
    val CollapsedSlot: Dp = DockBallSize + DockGap

    fun dockWidth(availableWidth: Dp): Dp = FloatingBarLayout.barWidth(availableWidth)

    /**
     * [reservedWidth] 是同一行里不属于 tab 的占位：另一侧的收起球（恒在）加上右端功能球槽
     * （隐藏时为 0）。由调用方按当前动画宽度算好传入，见 HomeDock 的 `functionBallReservedWidth`。
     */
    fun tabWidth(
        dockWidth: Dp,
        tabCount: Int,
        maxTabWidth: Dp,
        innerPadding: Dp,
        reservedWidth: Dp = CollapsedSlot * 2,
    ): Dp = FloatingBarLayout.tabWidth(
        barWidth = dockWidth,
        tabCount = tabCount,
        maxTabWidth = maxTabWidth,
        innerPadding = innerPadding,
        reservedWidth = reservedWidth,
    )

    fun capsuleWidth(tabWidth: Dp, tabCount: Int, innerPadding: Dp): Dp = FloatingBarLayout.capsuleWidth(tabWidth, tabCount, innerPadding)

    /** 整组实际宽度：胶囊 + 另一侧收起球（或「全部页面」球）+ 右端功能球槽（隐藏时为 0）。 */
    fun rowWidth(capsuleWidth: Dp, trailingSlotWidth: Dp = CollapsedSlot): Dp = capsuleWidth + CollapsedSlot + trailingSlotWidth
}

/**
 * 功能球槽位为胶囊预留的宽度：另一侧一颗球加间隙恒占，槽位再加它与 secondary 之间的间隙
 * （随球宽比例收放，宽度归零时间隙也归零）与球自身的动画宽度。全部连续，无 6dp 快照。
 */
private fun functionBallReservedWidth(ballWidth: Dp): Dp = (DockBallSize + DockGap) + DockGap * (ballWidth / DockBallSize) + ballWidth

/**
 * 主页三球停靠栏：左导航槽 / 中导航槽 / 右功能球。
 *
 * 两侧都至少有一颗球：0 tab 的槽位画「全部页面」球，1 tab 的槽位画直切球；2–3 tab 的
 * 槽位在当前页属于它时展开成胶囊（[expandedSide] 由调用方从当前页推导，单 tab 组永不展开）。
 * 功能球永远是小球，直接在收起态执行。
 *
 * 收起态与展开态同高（60dp）：球径 = 胶囊外高，横向形变，内容交叉淡入。
 * 玻璃（阴影 / 裁形 / 毛玻璃 / 描边 / 内边距）挂在形变节点本身，动画期间阴影不被硬裁。
 */
@Composable
fun HomeDock(
    left: HomeDockSlot,
    right: HomeDockSlot,
    expandedSide: HomeDockSide?,
    functionBallIcon: LunoIcon,
    functionBallLabel: String,
    onFunctionBallClick: () -> Unit,
    showFunctionBall: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    /** 非空时功能球按下即开菜单（[onFunctionBallClick] 不再触发）。 */
    functionMenuState: LunoMenuState? = null,
    functionMenu: @Composable () -> Unit = {},
    colors: FloatingBottomBarColors = FloatingBottomBarDefaults.colors(),
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // 左右各留 DockGutter；整组在限宽内居中，不再把球拉到两端。
        val dockWidth = HomeDockLayout.dockWidth(maxWidth - DockGutter * 2)
        // 功能球槽位的宽度走动画（0↔60dp）：宽度归零时球连同它和 secondary 之间的间隙一起
        // 连续收走（间隙随宽度比例收放），胶囊的收回与功能球的出现同一条曲线，
        // 不再「行先跳宽、间隙再硬消失」。
        val functionBallWidth by animateDpAsState(
            targetValue = if (showFunctionBall) DockBallSize else 0.dp,
            animationSpec = tween(MotionSubtle),
            label = "dockFunctionBallWidth",
        )
        // 球与 secondary 之间的间隙随球宽比例收放：球宽→0 时间隙→0，两端无 6dp 快照。
        val functionGap = DockGap * (functionBallWidth / DockBallSize)
        // 轻淡入：前段快速到全不透明（宽度过半前基本实心），滑出反向。
        val functionBallAlpha = (functionBallWidth / DockBallSize * 2f).coerceIn(0f, 1f)
        // 槽位还有剩余宽度时保留（正在收走），宽度归零才算真的隐藏：隐藏态布局与原来完全一致。
        val functionBallVisible = showFunctionBall || functionBallWidth > 0.dp
        val reservedWidth = functionBallReservedWidth(functionBallWidth)
        // 只有 2–3 tab 的槽位会展开；0/1 tab 是固定 60dp 球，不参与 tab 等分。
        val leftTabWidth = if (left.tabs.size >= 2) {
            HomeDockLayout.tabWidth(
                dockWidth = dockWidth,
                tabCount = left.tabs.size,
                maxTabWidth = BottomBarTabWidth,
                innerPadding = TileInnerPadding,
                reservedWidth = reservedWidth,
            )
        } else {
            0.dp
        }
        val rightTabWidth = if (right.tabs.size >= 2) {
            HomeDockLayout.tabWidth(
                dockWidth = dockWidth,
                tabCount = right.tabs.size,
                maxTabWidth = BottomBarTabWidth,
                innerPadding = TileInnerPadding,
                reservedWidth = reservedWidth,
            )
        } else {
            0.dp
        }

        Box(
            modifier = Modifier
                .width(dockWidth)
                .height(DockCapsuleHeight)
                // 停靠栏矩形范围内的空白先兜底消费：不挂 pointerInput 的区域会漏到下层列表行。
                .swallowTouches(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockSlot(
                    slot = left,
                    expanded = expandedSide == HomeDockSide.NAV,
                    tabWidth = leftTabWidth,
                    expandedAlignment = Alignment.CenterStart,
                    hazeState = hazeState,
                    colors = colors,
                )

                Spacer(Modifier.width(DockGap))

                DockSlot(
                    slot = right,
                    expanded = expandedSide == HomeDockSide.SECONDARY,
                    tabWidth = rightTabWidth,
                    expandedAlignment = Alignment.Center,
                    hazeState = hazeState,
                    colors = colors,
                )

                // 功能球槽：整颗 60dp 球从右缘平移滑入/滑出（前段轻淡入），不再随宽度缩放成
                // 「压缩小球」；球与 secondary 之间是随球宽收放的间隙，槽位移除时已归零。
                if (functionBallVisible) {
                    Spacer(Modifier.width(functionGap))
                    Box(
                        modifier = Modifier
                            .width(functionBallWidth)
                            .height(DockCapsuleHeight)
                            .graphicsLayer {
                                translationX = (DockBallSize - functionBallWidth).toPx()
                                alpha = functionBallAlpha
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        FunctionBall(
                            icon = functionBallIcon,
                            label = functionBallLabel,
                            tint = colors.contentColor,
                            onClick = onFunctionBallClick,
                            hazeState = hazeState,
                            menuState = functionMenuState,
                            menu = functionMenu,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 一颗球或一个展开胶囊。
 *
 * 展开条件由调用方决定（[expanded]）；[HomeDockSlot.tabs] 不足 2 个时永远只画球：
 * 0 个是「全部页面」球，1 个是直切球（当前页时高亮）。
 */
@Composable
private fun DockSlot(
    slot: HomeDockSlot,
    expanded: Boolean,
    tabWidth: Dp,
    expandedAlignment: Alignment,
    hazeState: HazeState,
    colors: FloatingBottomBarColors,
) {
    val canExpand = slot.tabs.size >= 2
    // tab 宽由调用方（HomeDock）按功能球动画宽度逐帧算好传入，这里不再叠一层 tween 追逐，
    // 否则胶囊宽度会落后整行位移一两个帧、收尾再「追上来」。
    val expandedWidth = if (canExpand) {
        HomeDockLayout.capsuleWidth(
            tabWidth = tabWidth,
            tabCount = slot.tabs.size,
            innerPadding = TileInnerPadding,
        )
    } else {
        DockBallSize
    }
    // 球 ↔ 胶囊的形变走单一 progress：展开态宽度 = 胶囊宽（实时跟父级 tab 宽），
    // 收起态 = 球径，过渡按同一 180ms 曲线线性插值。
    val expandProgress by animateFloatAsState(
        targetValue = if (canExpand && expanded) 1f else 0f,
        animationSpec = tween(MotionSubtle),
        label = "dockExpandProgress",
    )
    val width = DockBallSize + (expandedWidth - DockBallSize) * expandProgress
    // 交叉淡入错峰：进场延迟 = 形变时长 − 淡入时长。展开时球图标先在头 2/3 退场、
    // tab 行在胶囊接近全开时才完全可见；收起时反过来。两态共用同一对 spec，方向自动对称。
    val contentIn = remember {
        fadeIn(tween(MotionSwapOut, delayMillis = MotionSubtle - MotionSwapOut))
    }
    val contentOut = remember { fadeOut(tween(MotionSwapOut)) }
    val clickModifier = if (canExpand && expanded) {
        Modifier
    } else {
        Modifier
            .semantics { contentDescription = slot.ballLabel }
            .pressCombinedClickable(
                role = Role.Button,
                onClickLabel = slot.ballClickLabel,
                onLongClickLabel = slot.ballLongClickLabel,
                onLongClick = slot.onBallLongClick,
                onClick = slot.onBallClick,
            )
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(DockCapsuleHeight)
            .then(clickModifier)
            .glassCapsule(hazeState),
        contentAlignment = Alignment.Center,
    ) {
        if (!canExpand) {
            // 0 / 1 tab：恒为球。单 tab 组当前页时图标染主色，作为选中提示。
            Icon(
                imageVector = slot.ballIcon.vector,
                contentDescription = null,
                tint = if (slot.ballActive) colors.activeContentColor else colors.contentColor,
                modifier = Modifier.size(BottomBarIconSize),
            )
        } else {
            AnimatedVisibility(
                visible = !expanded,
                enter = contentIn,
                exit = contentOut,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = slot.ballIcon.vector,
                        contentDescription = null,
                        tint = colors.contentColor,
                        modifier = Modifier.size(BottomBarIconSize),
                    )
                }
            }
            AnimatedVisibility(
                visible = expanded,
                modifier = Modifier.align(expandedAlignment),
                enter = contentIn,
                exit = contentOut,
            ) {
                FloatingTabRow(
                    items = slot.tabs,
                    selectedIndex = { slot.selectedIndex },
                    onSelected = slot.onTabSelected,
                    tabWidth = tabWidth,
                    tabHeight = DockTabHeight,
                    colors = colors,
                    iconContent = { item, _ ->
                        Icon(
                            imageVector = item.icon.vector,
                            contentDescription = item.label,
                            modifier = Modifier.size(BottomBarIconSize),
                        )
                    },
                )
            }
        }
    }
}

/**
 * 功能球：永不展开，收起态直接执行当前页的「添加」。
 *
 * 当前页没有可添加内容时整颗球不渲染（由调用方的 `showFunctionBall` 控制），
 * 而不是显示一个点不动的球；图标跟随具体动作（动作库 +、习惯/待办/趋势各自的添加）。
 */
@Composable
private fun FunctionBall(
    icon: LunoIcon,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    hazeState: HazeState,
    menuState: LunoMenuState? = null,
    menu: @Composable () -> Unit = {},
) {
    val interaction = if (menuState != null) {
        Modifier.lunoMenuTrigger(menuState, inScrollable = false)
    } else {
        Modifier.pressClickable(
            role = Role.Button,
            onClick = onClick,
        )
    }
    Box(
        modifier = Modifier
            .size(DockBallSize)
            .semantics { contentDescription = label }
            .then(interaction)
            .glassCapsule(hazeState),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(BottomBarIconSize),
        )
        menu()
    }
}
