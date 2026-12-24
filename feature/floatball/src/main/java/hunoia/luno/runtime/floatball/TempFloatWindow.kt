package hunoia.luno.runtime.floatball

import android.content.Context
import android.content.res.Configuration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.runtime.surface.SurfaceHandle
import hunoia.luno.runtime.surface.SurfaceKind
import hunoia.luno.ui.theme.MotionFamily
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.ui.theme.motionMillis
import kotlin.math.roundToInt

/**
 * 临时悬浮窗（剪贴板 / 当前界面 / 搜索小窗）共享的窗口生命周期：
 * 建根挂窗、退场动画、软隐藏 / 恢复、长态摘窗，以及窗口坐标换算的公共口径。
 *
 * 三种卡片的内容与几何策略不同，子类只负责 [layoutParams]、卡片内容与状态钩子；
 * 窗口根 / owner / 安全挂窗 / 退场动画不再各写一份（ui-guidelines §1.1）。
 */
internal abstract class TempFloatWindow<S : Any>(
    protected val context: Context,
    initialSettings: S,
) : SurfaceHandle {

    protected val wm: WindowManager = context.getSystemService(WindowManager::class.java)
    protected val density: Float = context.resources.displayMetrics.density

    protected var root: FrameLayout? = null
        private set

    /** 退场动画期间仍挂在系统上的旧窗口；新窗口进城前先摘掉，避免两层叠着淡出。 */
    private var exitingRoot: FrameLayout? = null

    protected var settings: S = initialSettings
    protected var attached: Boolean = false
        private set

    override val surfaceKind: SurfaceKind = SurfaceKind.TRANSIENT

    protected val isLandscape: Boolean
        get() = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    open fun isShowing(): Boolean = attached

    open fun onConfigurationChanged() {}

    /** 窗口根参数；挂窗时只取一次。 */
    protected abstract fun layoutParams(): WindowManager.LayoutParams

    @Composable
    protected abstract fun TempFloatCard()

    protected open val introScale: Float = 0.85f

    protected open val closeScale: Float = 0.85f

    /** 已挂窗时再次 show：默认重摆几何。 */
    protected open fun onWindowAlreadyShown() {}

    /** 首次挂窗前（根参数构造前）调用。 */
    protected open fun onBeforeAttach() {}

    /** 根刚挂上系统：子类可在此挂 insets / 输入法监听。 */
    protected open fun onRootAttached(v: FrameLayout) {}

    /** 根挂上并完成首帧布局后调用：默认只播进场动画。 */
    protected open fun onWindowReady(v: FrameLayout) {
        playIntro(v)
    }

    protected open fun onWindowAddFailed() {}

    /** 关窗时复位子类状态（在摘窗 / 播退场动画之前调用）。 */
    protected open fun onWindowReset() {}

    protected open fun onDetached() {}

    protected open fun onClosed() {}

    protected fun showWindow(
        newSettings: S,
        onBeforeShow: () -> Unit = {},
    ) {
        settings = newSettings
        onShowStarted()
        onBeforeShow()
        if (attached) {
            onWindowAlreadyShown()
            return
        }
        exitingRoot?.let { context.removeWindow(it) }
        exitingRoot = null
        onBeforeAttach()
        // 与悬浮球 / 胶囊同构：FrameLayout 做窗口根、owner 挂根一处（见 createWindowRoot）。
        // 服务进程没有 Activity：ComposeView 在 attach 时向上找这三个 owner，缺一即崩。
        val (_, created) = FloatBallLifecycleOwner.createWindowRoot(context) {
            SideGestureTheme { TempFloatCard() }
        }
        root = created
        if (!FloatBallLifecycleOwner.safeAddWindow(wm, created, layoutParams())) {
            root = null
            onWindowAddFailed()
            return
        }
        attached = true
        onRootAttached(created)
        created.post { onWindowReady(created) }
    }

    protected open fun onShowStarted() {}

    /**
     * 关窗。退场按 `Floating` 家族播完再摘窗（时长取自档位，不写死常量，
     * 慢档下窗口不会在动画中途被拆掉）。
     */
    fun close(animated: Boolean = true) {
        val v = root
        val wasAttached = attached
        onWindowReset()
        root = null
        attached = false
        if (v != null) {
            v.animate().cancel()
            if (animated) {
                v.animate().alpha(0f).scaleX(closeScale).scaleY(closeScale)
                    .setInterpolator(DecelerateInterpolator())
                    .setDuration(motionMillis(MotionFamily.Floating).toLong())
                    .withEndAction {
                        context.removeWindow(v)
                        if (exitingRoot === v) exitingRoot = null
                    }
                    .start()
                exitingRoot = v
            } else {
                context.removeWindow(v)
            }
        }
        if (wasAttached) onClosed()
    }

    // ---- SurfaceHandle ----

    override fun softHide() {
        if (!attached) return
        setWindowTouchable(false)
        root?.alpha = 0f
    }

    override fun restore() {
        if (!attached) return
        root?.alpha = 1f
        setWindowTouchable(true)
    }

    private fun setWindowTouchable(enabled: Boolean) {
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val notTouchable = (lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0
        if (enabled != notTouchable) return
        lp.flags = if (enabled) {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        wm.safeUpdateViewLayout(v, lp)
    }

    override fun detach() {
        onDetached()
        if (attached) close(animated = false)
        exitingRoot?.let {
            context.removeWindow(it)
            exitingRoot = null
        }
    }

    // ---- 几何公共口径 ----

    protected fun screenBounds(): Pair<Int, Int> {
        val bounds = wm.currentWindowMetrics.bounds
        return bounds.width() to bounds.height()
    }

    protected fun dp2px(dp: Float): Int = (dp * density).roundToInt()

    protected open fun playIntro(v: FrameLayout) {
        v.alpha = 0f
        v.scaleX = introScale
        v.scaleY = introScale
        v.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setInterpolator(DecelerateInterpolator())
            .setDuration(motionMillis(MotionFamily.Floating).toLong())
            .start()
    }
}
