package hunoia.luno.ui.component.menu

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import hunoia.luno.bridge.ui.hapticMove
import hunoia.luno.ui.component.panel.awaitPanelExitFrame
import hunoia.luno.ui.component.panel.panelAppear
import hunoia.luno.ui.theme.MenuAnchorGap
import hunoia.luno.ui.theme.MenuItemInset
import hunoia.luno.ui.theme.MenuMaxHeight
import hunoia.luno.ui.theme.MenuMaxWidth
import hunoia.luno.ui.theme.MenuMinWidth
import hunoia.luno.ui.theme.MenuScreenMargin
import hunoia.luno.ui.theme.MenuShape
import hunoia.luno.ui.theme.PanelAppearSlide
import hunoia.luno.ui.theme.panelSpec
import hunoia.luno.ui.theme.raisedSurfaceColor
import hunoia.luno.ui.theme.tween
import kotlin.math.roundToInt

/**
 * 菜单宿主（ui-guidelines §4.4.1）：每个**窗口根**挂一个，把打开的菜单提升到整棵组合的
 * 最上层，不开平台窗口。
 *
 * 为什么不用 `Popup`（M3 `DropdownMenu` 或其自绘版）：
 * - **模态**：`PopupProperties(focusable = false)` 在 Android 上隐含
 *   `FLAG_NOT_TOUCH_MODAL`，外部点击必然穿透到下层；要吞掉就只能 `focusable = true`，
 *   而那会抢焦点、收起键盘（搜索面板的菜单会把自己关掉）。同窗口遮罩没有这个问题。
 * - **carry**：按下即开要求 DOWN 之后的手势继续有效；不开新窗口就天然不会换窗口，
 *   也不用担心不同 ROM 在加窗时 CANCEL 手势。
 * - **坐标系**：只剩一套窗口坐标，不需要在两个窗口原点之间做平移。
 *
 * 契约：`LunoDropdownMenu` 必须在 [LunoMenuHost] 内组合，否则直接抛错——新增窗口根
 * （Activity `setContent`、服务 `ComposeView`）必须包一层 [LunoMenuHost]。
 */
@Stable
class LunoMenuHostState internal constructor() {
    internal val entries = mutableStateMapOf<LunoMenuState, LunoMenuEntry>()

    /**
     * 关掉当前打开的菜单（如果有），返回是否消费了这次返回键。
     *
     * 服务浮窗没有 `OnBackPressedDispatcherOwner`，[MenuLayer] 里的 `BackHandler` 不会注册；
     * 窗口根必须自己在返回键链路里先问这一句，否则「菜单开着按返回」会越过菜单直接关面板。
     */
    fun dismissOpen(): Boolean {
        val open = entries.keys.firstOrNull { it.isOpen } ?: return false
        open.dismiss()
        return true
    }
}

/**
 * 返回键的菜单兜底：没有 `OnBackPressedDispatcherOwner` 的窗口根（服务浮窗）用它先关菜单。
 *
 * 默认返回 false（没有菜单宿主 / 当前没有打开的菜单），调用方继续自己的返回逻辑。
 */
val LocalLunoMenuBackDispatcher = staticCompositionLocalOf<() -> Boolean> { { false } }

internal class LunoMenuEntry(
    val scope: LunoMenuScope,
    val content: @Composable LunoMenuScope.() -> Unit,
)

internal val LocalLunoMenuHost = staticCompositionLocalOf<LunoMenuHostState?> { null }

/**
 * 窗口根的菜单宿主：包住整个窗口内容，并在其上层渲染遮罩与当前打开的菜单。
 *
 * 必须是**窗口根**（`fillMaxSize` 的容器），不能挂在页面某一层里：遮罩要盖住顶栏 / 底栏，
 * 卡片落位要按整窗算。
 */
@Composable
fun LunoMenuHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = remember { LunoMenuHostState() }
    // 固定一份 lambda：每次重组新建实例会连带重组所有读它的窗口根。
    val dismissMenu: () -> Boolean = remember(host) { { host.dismissOpen() } }
    Box(modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalLunoMenuHost provides host,
            LocalLunoMenuBackDispatcher provides dismissMenu,
        ) { content() }
        MenuLayer(host)
    }
}

/**
 * 遮罩 + 卡片。只有真的开着菜单时才组合：`content` 读 `entries` 拿当前打开的条目，
 * 退场动画期间继续用最后一次的条目。
 */
@Composable
private fun MenuLayer(host: LunoMenuHostState) {
    val open = host.entries.keys.firstOrNull { it.isOpen }
    var shown by remember { mutableStateOf<LunoMenuState?>(null) }
    val progress = remember { Animatable(0f) }
    val spec = panelSpec()
    LaunchedEffect(open) {
        if (open != null) {
            shown = open
            progress.snapTo(0f)
            // 先落一帧，避免首次绘制就被动画进度带走（ui-guidelines §5.1）。
            withFrameNanos { }
            progress.animateTo(1f, spec.tween())
        } else if (shown != null) {
            progress.animateTo(0f, spec.tween())
            awaitPanelExitFrame()
            shown = null
        }
    }
    val state = shown ?: return
    val entry = host.entries[state] ?: return
    // 服务浮窗没有 OnBackPressedDispatcherOwner 时这里不注册，由面板自己的 BackHandler 收口。
    if (LocalOnBackPressedDispatcherOwner.current != null) {
        BackHandler(enabled = true) { state.dismiss() }
    }
    MenuCard(state = state, entry = entry, progress = { progress.value })
}

/** 卡片在**窗口坐标**里的落位：`panelAppear` 的缩放原点要从按压点反推，命中卡内 / 卡外也要用。 */
private class CardPlacement {
    var window: Offset = Offset.Zero

    /** 卡片矩形（窗口坐标）：卡外按下关闭，卡内空白 / 分割线只吞手势。 */
    var bounds: Rect = Rect.Zero
}

@Composable
private fun MenuCard(
    state: LunoMenuState,
    entry: LunoMenuEntry,
    progress: () -> Float,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scrollState = rememberScrollState()
    val marginPx = with(density) { MenuScreenMargin.toPx() }
    val gapPx = with(density) { MenuAnchorGap.toPx() }
    val slidePx = with(density) { PanelAppearSlide.toPx() }
    val minWidthPx = with(density) { MenuMinWidth.roundToPx() }
    val maxWidthPx = with(density) { MenuMaxWidth.roundToPx() }
    val maxHeightPx = with(density) { MenuMaxHeight.roundToPx() }
    val imeInsets = WindowInsets.ime
    var layerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val placement = remember { CardPlacement() }

    Box(modifier = Modifier.fillMaxSize().onGloballyPositioned { layerCoords = it }) {
        Layout(
            content = { CardContent(state, entry, scrollState, progress, slidePx, placement) },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state, scrollState) {
                    // 全屏层统一接管：卡外按下松手只关闭；卡内空白 / 分割线只吞手势。
                    // 卡内条目：按下即高亮，松手提交。卡片自己的可滚内容在更内层，Main 传递
                    // 先拿到事件、消费了就清高亮。
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPoint = layerCoords?.localToWindow(down.position) ?: down.position
                        // 条目行先于卡片矩形判断：入场动画会缩放 / 平移卡片，行矩形跟着变换走，
                        // 而 placement.bounds 是最终落位，动画期间按行命中才不会把可见条目误判成卡外。
                        val row = resolveMenuRow(state.rows, downPoint)
                        if (row == null && !placement.bounds.contains(downPoint)) {
                            // 卡外：吞掉整段手势（模态），抬手只关闭菜单，不提交。
                            down.consume()
                            var up = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (change.changedToUpIgnoreConsumed()) {
                                    up = true
                                    break
                                }
                            }
                            if (up) state.dismiss()
                            return@awaitEachGesture
                        }
                        if (row == null) {
                            // 卡内但不在条目上（内衬 / 分割线）：不关闭、不提交。
                            // 位移不消费：内层滚动仍要能从空白 / 分割线上起手；遮罩本身已是模态。
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.changedToUpIgnoreConsumed()) {
                                    change.consume()
                                    break
                                }
                            }
                            return@awaitEachGesture
                        }
                        // 卡内条目：短菜单按下即高亮，松手提交；可滚菜单只分「点按 / 拖动」，
                        // 不铺按下块（否则想滚的时候整行跟着手指亮，像在滑选）。
                        //
                        // 可滚菜单里拖动一律归滚动：越过 touch slop 就结束本次按下，滚到头也不
                        // 回退，松手不提交。**不能消费 MOVE**：内层 scrollable 的 slop 判定会在
                        // Final pass 检查位移是否被父级消费，父级一消费它就转去 gesture pickup，
                        // 表现是「按下去先高亮，拖很远才开始滚动」。遮罩在窗口根，不消费也不穿透。
                        val scrollable = scrollState.maxValue > 0
                        val slopPx = viewConfiguration.touchSlop
                        if (!scrollable) {
                            val before = state.pressedId
                            state.press(downPoint)
                            if (state.pressedId != before) view.hapticMove()
                        }
                        var dragTook = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val window = layerCoords?.localToWindow(change.position) ?: change.position
                            if (change.changedToUpIgnoreConsumed()) {
                                if (dragTook) {
                                    state.cancelPress()
                                } else {
                                    state.release(window)?.let(state::commit)
                                }
                                change.consume()
                                break
                            }
                            if (dragTook) {
                                if (!scrollable) change.consume()
                                continue
                            }
                            if (change.isConsumed) {
                                // 可滚内容先消费了位移：结束按下，松手不提交（FlClash 同款）。
                                dragTook = true
                                state.cancelPress()
                                continue
                            }
                            if (scrollable && menuPressMoved(downPoint, window, slopPx)) {
                                // 可滚菜单：位移超过阈值就算拖动，此后只归滚动，不再滑选。
                                dragTook = true
                                state.cancelPress()
                                continue
                            }
                            if (!scrollable) {
                                val beforeMove = state.pressedId
                                state.press(window)
                                if (state.pressedId != beforeMove) view.hapticMove()
                                change.consume()
                            }
                        }
                    }
                },
        ) { measurables, constraints ->
            // 键盘弹出时把可落区收到键盘上沿：在测量期读 ime inset，避免组合期每帧重组。
            val imeBottomPx = imeInsets.getBottom(density)
            // 窗口比 MenuMaxWidth 还窄（分屏 / 小窗）时不能让卡片溢出：先夹到父约束内。
            val maxWidth = maxWidthPx.coerceAtMost(constraints.maxWidth)
            val card = measurables[0].measure(
                Constraints(
                    minWidth = minWidthPx.coerceAtMost(maxWidth),
                    maxWidth = maxWidth,
                    maxHeight = maxHeightPx.coerceAtMost(constraints.maxHeight),
                ),
            )
            val layerOrigin = layerCoords?.positionInWindow() ?: Offset.Zero
            val available = Size(
                constraints.maxWidth.toFloat(),
                (constraints.maxHeight - imeBottomPx).coerceAtLeast(0).toFloat(),
            )
            // 受控入口（长按 / ⋮ 打开）拿不到按压点：落在可用区中心，再由 menuCardPosition
            // 翻转 / 夹取——按左上角落位会贴着状态栏，离触发控件太远。
            val pressLocal = state.anchor?.let { it - layerOrigin }
                ?: Offset(available.width / 2f, available.height / 2f)
            val position = menuCardPosition(
                press = pressLocal,
                card = Size(card.width.toFloat(), card.height.toFloat()),
                window = available,
                marginPx = marginPx,
                gapPx = gapPx,
            )
            // 普通字段：layout 写、draw 读。写 snapshot state 会触发重排，这里不需要。
            placement.window = layerOrigin + position
            placement.bounds = Rect(
                offset = placement.window,
                size = Size(card.width.toFloat(), card.height.toFloat()),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                card.place(position.x.roundToInt(), position.y.roundToInt())
            }
        }
    }
}

@Composable
private fun CardContent(
    state: LunoMenuState,
    entry: LunoMenuEntry,
    scrollState: ScrollState,
    progress: () -> Float,
    slidePx: Float,
    placement: CardPlacement,
) {
    Box(
        modifier = Modifier
            // 卡片宽度 = 最长条目文案（含图标）+ 内衬，夹在 MenuMinWidth..MenuMaxWidth。
            // 必须用 IntrinsicSize.Max 撑开卡片，再让内层 Column 填满——只给容器 minWidth
            // 的话，短文案条目的高亮块比卡片窄，长文案又刚好填满，宽度看着不一致。
            .width(IntrinsicSize.Max)
            // 卡片整体（底色 + 内容）一起做开合：graphicsLayer 必须在 clip/background 之外，
            // 否则底色不参与缩放 / 淡出，表现成「容器直出直没」。
            .panelAppear(
                progress = progress,
                originForSize = { size ->
                    val anchor = state.anchor
                    if (anchor == null) {
                        // 受控入口没有按压点：绕卡片中心展开。
                        TransformOrigin.Center
                    } else {
                        val origin = placement.window
                        TransformOrigin(
                            ((anchor.x - origin.x) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
                            ((anchor.y - origin.y) / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f),
                        )
                    }
                },
                slideForSize = { size ->
                    val anchor = state.anchor
                    if (anchor == null) {
                        Offset.Zero
                    } else {
                        val origin = placement.window
                        val center = Offset(origin.x + size.width / 2f, origin.y + size.height / 2f)
                        val delta = anchor - center
                        val length = delta.getDistance()
                        if (length < 1f) Offset.Zero else delta / length * slidePx
                    }
                },
            )
            .clip(MenuShape)
            .background(raisedSurfaceColor())
            .padding(MenuItemInset),
    ) {
        CompositionLocalProvider(LocalLunoMenuScope provides entry.scope) {
            Column(
                modifier = Modifier
                    // 填满卡片内容区（卡片宽度已由 IntrinsicSize.Max 定），超出滚动。
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
            ) {
                val render = entry.content
                with(entry.scope) { render() }
            }
        }
    }
}
