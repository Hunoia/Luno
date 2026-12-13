package hunoia.luno.runtime.overlay.core

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.bridge.ui.windowManager
import hunoia.luno.core.AppContext
import hunoia.luno.core.runtime.Events
import hunoia.luno.core.runtime.PanelDismissedEvent
import hunoia.luno.runtime.surface.SurfaceController
import hunoia.luno.runtime.surface.SurfaceHandle
import hunoia.luno.runtime.surface.SurfaceKind
import hunoia.luno.core.LunoLog as Log

/**
 * 全屏面板悬浮窗宿主的公共骨架（TYPE_APPLICATION_OVERLAY）：可获焦 FrameLayout 容器
 * 接 BACK + 内嵌常驻组合的 ComposeView + [PanelLifecycleOwner] 挂靠。
 * 窗口全屏只当画布；组合常驻复用：让位只置 alpha 0 不可触摸并把 owner 降到 CREATED，关闭才移除。
 * owner 必须推到 RESUMED：collectAsStateWithLifecycle 与 LaunchedEffect 都要 STARTED 以上。
 *
 * 子类通过 [PanelContent] 提供组合内容，show/close 的编排差异与附加状态
 * （事件订阅、会话引用）留在子类，经 [teardownExtra] 等钩子接入。
 */
abstract class OverlayPanelHost(
    private val logTag: String,
    private val logPrefix: String,
) : SurfaceHandle {
    override val surfaceKind: SurfaceKind get() = SurfaceKind.PANEL

    /** 子类提供稳定 id（用于控制器注册 / 诊断）。 */
    abstract override val surfaceId: String

    protected val context: Context get() = AppContext.get()
    protected val wm: WindowManager get() = context.windowManager()
    protected val mainHandler = Handler(Looper.getMainLooper())

    protected var view: View? = null
    protected var attached = false
    protected var lifecycleOwner: PanelLifecycleOwner? = null

    /** 面板可见时为 true：保证 Shown/Dismissed 事件配对（重复 show 不重复发）。 */
    protected var shownEventPosted = false

    /** 组合注册的关闭动画执行体。组合常驻期间一直有效，**不得**在 show 里清空
     *  —— LaunchedEffect(Unit) 只注册一次，清了就再没人注册回来。 */
    protected var closeAnimated: (() -> Unit)? = null

    /** 退场动画播完 / 直接关闭 / BACK 的最终落点：移窗 + 销毁 owner + 清子类状态。 */
    protected abstract fun closeImmediate()

    /** BACK 键（容器获焦时 ACTION_UP）：子类决定先让组合消费还是直接播退场动画。 */
    protected abstract fun onBackKeyUp()

    /** 组合内容。实现里要显式限定宿主对象调用内部 Composable，避免解析成
     *  ComposeView.Content()（透传自身）无限递归，真机表现为打开即 StackOverflow。 */
    @Composable
    protected abstract fun PanelContent()

    /** addView 失败（权限被撤 / ROM 拒绝）的附加处理（如平台 Toast 引导授权）。 */
    protected open fun onAddViewFailed() {}

    /** resume 之后、origin 修正之前的挂载收尾（如订阅外部事件）。 */
    protected open fun onCompositionStarted() {}

    /** 回滚 / 关闭时清子类附加状态（事件退订、会话引用），在移窗与销毁 owner 之间调用。 */
    protected open fun teardownExtra() {}

    protected fun postDismissed() {
        if (!shownEventPosted) return
        shownEventPosted = false
        Events.post(PanelDismissedEvent())
    }

    /**
     * 挂载：owner + 可获焦 BACK 容器 + 常驻组合的 ComposeView，addView 后 resume。
     * addView 之后这段是裸的：owner.resume() 后组合的 LaunchedEffect / 收流才真正
     * 开跑，期间抛出会直接杀 :service 进程，故整段收口 + 回滚。
     */
    protected fun attach(): Boolean {
        val owner = PanelLifecycleOwner().also { it.create() }
        // ComposeView 是 final，不能子类化；用可获焦容器接 BACK，内嵌 ComposeView。
        val created = object : FrameLayout(context) {
            init {
                isFocusable = true
                isFocusableInTouchMode = true
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) onBackKeyUp()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        owner.attachTo(created)
        created.addOnAttachStateChangeListener(attachListener)
        val content = ComposeView(context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            // 组合常驻的关键：默认策略在窗口被摘掉时就释放组合，重新 addView 时
            // 不会重建，show() 的「!attached 重新挂原实例」分支只会得到空白板。
            // 随 owner 销毁，才对得上 [PanelLifecycleOwner] 「不随 detach 自动销毁」。
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { PanelContent() }
        }
        created.addView(
            content,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        if (!wm.safeAddView(created, layoutParamsFor())) {
            // 挂窗失败是预期竞态（权限被撤 / 服务重绑 / 重装后 token 作废），不是代码缺陷：
            // 记 WARN，别让它进故障记录与通知。见 `OverlayWindows.safeAddView` 的说明。
            Log.w(logTag, "$logPrefix addView failed (overlay permission or window rejected)")
            onAddViewFailed()
            owner.destroy()
            return false
        }
        try {
            view = created
            lifecycleOwner = owner
            SurfaceController.register(this)
            created.requestFocus()
            // 面包屑：后面几行的异常来自组合协程，try 抓不到；看到这行紧接着崩溃
            // 就说明是 resume 之后的异步段（LaunchedEffect / DataStore 收流）。
            Log.i(logTag, "$logPrefix attached, resuming owner (composition coroutines start here)")
            owner.resume()
            onCompositionStarted()
            correctWindowOrigin(created)
        } catch (t: Throwable) {
            // 故意兜 Throwable（含 Error）：此处唯一的目标是不让挂载失败变成进程崩溃。
            Log.e(logTag, "$logPrefix attach failed after addView, rolling back", t)
            rollbackAttach(created, owner)
            return false
        }
        return true
    }

    /**
     * 2038 悬浮窗的 LP y 原点实测在状态栏下沿。本窗口用 LAYOUT_IN_SCREEN 期望按
     * 屏幕坐标摆，但 ROM 行为不一：attach 后实测窗口顶边，非 0 就反向修正 lp.y。
     */
    protected fun correctWindowOrigin(created: View) {
        created.post {
            val current = view ?: return@post
            val location = IntArray(2)
            current.getLocationOnScreen(location)
            if (location[1] == 0) return@post
            val lp = current.layoutParams as? WindowManager.LayoutParams ?: return@post
            lp.y -= location[1]
            wm.safeUpdateViewLayout(current, lp)
        }
    }

    /**
     * 默认软隐藏：窗口保留，alpha 收底 + 不可触摸。
     * 需要自定义动画的子类可覆盖；语义必须保持「可恢复、不销毁组合」。
     */
    override fun softHide() {
        val current = view ?: return
        val lp = current.layoutParams as? WindowManager.LayoutParams ?: return
        // 窗口保留但已不可见：同步降 owner，采样 / 收流等可见性效果跟着停。
        setCompositionActive(false)
        if (lp.alpha == 0f && lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0) return
        lp.alpha = 0f
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { wm.safeUpdateViewLayout(current, lp) }
    }

    /** 默认恢复：alpha 回到 1 并恢复触摸。 */
    override fun restore() {
        val current = view ?: return
        val lp = current.layoutParams as? WindowManager.LayoutParams ?: return
        setCompositionActive(true)
        if (lp.alpha == 1f && lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0) return
        lp.alpha = 1f
        lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        runCatching { wm.safeUpdateViewLayout(current, lp) }
    }

    /** 软隐藏 / 恢复时同步组合生命周期：owner 降级后 `repeatOnLifecycle` 效果自停。 */
    protected fun setCompositionActive(active: Boolean) {
        if (active) lifecycleOwner?.resume() else lifecycleOwner?.pause()
    }

    /** 长态关闭：先补发配对事件，再移窗销毁。 */
    override fun detach() {
        postDismissed()
        removeAndTeardown()
    }

    /** 清宿主引用并销毁 owner（组合随之释放）；先 [teardownExtra] 再销毁。不移窗。 */
    protected fun teardownRefs() {
        SurfaceController.unregister(surfaceId)
        teardownExtra()
        view = null
        attached = false
        lifecycleOwner?.destroy()
        lifecycleOwner = null
        closeAnimated = null
    }

    /**
     * 关闭落点：先移窗再清引用。必须移窗：全屏可触摸窗留在屏幕上会挡住底下所有
     * 触摸，且 view 置 null 后就再也够不着它。view 为 null 时不做事（保持 close 的
     * 幂等语义：引用与 owner 原样保留）。
     *
     * 加固：`removeViewImmediate` 在部分 ROM（MIUI）上对全屏可获焦窗口可能不立即
     * 生效，移除后仍 attached 则用普通 `removeView` 重试一次，避免残留挡触摸。
     */
    protected fun removeAndTeardown() {
        val current = view ?: return
        val t0 = SystemClock.uptimeMillis()
        val wasAttached = current.isAttachedToWindow
        context.removeWindow(current)
        if (wasAttached && current.isAttachedToWindow) {
            Log.w(logTag, "$logPrefix removeViewImmediate left window attached, retrying removeView")
            runCatching { wm.removeView(current) }
        }
        if (current.isAttachedToWindow) {
            Log.w(logTag, "$logPrefix window still attached after remove (leak) elapsedMs=${SystemClock.uptimeMillis() - t0}")
        } else {
            Log.i(logTag, "$logPrefix window removed elapsedMs=${SystemClock.uptimeMillis() - t0}")
        }
        teardownRefs()
    }

    private val attachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            attached = true
        }

        override fun onViewDetachedFromWindow(v: View) {
            attached = false
        }
    }

    private fun rollbackAttach(created: View, owner: PanelLifecycleOwner) {
        removeAndTeardown(created, owner)
    }

    /**
     * 回滚「已 addView 但没挂完」的浮窗。销毁顺序与 closeImmediate 一致（先移窗再销毁
     * owner），但即使 view 引用尚未赋值也要清干净传入的 created。
     */
    private fun removeAndTeardown(created: View, owner: PanelLifecycleOwner) {
        teardownExtra()
        context.removeWindow(created)
        if (view === created) view = null
        if (lifecycleOwner === owner) lifecycleOwner = null
        attached = false
        closeAnimated = null
        owner.destroy()
    }

    protected fun layoutParamsFor() = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        flags = WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        width = WindowManager.LayoutParams.MATCH_PARENT
        height = WindowManager.LayoutParams.MATCH_PARENT
        gravity = Gravity.START or Gravity.TOP
        x = 0
        y = 0
    }
}
