package hunoia.luno.ui.component.input

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * 键盘收起后自动清焦点（ui-guidelines §4.1「输入指示」）：输入框不再保持高亮 / 光标，
 * 返回键恢复正常导航，不会出现「键盘没了、输入框还亮着」的半挂态。
 *
 * 所有带输入框的宿主统一调用一次：`LunoPage` / `LunoSheet` / `AnchoredDialog(Content)` /
 * 注释等浮层。它只在 **IME 已翻转为隐藏之后**清焦点，所以与「收起键盘先 `hide()`、
 * 不主动 `clearFocus()`」的时序契约不冲突（见 §3.2 第 7 条：hide 前清焦点会先断
 * `InputConnection`，平台会瞬断键盘再拉回）。
 *
 * **只在「可见 → 隐藏」的翻转上清**，跳过首次组合：宿主刚打开（弹窗 / 页面）时键盘往往还没
 * 起，`imeVisible` 初始就是 false——若首次组合就清，会把刚授予输入框的焦点清掉（`imeAutoShow`
 * 的弹窗踩过：打开瞬间焦点被清、键盘不弹）。故用 `wasVisible` 挡一下，只有 IME **先出现过、
 * 再消失**才清。
 *
 * 派生状态只看「可见 / 不可见」的翻转：IME inset 在键盘动画期间逐帧变化，直接读会让
 * 整屏逐帧重组。
 */
@Composable
fun ClearFocusOnImeHidden() {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(density, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            wasVisible = true
        } else if (wasVisible) {
            // IME 曾出现、现在隐藏 = 真正的「收起」翻转，才清焦点。首次组合（wasVisible 仍
            // false、键盘还没起）不进来，不清掉刚授予的焦点。
            wasVisible = false
            focusManager.clearFocus()
        }
    }
}

/**
 * 弹层打开时显式拉起 IME（ui-guidelines §3.2-7）。`imeAutoShow` / `startOnIme` 的弹层内置，
 * 调用方在内容里用 [FocusWhenWindowReady] 请求焦点即可。
 *
 * **不要用窗口的 `SOFT_INPUT_STATE_ALWAYS_VISIBLE` 拉起**：它是窗口存活期内的属性变更，系统
 * 可能按「窗口获得焦点」直接显示键盘、跳过 IME 的入场动画（也被实测直接忽略），表现就是键盘
 * 没有上滑、瞬间出现。随后首个 `WindowInsets.ime` 一帧跳到最终值，gate 在它上面的卡片只能等
 * 键盘完全起来才滑上来（「键盘弹出后弹窗才滑上来」）。
 *
 * 正确时序：等窗口真正拿到焦点、输入框已建立编辑会话，再过一帧后显式 `show(ime)`。系统走完整
 * IME 动画，inset 从第一帧起逐帧派发，卡片 gate 才能与键盘同帧起播。Dialog 宿主取 Dialog
 * 窗口，透明 Activity 宿主回退到 Activity 窗口。
 */
@Composable
fun ShowImeOnOpen(enabled: Boolean = true) {
    if (!enabled) return
    val view = LocalView.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    LaunchedEffect(view) {
        view.awaitWindowFocus()
        view.awaitFirstDraw()
        // 两帧：内容里的 FocusWhenWindowReady 在聚焦后第 1 帧请求焦点，这里等它建立编辑会话再 show。
        withFrameNanos { }
        withFrameNanos { }
        // 已经被系统（上一个窗口 / 焦点变化）拉起来时不重复 show，避免打断进行中的动画。
        if (imeInsets.getBottom(density) > 0) return@LaunchedEffect
        val window = (view.parent as? DialogWindowProvider)?.window
            ?: view.context.findActivity()?.window
            ?: return@LaunchedEffect
        WindowInsetsControllerCompat(window, view).show(WindowInsetsCompat.Type.ime())
    }
}

/**
 * 窗口拿到焦点后再请求输入框焦点（`imeAutoShow` / `startOnIme` 弹层的首帧聚焦）。
 *
 * 冷启动时内容先组合、窗口后获焦：首帧 `requestFocus()` 发生在窗口还没有焦点时，Compose 的
 * 焦点请求会被丢掉，输入框拿不到编辑会话（IME 收到 `inputType=NULL`），键盘根本不弹，卡片只能
 * 等 `ImeBootstrapTimeoutMs` 超时后自己滑上来。等窗口聚焦后再请求，编辑会话才能正常建立。
 */
@Composable
fun FocusWhenWindowReady(focusRequester: FocusRequester) {
    val view = LocalView.current
    LaunchedEffect(focusRequester) {
        view.awaitWindowFocus()
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
    }
}

/** 等首帧真正画出来：服务端要先拿到 client visibility 才接受 `show(ime)`。 */
private suspend fun View.awaitFirstDraw() {
    suspendCancellableCoroutine { continuation ->
        val observer = viewTreeObserver
        val listener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (observer.isAlive) observer.removeOnPreDrawListener(this)
                if (continuation.isActive) continuation.resume(Unit)
                return true
            }
        }
        observer.addOnPreDrawListener(listener)
        continuation.invokeOnCancellation {
            if (observer.isAlive) observer.removeOnPreDrawListener(listener)
        }
    }
}

/** 等窗口真正拿到焦点：首帧 `requestFocus()` 时窗口可能还没有焦点，IME 请求会被丢掉。 */
private suspend fun View.awaitWindowFocus() {
    if (hasWindowFocus()) return
    suspendCancellableCoroutine { continuation ->
        val observer = viewTreeObserver
        val listener = object : ViewTreeObserver.OnWindowFocusChangeListener {
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                if (!hasFocus) return
                if (observer.isAlive) observer.removeOnWindowFocusChangeListener(this)
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
        observer.addOnWindowFocusChangeListener(listener)
        // 注册前刚好拿到焦点：监听器不会再收到变化，这里补一次检查。
        if (hasWindowFocus() && continuation.isActive) {
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
            continuation.resume(Unit)
        }
        continuation.invokeOnCancellation {
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 模态输入弹窗打开中的计数（ui-guidelines §3.2-7）。
 *
 * 输入弹窗是独立窗口，背后页面仍在自己的窗口里：键盘一出现，页面的 `imePadding()` /
 * 底栏 IME 让位就会跟着动，而弹窗窗口这时还是透明的（遮罩从 0 淡入、卡片还在下面），
 * 看到的就是背后列表 / 底栏闪一下。弹窗是模态的，背后页面在这期间**不需要**跟随键盘——
 * 计数 > 0 时页面内容把 `ime` 当 0（导航栏仍保留），冻结让位。
 *
 * 由 [FreezePageImeWhileActive] 在输入弹窗生命周期内 +1 / -1；页面骨架读 [active]。
 */
object ModalImeFreeze {
    private var depth by mutableIntStateOf(0)

    /** 是否有模态输入弹窗打开。读它会让页面在开 / 关时各重组一次。 */
    val active: Boolean
        get() = depth > 0

    internal fun acquire() {
        depth += 1
    }

    internal fun release() {
        depth = (depth - 1).coerceAtLeast(0)
    }
}

/** 输入弹窗在组合期冻结页面 IME 让位，离开时解冻（见 [ModalImeFreeze]）。 */
@Composable
internal fun FreezePageImeWhileActive() {
    DisposableEffect(Unit) {
        ModalImeFreeze.acquire()
        onDispose { ModalImeFreeze.release() }
    }
}

/**
 * 页面内容统一的 IME 让位（[ModalImeFreeze] 生效时把 `ime` 当 0）。
 *
 * `LunoPageList` / `LunoPageColumn` 与自持滚动的 `raw { }` 页面都调它；页面不再自己写
 * `if (ModalImeFreeze.active) Modifier else Modifier.imePadding()`（漏一处就会出现
 * 「输入弹窗背后列表闪一下」）。
 */
@Composable
fun Modifier.pageImePadding(): Modifier = if (ModalImeFreeze.active) this else this.imePadding()

/**
 * 非 Compose 输入控件（WebView / EditText）收键盘时清焦点：与 [ClearFocusOnImeHidden]
 * 同一口径，避免宿主各处自己写 `clearFocus()`。只在确认要收起键盘时调用。
 */
fun View.clearFocusForIme() {
    clearFocus()
}
