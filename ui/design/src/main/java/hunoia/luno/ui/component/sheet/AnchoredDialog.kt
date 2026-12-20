package hunoia.luno.ui.component.sheet

import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import hunoia.luno.ui.component.input.ClearFocusOnImeHidden
import hunoia.luno.ui.component.input.FreezePageImeWhileActive
import hunoia.luno.ui.component.input.ShowImeOnOpen
import hunoia.luno.ui.component.menu.LunoMenuHost
import hunoia.luno.ui.component.panel.awaitPanelExitFrame
import hunoia.luno.ui.theme.DialogScrimAlpha
import hunoia.luno.ui.theme.ExtraLargeShape
import hunoia.luno.ui.theme.ImeBootstrapTimeoutMs
import hunoia.luno.ui.theme.ImeHideSettleTimeoutMs
import hunoia.luno.ui.theme.LargeGutter
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.LocalPageCardOpacity
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.pageSurfaceColor
import hunoia.luno.ui.theme.panelSpec
import hunoia.luno.ui.theme.tween
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 底部锚定弹层（ui-guidelines §4.4）：遮罩 + 底部卡片 + 进出场动画。
 *
 * 单一实现：所有 Dialog 形态的弹层都从这里出，页面 / 功能模块不再各写一套 `Dialog + Box + 卡片`。
 * [DialogCard] 只负责卡片本体（可单独用在全屏 Activity 里，如部件确认弹窗）。
 *
 * 关闭是**两段式**：内容里的 [dismiss] 只开始播退场，播完才回调 [onDismiss] 让宿主真正移除窗口。
 * 因此宿主不要在内容里同步卸载本弹层，否则退场被跳过（退化为瞬时消失）。
 *
 * 键盘（ui-guidelines §3.2-7）：**不设 `SOFT_INPUT_STATE_ALWAYS_VISIBLE`**。它是窗口存活期内的
 * 属性变更，系统可能按「窗口获得焦点」直接显示键盘、跳过 IME 入场动画（或被直接忽略），表现就是
 * 键盘没有上滑、瞬间出现；随后首个 `WindowInsets.ime` 一帧跳到最终值，gate 在它上面的卡片只能
 * 等键盘完全起来才滑上来。拉起键盘统一走 [ShowImeOnOpen]：窗口拿到焦点、输入框建立编辑会话后
 * 显式 `show(ime)`，系统走完整动画，等首个 IME inset 到达才起播卡片（`startOnIme`），同帧开始。
 * **卡片内容必须始终参与组合**：输入框聚焦发生在内容里，若把内容一起 gate 在 IME 之后就会死锁，
 * 只能等超时（曾是「弹窗打开慢 600ms、键盘随后才弹」的根因）。退场先 `hide()`，卡片退场播完
 * **等 `imeVisible=false` 再拆窗**（`ImeHideSettleTimeoutMs` 兜底）：拆窗会先断 `InputConnection`，
 * 平台重算 IME 把键盘下滑最后一段截断（「收到最后卡一下」）。窗口属性只在创建时设一次——逐帧改
 * 会重算 IME 可见性，把正在下滑的键盘重新拉起。
 */
@Composable
// ModifierParameter：cardModifier 是卡片自身的修饰符，不是组件根修饰符，故不命名为 modifier。
@android.annotation.SuppressLint("ModifierParameter")
fun AnchoredDialog(
    onDismiss: () -> Unit,
    cardModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(LargeGutter),
    properties: DialogProperties = AnchoredDialogProperties,
    imeAutoShow: Boolean = false,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val state = rememberAnchoredDialogState()
    // 输入弹窗打开期间冻结背后页面的 IME 让位：键盘先于卡片上滑时，页面列表 / 底栏不会跟着
    // 动（否则会从透明弹窗后面看到「闪一下」）。
    if (imeAutoShow) FreezePageImeWhileActive()

    ProvideModalLayer {
        Dialog(onDismissRequest = state::dismiss, properties = properties) {
            // 键盘收起就清焦点：弹窗里的输入框不再保持高亮 / 光标（§4.1 输入指示）。
            // 放在 Dialog 域内 → 用的是弹窗自己的焦点管理器；只在 IME 已翻转为隐藏后触发，
            // 与「hide 前不主动 clearFocus」的时序契约不冲突。
            ClearFocusOnImeHidden()
            // 自动弹键盘的弹层：等窗口聚焦后显式 show(ime)，不要依赖事后设的
            // SOFT_INPUT_STATE_ALWAYS_VISIBLE（会跳过 IME 入场动画，见 ShowImeOnOpen）。
            ShowImeOnOpen(enabled = imeAutoShow)
            // Dialog 是独立窗口且半透明：ADJUST_NOTHING 让窗口不自己缩放/平移，
            // 键盘占位统一交给 imePadding()（否则两套让位叠加，内容被顶两截）。
            val view = LocalView.current
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            // 窗口属性只在窗口创建时设一次。**不要放进 SideEffect**：遮罩动画每帧重组，逐帧
            // setSoftInputMode / setDimAmount 都会触发一次窗口属性变更，系统就重算一轮 IME 可见性，
            // 已实测在关窗时把正在下滑的键盘重新拉起（ImeTracker: CONTROLS_CHANGED show），
            // 表现就是键盘「往回弹一下」。
            LaunchedEffect(dialogWindow) {
                val window = dialogWindow ?: return@LaunchedEffect
                // 关掉窗口 dim：它不跟退场动画走，会在窗口移除时硬切；遮罩改为 DialogScrim。
                window.setDimAmount(0f)
                // 只设一次 ADJUST_NOTHING，键盘由 ShowImeOnOpen 显式拉起。
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            }
            // Dialog 是独立窗口根：下拉菜单要挂 `LunoMenuHost` 才能提升到本窗口最上层。
            // 漏挂时 `LunoDropdownMenu` 会在组合阶段直接抛错（ui-guidelines §4.4.1）。
            LunoMenuHost {
                AnchoredDialogSurface(
                    state = state,
                    onDismiss = onDismiss,
                    cardModifier = cardModifier,
                    contentPadding = contentPadding,
                    // 自动弹键盘的弹层等 IME 首次可见再起播：窗口先获得焦点、键盘后到，
                    // 不 gate 就会「先出弹窗、键盘才弹出」，并且首帧 inset=0 会让卡片先画在屏幕底部。
                    // 内容始终参与组合（见 AnchoredDialogSurface），IME 才能被输入框拉起。
                    startOnIme = imeAutoShow,
                    content = content,
                )
            }
        }
    }
}

/**
 * 无窗口的弹层内容（透明 Activity 直接铺一屏时用，如部件待办编辑弹窗）。
 *
 * 与 [AnchoredDialog] 共用遮罩 / 卡片 / 两段式退场，只是不建 Compose `Dialog` 子窗口：
 * 弹窗内容与宿主 Activity 同属一个窗口，没有第二个窗口的焦点延迟；卡片进场与键盘上滑由
 * `startOnIme` 对齐，也不会出现「先画出卡片、IME inset 晚到一帧再把卡片顶上去」的双窗口闪动。
 * 宿主只需要在 `onCreate` 里设 `SOFT_INPUT_ADJUST_NOTHING`（**不要设 `ALWAYS_VISIBLE`**），
 * 键盘由 [ShowImeOnOpen] 在窗口聚焦后显式拉起。
 */
@Composable
// ModifierParameter：cardModifier 是卡片自身的修饰符，不是组件根修饰符，故不命名为 modifier。
@android.annotation.SuppressLint("ModifierParameter")
fun AnchoredDialogContent(
    onDismiss: () -> Unit,
    cardModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(LargeGutter),
    // true = 输入弹层：等 IME inset 首次可见再起播，卡片从键盘上方滑入，不再先画在屏幕底部、
    // 再被 inset 顶上去。键盘由 [ShowImeOnOpen] 显式拉起。只 gate 动画，内容始终组合
    // （否则输入框不存在，拉不起 IME）。
    startOnIme: Boolean = false,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val state = rememberAnchoredDialogState()
    // 输入弹层打开期间冻结宿主页面的 IME 让位（同 [AnchoredDialog] 的 imeAutoShow）。
    if (startOnIme) FreezePageImeWhileActive()
    // 键盘收起就清焦点（§4.1 输入指示）：与宿主 Activity 同窗口，清的是宿主焦点，
    // 只在 IME 已翻转为隐藏后触发。
    ClearFocusOnImeHidden()
    // 输入弹层（startOnIme = true）：同 [AnchoredDialog] 的 imeAutoShow，窗口聚焦后显式拉起。
    ShowImeOnOpen(enabled = startOnIme)
    // 透明 Activity 也是独立窗口根：与 [AnchoredDialog] 同口径挂菜单宿主。
    ProvideModalLayer {
        LunoMenuHost {
            AnchoredDialogSurface(
                state = state,
                onDismiss = onDismiss,
                cardModifier = cardModifier,
                contentPadding = contentPadding,
                startOnIme = startOnIme,
                content = content,
            )
        }
    }
}

/** [AnchoredDialog] / [AnchoredDialogContent] 的进场、退场与关闭状态。 */
private class AnchoredDialogState {
    internal var closing by mutableStateOf(false)
        private set

    /** 开始两段式退场；重复调用无副作用。 */
    fun dismiss() {
        if (!closing) closing = true
    }
}

/** 进场状态挂在组合里，退场播完再由 [AnchoredDialogSurface] 回调宿主。 */
@Composable
private fun rememberAnchoredDialogState(): AnchoredDialogState = remember { AnchoredDialogState() }

@Composable
// ModifierParameter：cardModifier 是卡片自身的修饰符，不是组件根修饰符，故不命名为 modifier。
@android.annotation.SuppressLint("ModifierParameter")
private fun AnchoredDialogSurface(
    state: AnchoredDialogState,
    onDismiss: () -> Unit,
    cardModifier: Modifier,
    contentPadding: PaddingValues,
    startOnIme: Boolean = false,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val closing = state.closing
    val dismiss = state::dismiss
    // 面板家族 spec：进出同长同曲线，不再分别写 170 / 140。
    val panelMotion = panelSpec()
    val view = LocalView.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }

    // 卡片内容必须**从第一帧就参与组合**：输入框的聚焦 / 拉起键盘都发生在内容里，
    // 若用 AnimatedVisibility 把内容一起 gate 到「IME 可见」之后，内容不存在就永远
    // 拉不起 IME，只能等超时兜底（实测每次开弹窗白等 600ms，键盘随后才弹）。
    // 因此这里始终组合内容，只用 progress 控制位移与透明度：等 IME 可见后再起播，
    // 卡片从键盘上方滑入，键盘与卡片同一时刻开始。
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (startOnIme) {
            // IME 拉起失败时不能一直不显示卡片：超时兜底，之后再走常规聚焦 / 补 show。
            withTimeoutOrNull(ImeBootstrapTimeoutMs) {
                snapshotFlow { imeVisible }.first { it }
            }
        }
        progress.animateTo(1f, panelMotion.tween())
    }

    // 关窗：卡片退场动画播完，还要等键盘收起再拆窗（§3.2-7「键盘收起回弹」）。
    // 拆窗会先销毁输入框 / `InputConnection`，平台重算 IME 会把键盘下滑的最后一段截断——
    // 表现就是「收到最后卡一下」。所以卡片退场后保持窗口（卡片已透明）等 `imeVisible=false`；
    // 窗口属性已不再在关窗时改动，不会触发 `CONTROLS_CHANGED show`。超时兜底，不能一直挡着。
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        if (imeVisible) {
            val imm = view.context.getSystemService(InputMethodManager::class.java)
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
        progress.animateTo(0f, panelMotion.tween())
        // 退场末帧先画出来再拆窗：animateTo 的续体在末帧提交前恢复（ui-guidelines §5.1）。
        awaitPanelExitFrame()
        if (imeVisible) {
            withTimeoutOrNull(ImeHideSettleTimeoutMs) {
                snapshotFlow { imeVisible }.first { !it }
            }
        }
        onDismiss()
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        // 遮罩单独一层：淡入淡出走 graphicsLayer（不每帧重建颜色），也不把卡片一起淡掉。
        // 尚未起播时不吃点击：内容已经在组合里等 IME，此时窗口可见性还没确立。
        DialogScrim(
            alpha = progress.value,
            onClick = if (progress.value > 0f) dismiss else null,
        )
        Box(
            // 底部 inset 取并集（ui-guidelines §3.2-3）：ime 已含导航栏，不能相加。
            // **必须直接用 inset 本身**：Compose 的 `WindowInsets.ime` 已经是键盘的逐帧动画值
            // （实测 0→819 逐帧派发），再叠一层 `animateDpAsState` 等于给同一个位移做两级低通，
            // 进场会慢半拍、退场会拖在键盘后面（「键盘收起时弹窗没有跟随」）。
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                    .union(WindowInsets.ime.only(WindowInsetsSides.Bottom)),
            ),
        ) {
            // 位移 / 透明度从自身测得的尺寸派生：不需要额外读卡片高度，也不会每帧重排。
            DialogCard(
                modifier = cardModifier.graphicsLayer {
                    translationY = (1f - progress.value) * size.height
                    alpha = progress.value
                },
                contentPadding = contentPadding,
            ) {
                content(dismiss)
            }
        }
    }
}

/** [AnchoredDialog] 的默认窗口约束：边到边（IME inset 才会派发到内容里，`imePadding()` 才有值）。 */
val AnchoredDialogProperties: DialogProperties
    get() = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    )

/**
 * 弹层遮罩层：`scrim` role × [DialogScrimAlpha]，铺满整屏（含系统栏底）。
 *
 * 单一实现：窗口的 `dimAmount` / `backgroundDimEnabled` 必须关掉（它不跟退场动画，会在窗口移除的
 * 那一帧硬切，表现就是关窗最后「背景一下子变亮」），遮罩统一由本组件画。
 * [onClick] 为空 = 不可点（纯视觉）；卡片本体自己吞点击（见 [DialogCard]），不会误触关闭。
 *
 * @param alpha 逐帧透明度（进场 / 退场动画传入），走 `graphicsLayer` 不重建颜色。
 */
@Composable
fun DialogScrim(
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    onClick: (() -> Unit)? = null,
) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = DialogScrimAlpha)
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(scrim)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                },
            ),
    )
}

/**
 * 底部锚定卡片（容器角色 + 实色底 + 内边距），只画卡片本身。
 *
 * 用 `Surface` 而不是 `background`：`contentColor` 会把 `LocalContentColor` 设成 `onSurface`，
 * 否则默认值是黑色，深色模式下未显式指定颜色的文字 / 图标（月历月份、导航箭头）会变黑（§2.2）。
 *
 * [modifier] 作用在卡片本体上（内边距之内），`heightIn` / `verticalScroll` 等由调用方追加。
 */
@Composable
internal fun DialogCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(LargeGutter),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier
            .padding(horizontal = PageGutter, vertical = PageGutter)
            .fillMaxWidth()
            .then(modifier),
        shape = ExtraLargeShape,
        color = pageSurfaceColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 吞掉卡片内的点击：遮罩的「点外部关闭」不能穿透到卡片空白处。
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            // dialog 是「滑上来的全屏内容面」，不是页面级列表：重置不透明度，卡片恒不透明。
            CompositionLocalProvider(LocalPageCardOpacity provides 1f) {
                content()
            }
        }
    }
}
