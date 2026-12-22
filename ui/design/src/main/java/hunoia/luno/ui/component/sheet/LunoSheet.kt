package hunoia.luno.ui.component.sheet

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import hunoia.luno.design.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.TopBarActionGroup
import hunoia.luno.ui.component.input.ClearFocusOnImeHidden
import hunoia.luno.ui.component.menu.LunoMenuHost
import hunoia.luno.ui.component.panel.awaitPanelExitFrame
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.DialogScrimAlpha
import hunoia.luno.ui.theme.LocalPageCardOpacity
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetFloatInset
import hunoia.luno.ui.theme.SheetRubberBandExtent
import hunoia.luno.ui.theme.SheetTopBarHeight
import hunoia.luno.ui.theme.SheetTopMargin
import hunoia.luno.ui.theme.SheetWheelTurnGapMillis
import hunoia.luno.ui.theme.TopBarBlurRadius
import hunoia.luno.ui.theme.TopBarHazeAlpha
import hunoia.luno.ui.theme.UiAppearance
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.dynamicHazeEffect
import hunoia.luno.ui.theme.lunoSelectionColors
import hunoia.luno.ui.theme.pageSurfaceColor
import hunoia.luno.ui.theme.sheetTopBarMask
import kotlin.math.roundToInt

private val SheetDialogProperties = DialogProperties(
    // 全屏、边到边：卡片位置与系统栏全部自己算（AnchoredDialog 同款）。
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false,
)

/**
 * 底部弹层的唯一实现（ui-guidelines §4.4）：**两段式** + FlClash 浮卡。
 *
 * 交互（FlClash `snap_sheet.dart` 同款）：
 * - 打开停在 [initialDetent]（默认 medium）；内容比中段矮时两段合一，只可下拉关闭。
 * - **上拉 sheet 优先**：medium 时上拉直接展开到 large，再上拉才滚内容；越过 large 有橡皮筋。
 * - **下拉内容优先**：内容滚到顶后继续下拉才收卡；本次手势**开始时**内容已滚离顶部则整段
 *   都不动卡片（复刻 `startedAtEdge`）。
 * - 松手按速度投影挑最近停靠点，反方向的甩动丢掉。
 * - 返回键 large → medium → 关闭；卡外点击直接关闭；鼠标滚轮一次翻一段。
 * - `presentation` 同一时刻只有一个写者（模型持有唯一动画 Job）：进场 / 退场 / 回弹
 *   互相取消，绝不会两条弹簧对拉。
 *
 * 视觉：medium 停靠时左右 / 底部各内缩 [SheetFloatInset]、四角全圆（浮卡，**等比**缩放，
 * 只缩 X 会把文字压扁）；large 停靠通栏贴底、上圆下直；实色 [pageSurfaceColor]，不画
 * 阴影（§4.6）。键盘抬起时浮起解除（0/1 弹簧，不跟 inset 逐帧走）。
 *
 * **键盘不驱动 sheet 几何**：`WindowInsets.ime` 在 MIUI 上**不是单调的**——侧边返回收起键盘时，系统会
 * 取消并重启一次 IME 收起动画（logcat `onCancelled at PHASE_CLIENT_ANIMATION_CANCEL` →
 * 新的 `CONTROL_WINDOW_INSETS_ANIMATION`），inset 在 819 / 中间值 / 0 之间回跳。只要把它
 * 喂进 `Layout` 的 `maxHeight` / `place()`，卡片高度和摆位就跟着回跳，表现是「整张 sheet
 * 上下小幅度抖」+ 输入指示器闪烁。所以：
 * - 停靠点只按 `navigationBars` 算（`place()` 也不含 IME）；
 * - 键盘**抬升**只写在 `graphicsLayer.translationY` 里（读快照状态只让图层失效，不重测、
 *   不重排），把卡片抬到键盘上沿——否则输入框周边的内容会落在键盘下面，直接点不到；
 * - 抬升量是 `SheetModel.keyboardLift`：快速弹簧**追随实时 inset**（不直通、也不用 `imeVisible`
 *   布尔门控），键盘一起降 sheet 就跟着降、瞬移收起被弹簧抹平；scale 随 reshape 两侧连续
 *   （弹起展开、收起缩窄），动画期间藏选区手柄防抖（光标保留），选区手柄不被拖。
 *
 * 为什么套一层 `Dialog`：焦点陷阱 / TalkBack / 返回键 / IME inset 由窗口提供，卡片几何
 * 自己画；同窗口宿主会丢焦点陷阱（见 `LunoMenuHost` 的取舍）。Dialog 里再挂
 * [LunoMenuHost]，sheet 内的下拉菜单才不会被压在页面窗口后面。
 *
 * 横向 gutter 由本组件统一提供（[horizontalPadding]，默认 [PageGutter]），内容不得再自己
 * 加左右边距（§4.4）。
 */
@Composable
fun LunoSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
    initialDetent: SheetDetent = SheetDetent.Medium,
    horizontalPadding: Dp = PageGutter,
    /**
     * 内建**固定悬浮顶栏**（FlClash `FloatingHeaderBody` 同款）：手柄 + 工具栏行
     * （`SheetTopBarHeight`）钉在卡片顶（Stack overlay）。工具栏行 = 左（内建 ✕ 关闭）
     * + 中（**居中**标题）+ 右（动作胶囊组）。sheet 一定画顶栏，内容里不再拼标题行。
     * 调用方要把 `SheetContentTopPadding` 计入滚动内容的 `top` padding，
     * 首项才会落在顶栏下方；上滑后内容从顶栏后方穿过，顶栏自带毛玻璃底避免压字。
     */
    title: String,
    /**
     * [title] 的动作胶囊组内容（icon-only：确认 ✓ / 复制 / 重置等）。
     *
     * 动作折进**右侧一枚胶囊**（多枚动作共用一枚底）。**关闭 ✕ 由组件内建**（左侧一枚
     * 胶囊，点按直接关闭，不走「large → medium → 关闭」两段），调用方不得再自带 ✕。
     */
    actions: (@Composable RowScope.() -> Unit)? = null,
    /**
     * 无障碍窗格标题（TalkBack 进入弹层时播报）。默认取 [title]；只有标题不是最佳播报
     * 文案时才显式覆盖。**不要给一个通用文案**，否则每张弹层都播同一句「底部弹层」。
     */
    paneTitle: String? = null,
    /**
     * 卡片底部**悬浮底栏**槽（overlay，正文从底下穿过）：放搜索框或紧凑工具动作，
     * 比页面动作底栏矮。内容把它计入滚动内容 `bottom` padding（[SheetContentBottomPadding]）。
     * 页面级保存 / 确认 / 删除仍走 [actions] 顶栏，底栏只放搜索 / 内容级工具按钮。
     */
    bottomBar: (@Composable BoxScope.(HazeState) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val model = remember { SheetModel(scope, initialDetent) }
    val dragLock = remember { SheetDragLock() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    // 顶栏的毛玻璃源：**sheet 自己的内容**（卡片里滚动的那块），不是页面内容。
    // sheet 是独立窗口，源与效果同窗，普通 `HazeInput.Sources` 即可（§4.4 顶栏条目）。
    val hazeState = rememberHazeState()

    // 进场：先落一帧 presentation = 0，再起播（§5.1 第 6 条）。起播由模型内部收口：
    // 关闭先到时（closing）不再起播，也不会和退场抢 `presentation`。
    LaunchedEffect(model) {
        withFrameNanos { }
        model.open(initialDetent)
    }

    // 退场播完（presentation 到 0）才拆窗：晚一帧拆会截断动画（§5.1）。
    //
    // 键里**必须**带 `closing`：拖到最底松手时 `presentation` 已经被钳到 0，`close()` 再写一次 0
    // 不会引起发射（`snapshotFlow` 自带 `distinctUntilChanged`）。只盯 `presentation` 的话窗口
    // 会永远留在屏幕上——卡片已滑出、遮罩 alpha=0，但全屏 Dialog 仍在吞触摸，返回键又落在
    // `closing -> Unit` 上，等于整机假死。
    LaunchedEffect(model) {
        snapshotFlow { model.closing to model.presentation }.collect { (closing, progress) ->
            if (closing && progress <= 0f) {
                awaitPanelExitFrame()
                latestDismiss()
            }
        }
    }

    ProvideModalLayer {
        Dialog(
            onDismissRequest = {
                when {
                    model.closing -> Unit

                    // 两段返回：large 先收 medium，medium 再关（FlClash 同款）。
                    model.detent == SheetDetent.Large -> model.settleToDetent(SheetDetent.Medium)

                    else -> model.close()
                }
            },
            properties = SheetDialogProperties,
        ) {
            // 键盘收起就清焦点：sheet 里的输入框不再保持高亮 / 光标（§4.1 输入指示）。
            // **必须放在 Dialog 域内**——Dialog 是独立窗口，有自己的焦点管理器；放外面拿到的是
            // 宿主 Activity 的 FocusManager，clearFocus() 清不到 Dialog 窗口里的输入框（颜色
            // 选择器 hex 输入框踩过：键盘收了、光标还亮着）。只在 IME 已翻转为隐藏后触发，
            // 与「hide 前不主动 clearFocus」的时序契约不冲突。
            ClearFocusOnImeHidden()
            // 平台 dim 不跟退场动画（关窗那一帧会硬切），遮罩统一自己画。
            val view = LocalView.current
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            // 只在窗口创建时设一次：重设 SOFT_INPUT_ADJUST_NOTHING 会打断进行中的 IME 动画。
            LaunchedEffect(Unit) {
                dialogWindow ?: return@LaunchedEffect
                dialogWindow.setDimAmount(0f)
                // 键盘占位统一由 WindowInsets.ime 算；窗口自己再 resize 会顶两截。
                dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            }
            // 键盘：高度只给「拖拽的滑出距离」（拖拽数学）+ 绘制层的抬升，可见性只给浮起解除；
            // 两者都**不进** `maxHeight` / `place()`（见下方 `SheetSurface`）。
            val density = LocalDensity.current
            val imeInset = WindowInsets.ime
            LaunchedEffect(imeInset, density) {
                snapshotFlow { imeInset.getBottom(density) }.collect { px ->
                    model.updateKeyboard(px.toFloat())
                }
            }
            LunoMenuHost {
                // reshape 动画期间（弹起 / 收起，卡片逐帧缩放）隐藏**选区手柄 + 选区底**：手柄按
                // 窗口坐标单独定位、每帧随图层变换重算 → 抖 / 闪。藏掉、落定恢复。**光标不藏**：
                // 它画在输入框自己的 canvas 里，随图层平滑缩放，不会抖；保留可见，打字反馈不丢。
                // 焦点不动、键盘不收（区别于 ClearFocusOnImeHidden），不会误关 sheet。
                // 构造仍在 InputIndicator.kt（门禁白名单），这里只 provides 覆盖、不就地写颜色。
                CompositionLocalProvider(
                    LocalTextSelectionColors provides lunoSelectionColors(
                        hidden = model.keyboardHandlesHidden,
                    ),
                ) {
                    SheetScrim(presentation = { model.presentation }, onClose = { model.close() })
                    CompositionLocalProvider(LocalSheetDragLock provides dragLock) {
                        SheetSurface(
                            modifier = modifier,
                            model = model,
                            dragLock = dragLock,
                            showDragHandle = showDragHandle,
                            horizontalPadding = horizontalPadding,
                            // 内建顶栏已经给出真实标题时，直接用它做窗格标题；显式 paneTitle 仍优先。
                            paneTitle = paneTitle ?: title,
                            title = title,
                            actions = actions,
                            hazeState = hazeState,
                            bottomBar = bottomBar,
                            content = content,
                        )
                    }
                }
            }
        }
    }
}

/** 遮罩：alpha = 进场进度（拖到中段以下时随 `presentation` 一起淡出）。 */
@Composable
private fun BoxScope.SheetScrim(
    presentation: () -> Float,
    onClose: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = presentation().coerceIn(0f, 1f) }
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = DialogScrimAlpha))
            // 卡外按下：只关闭，不穿透到下层（Dialog 窗口 + 遮罩）。
            .clickable(interactionSource = interaction, indication = null) { onClose() },
    )
}

/**
 * 卡片：单趟测量（`min(内容高, 停靠点上限)`），`Layout` 摆位，`graphicsLayer` 做等比浮起
 * / 滑出 / 进出场。
 *
 * 只测一趟是硬约束：Compose 禁止对同一个 `Measurable` 调两次 `measure()`。
 */
@Composable
private fun BoxScope.SheetSurface(
    modifier: Modifier,
    model: SheetModel,
    dragLock: SheetDragLock,
    showDragHandle: Boolean,
    horizontalPadding: Dp,
    paneTitle: String?,
    title: String,
    actions: (@Composable RowScope.() -> Unit)?,
    hazeState: HazeState?,
    bottomBar: (@Composable BoxScope.(HazeState) -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val topInsetPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navInsetPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val topMarginPx = with(density) { SheetTopMargin.toPx() }
    val floatInsetPx = with(density) { SheetFloatInset.toPx() }
    val stretchPx = with(density) { SheetRubberBandExtent.toPx() }
    val risen = remember { RisenFlag() }
    val wheel = remember { WheelLatch() }
    val latch = remember { SheetGestureLatch() }
    val nestedScroll = remember(model, latch) { SheetNestedScroll(model, latch) }
    val dragState = rememberDraggableState { delta -> model.dragBy(-delta) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val shellPx = constraints.maxHeight.toFloat()
        // 停靠点只按 `navigationBars` 算：键盘 inset 在 MIUI 上会回跳，进布局就是整张卡上下抖。
        // 窗口几何（`ADJUST_NOTHING` + 边到边，键盘不改变窗口高）在**组合期**算好，用
        // `SideEffect` 回填模型——不在 `Layout` 的测量块里写状态（§4.4「测量阶段不写状态」）。
        val caps = remember(shellPx, topInsetPx, topMarginPx, navInsetPx, stretchPx) {
            sheetCaps(
                screenHeightPx = shellPx,
                topInsetPx = topInsetPx + topMarginPx,
                bottomInsetPx = navInsetPx,
                stretchExtentPx = stretchPx,
            )
        }
        SideEffect { model.updateLayout(caps) }

        Layout(
            content = {
                Box(
                    modifier = modifier
                        .fillMaxWidth()
                        // 短内容两段合一：走布局回调回填，不在测量块里写状态。
                        .onSizeChanged { model.onCardMeasured(it.height.toFloat()) }
                        .semantics {
                            isTraversalGroup = true
                            if (paneTitle != null) this.paneTitle = paneTitle
                        }
                        .graphicsLayer {
                            // 入场从通栏缩到浮卡（iOS `_risen` 门）；退场不缩。
                            if (model.presentation >= 1f) risen.value = true
                            // 键盘抬升量：直接用 [SheetModel.keyboardLift]——快速弹簧追随**实时**
                            // inset，键盘一开始动 sheet 就跟着动（不像旧 imeVisible 布尔门控要等
                            // inset 归 0 才起步、晚 ~300ms）；瞬移收起又被弹簧抹成短滑落、不砸。
                            // 先算 lift，下面 reshape（缩窄比例）要读它。
                            val lift = (model.keyboardLift - navInsetPx)
                                .coerceAtLeast(0f)
                                .coerceAtMost((model.available - model.height).coerceAtLeast(0f))
                            // 键盘 reshape：0=浮卡宽，1=通栏全宽，= lift/峰值，两侧都**连续**变：
                            // - 收起：base 冻在峰值、lift 从峰值落回 0 → reshape 从 1 连续降到 0，
                            //   和卡片下降同一个弹簧驱动 → 「两侧缩窄」与下降同步跑（瞬切会让缩窄
                            //   拖到落定那一帧才 pop、和下降脱节）。
                            // - 弹起：base 随会话新高涨、lift 追着涨 → reshape 从 0 连续升到 1，卡片
                            //   两侧随键盘上滑同步展开。
                            //
                            // scale 逐帧变会拖得焦点输入框的选区手柄逐帧重定位 = 抖；靠动画期间
                            // **隐藏手柄**（见 LunoMenuHost 的 CompositionLocalProvider）解决。
                            // 光标不藏——它画在输入框自己的 canvas 里，随图层平滑缩放，不会抖。
                            val reshape = model.keyboardReshape
                            val base = model.float * (1f - reshape)
                            val float = if (risen.value) {
                                base
                            } else {
                                base * model.presentation.coerceIn(0f, 1f)
                            }
                            val scale = sheetCardScale(float, size.width, floatInsetPx)
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            // 键盘抬起时抬到键盘上沿：**只改绘制位置**（读快照状态只让图层失效，
                            // 不重测），上限是「卡片顶不钻进状态栏」。退场时不抬，否则最底那截
                            // 会留在屏幕上。reshape 已连续，lift 是唯一的另一条运动通道。
                            val progress = model.presentation.coerceIn(0f, 1f)
                            // 只走卡片高 + 底部 inset：medium 关闭不该滑一整屏。
                            translationY = (1f - progress) * (model.height + navInsetPx) -
                                lift * progress
                            clip = true
                            // 底部圆角随 float 变；reshape 动画期间按 [ShapeProgressSteps] 步进
                            // 量化——Squircle 的 outline 是 Path，每帧重建再做 path clip 是逐帧
                            // CPU 开销（debug 包尤其明显）。量化后相邻帧常落同一档、跳过重建；
                            // 落定用精确值，静止态形状不受影响。
                            val shapeProgress = if (reshape > 0f && reshape < 1f) {
                                (float * ShapeProgressSteps).roundToInt() / ShapeProgressSteps
                            } else {
                                float
                            }
                            shape = UiAppearance.sheetShape(bottomProgress = shapeProgress)
                        }
                        .background(pageSurfaceColor())
                        .nestedScroll(nestedScroll)
                        .pointerInput(latch, model) {
                            // DOWN 清锁存，并把停靠弹簧冻在当前位移（新拖拽从这儿继续；
                            // closing 后 `stop()` 直接返回，退场不被按下打断）。
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press) {
                                        latch.onPress()
                                        model.stop()
                                    }
                                }
                            }
                        }
                        .pointerInput(model, wheel) {
                            // 鼠标滚轮 / 触控板：一次滚动只翻一段；滚到端点后交给内容。
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type != PointerEventType.Scroll) continue
                                    val scroll = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    // 只在**真的翻了一段**之后记时间：到端点时 `settleTowards`
                                    // 返回 false，此时不该吃掉 500ms 窗口，否则紧接着的一格
                                    // （内容自己的滚动）会被判成同一次滚动。
                                    if (scroll != 0f && wheel.canTurn() && model.settleTowards(scroll)) {
                                        wheel.markTurn()
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                        // 卡片本身（手柄 / 标题 / 底栏）的拖拽：内容不滚的地方由这里接管。
                        // `draggable` 自带 slop 与速度追踪，`onDragStopped` 直接拿甩动速度收口。
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                            enabled = !dragLock.locked,
                            onDragStopped = { velocity ->
                                // 轻滑直展（同 nested scroll 路径）：手柄/标题区轻划一下也展开。
                                if (model.detent == SheetDetent.Medium && -velocity > SheetFlickExpandVelocity) {
                                    model.settleToDetent(SheetDetent.Large)
                                } else {
                                    model.dragEnd(-velocity)
                                }
                            },
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = horizontalPadding)
                            // 顶栏毛玻璃的源：sheet 自己的内容（同一窗口，普通 `Sources` 即可）。
                            .then(
                                if (hazeState != null) {
                                    Modifier.hazeSource(hazeState)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        // sheet 是「滑上来的全屏内容面」，不是页面级列表：重置不透明度，卡片恒不透明。
                        CompositionLocalProvider(LocalPageCardOpacity provides 1f) {
                            content()
                        }
                    }
                    // 内建固定悬浮顶栏（FlClash `FloatingHeaderBody`）：手柄 + 居中标题 + 左右胶囊
                    // 钉在卡片顶；调用方给滚动内容留出 top padding，上滑后内容从顶栏后穿过。
                    SheetTopBar(
                        title = title,
                        actions = actions,
                        dragHandle = showDragHandle,
                        onHandleClick = if (model.single) null else model::toggleDetent,
                        onClose = { model.close() },
                        horizontalPadding = horizontalPadding,
                        hazeState = hazeState,
                    )
                    // 底部悬浮底栏（搜索 / 工具动作）：overlay 钉在卡片底，正文从底下穿过、胶囊采正文做糊。
                    if (bottomBar != null && hazeState != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                // 键盘抬起时，把「卡片因顶不钻进状态栏而抬不起来的差额」单独补给底栏：
                                // 只在绘制层平移底栏（不动卡片几何 / 不重排，遵守「键盘不驱动 sheet 几何」）。
                                // large 态卡片几乎不动、顶栏仍可见，底栏独自浮到键盘上沿；medium 态卡片已
                                // 抬满 → 差额≈0，底栏不会双抬。graphicsLayer 平移同样作用于命中测试。
                                .graphicsLayer {
                                    val progress = model.presentation.coerceIn(0f, 1f)
                                    val rawOverlap = (model.keyboardLift - navInsetPx).coerceAtLeast(0f)
                                    val cardLift = rawOverlap
                                        .coerceAtMost((model.available - model.height).coerceAtLeast(0f))
                                    translationY = -(rawOverlap - cardLift) * progress
                                },
                        ) {
                            bottomBar(hazeState)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val shell = constraints.maxHeight.toFloat()
            // 只测一趟：卡片高度 = min(内容高, cap)。短内容贴合内容高，长内容夹在停靠点，
            // 滚动容器视口就是卡片高（不会出现「底部内容滚不到」）。
            val cap = model.height.coerceIn(0f, caps.available).roundToInt().coerceAtLeast(0)
            val card = measurables[0].measure(
                Constraints(maxWidth = constraints.maxWidth, maxHeight = cap),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                // 摆位只按导航栏：键盘那一段由绘制层的 `lift` 补，测量 / 布局不跟 inset 走。
                card.place(x = 0, y = (shell - navInsetPx - card.height).roundToInt())
            }
        }
    }
}

/** 入场浮起门的普通字段：只在绘制阶段读写，不需要快照。 */
private class RisenFlag {
    var value = false
}

/**
 * Sheet 固定悬浮顶栏：手柄 + 居中标题 + 左右两枚胶囊按钮（FlClash compact 工具栏同款）。
 *
 * 结构：**手柄行 + 工具行**。工具行 = 左（内建 ✕ 关闭）+ 中（标题）+ 右（动作胶囊组）。
 * 标题**真正居中**：以整条宽度为中心（Flutter `NavigationToolbar.centerMiddle` 同款），
 * 左右两枚胶囊宽度不同时也不会把标题挤偏；标题太长时向相邻一侧避让，不压在按钮上。
 *
 * 底是**整条毛玻璃**（手柄区 + 工具行一起糊），底部渐隐（FlClash `FloatingHeader` 同款）：
 * 内容从顶栏下方穿过时被糊住、并在底部渐隐，读起来仍像一页浮在内容上。模糊源是 **sheet 自己的
 * 滚动内容**（[hazeState]），所以内容滚到顶栏下时是糊的——与页面顶栏糊列表同一件事。
 * 胶囊按钮另有一层自己的模糊（`TopBarCapsuleBlurRadius` / `TopBarCapsuleHazeAlpha`），
 * 与页面顶栏的胶囊同一套参数。
 *
 * 常显：不做滚动淡入淡出（页面顶栏那套随收拢淡入是页面自己的行为）。
 */
@Composable
private fun SheetTopBar(
    title: String,
    actions: (@Composable RowScope.() -> Unit)?,
    dragHandle: Boolean,
    onHandleClick: (() -> Unit)?,
    onClose: () -> Unit,
    horizontalPadding: Dp,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    val surface = pageSurfaceColor()
    val blurRadius = TopBarBlurRadius
    // 整条底：手柄区与工具行一起糊，底部渐隐让内容从下方穿过时不撞硬边。
    val background = if (hazeState != null && blurRadius > 0.dp) {
        Modifier.dynamicHazeEffect(hazeState, mask = sheetTopBarMask()) {
            blurEnabled(true)
            blurRadius(blurRadius)
            backgroundColor(surface.copy(alpha = TopBarHazeAlpha))
        }
    } else {
        Modifier.background(surface)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(background),
    ) {
        if (dragHandle) {
            SheetDragHandle(onClick = onHandleClick)
        }
        SheetToolbarRow(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SheetTopBarHeight)
                .padding(horizontal = horizontalPadding),
            title = title,
            leading = {
                // 左：内建关闭（单按钮胶囊）。直接关闭，不走「large → medium → 关闭」两段。
                TopBarActionGroup(color = cardSurfaceColor(), hazeState = hazeState) {
                    PressIconButton(onClick = onClose) {
                        Icon(
                            imageVector = LunoIcons.Close.vector,
                            contentDescription = stringResource(R.string.close),
                        )
                    }
                }
            },
            trailing = {
                // 右：动作组（多枚动作共用一枚胶囊）。
                if (actions != null) {
                    TopBarActionGroup(color = cardSurfaceColor(), hazeState = hazeState) { actions() }
                }
            },
        )
    }
}

/**
 * 工具行：左（关闭）+ 中（标题）+ 右（动作组）。
 *
 * 标题**以整条宽度为中心**（Flutter `NavigationToolbar.centerMiddle` 同款）：左右两枚胶囊
 * 宽度不同也不会把标题挤偏。标题放不下时向相邻一侧避让（先让右、再让左，Flutter 同序），
 * 不压在按钮上。
 */
@Composable
private fun SheetToolbarRow(
    title: String,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = with(LocalDensity.current) { CardInnerSpacing.toPx() }
    Layout(
        modifier = modifier,
        content = {
            Box(Modifier) { leading() }
            Box(Modifier) { trailing() }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = Constraints(
            minWidth = 0,
            maxWidth = width,
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val leadingPlaceable = measurables[0].measure(loose)
        val trailingPlaceable = measurables[1].measure(loose)
        val titleMaxWidth = (
            width - leadingPlaceable.width - trailingPlaceable.width - gap * 2
            ).coerceAtLeast(0f)
        val titlePlaceable = measurables[2].measure(
            Constraints(
                minWidth = 0,
                maxWidth = titleMaxWidth.toInt(),
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            ),
        )
        val height = maxOf(
            constraints.minHeight,
            leadingPlaceable.height,
            trailingPlaceable.height,
            titlePlaceable.height,
        )
        layout(width, height) {
            val top = (height - leadingPlaceable.height) / 2
            leadingPlaceable.place(0, top)
            trailingPlaceable.place(width - trailingPlaceable.width, top)
            // 居中摆位（Flutter `NavigationToolbar.centerMiddle` 同款）：先按整条宽度的
            // 中线摆；右边撞到动作组就左让、左边撞到关闭钮就右让（Flutter 同序）。
            val leadingMargin = leadingPlaceable.width + gap
            var titleX = (width - titlePlaceable.width) / 2f
            if (titleX + titlePlaceable.width > width - trailingPlaceable.width) {
                titleX = width - trailingPlaceable.width - titlePlaceable.width - gap
            } else if (titleX < leadingMargin) {
                titleX = leadingMargin
            }
            titlePlaceable.place(titleX.roundToInt(), (height - titlePlaceable.height) / 2)
        }
    }
}

/** 滚轮翻段：500ms 内的连续事件算同一次滚动；只有**真的翻了一段**才记时间。 */
private class WheelLatch {
    private var last = 0L

    fun canTurn(): Boolean = System.currentTimeMillis() - last >= SheetWheelTurnGapMillis

    fun markTurn() {
        last = System.currentTimeMillis()
    }
}

/**
 * reshape 动画期间底部圆角进度的量化档数：Squircle 的 outline 是 Path，每帧重建再做
 * path clip 是逐帧 CPU 开销；量化后相邻帧常落同一档、跳过重建。8 档在 ~250ms 的动画里
 * 每档约 30ms（底部圆角每档约 3-4dp），动效中不可辨。
 */
private const val ShapeProgressSteps = 8f
