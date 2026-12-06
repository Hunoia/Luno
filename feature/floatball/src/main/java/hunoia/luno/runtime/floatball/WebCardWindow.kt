package hunoia.luno.runtime.floatball

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.mutableStateOf
import hunoia.luno.bridge.ui.changeSnapshot
import hunoia.luno.bridge.ui.imeBottomOrNull
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.bridge.ui.systemBarsSafeAreaOrNull
import hunoia.luno.config.model.WebCardHeightRange
import hunoia.luno.config.model.WebCardSettings
import hunoia.luno.config.model.WebCardWidthRange
import hunoia.luno.runtime.surface.SurfaceHandle
import hunoia.luno.runtime.surface.SurfaceKind
import hunoia.luno.ui.component.input.clearFocusForIme
import hunoia.luno.ui.component.menu.LunoMenuHost
import hunoia.luno.ui.theme.MotionFamily
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.ui.theme.motionMillis
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 搜索小窗：引擎勾了「小窗打开」后点按拉起的 WebView 悬浮窗。
 *
 * 真悬浮窗（TYPE_APPLICATION_OVERLAY）而不是 Activity：底层应用保持 resumed，
 * 卡外触摸原生穿透（[WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL]，点得到也打得动）。
 * Activity 方案做不到这一点——resumed 的 Activity 会把底下的应用压成 paused，
 * 穿透过去的触摸打不出任何反应。窗口可聚焦（WebView 输入框需要 IME）；
 * 卡外点击会把焦点还给点中的应用，卡内键盘随点按显隐。
 *
 * 生命周期同剪贴板悬浮窗（临时 Surface）：面板打开软隐藏、息屏 / 锁屏由宿主关闭、
 * 解锁不自动恢复。尺寸把 [WebCardSettings] 按横竖屏各存一份；位置同样按方向保存
 * 归一化坐标（首次居中），拖动松手 / 缩放结束落库。键盘弹出时卡片整体抬升，
 * 放不下才临时压缩高度，收起后恢复原 frame。
 */
internal class WebCardWindow(
    private val context: Context,
    private val host: Host,
) : SurfaceHandle {

    interface Host {
        fun onClose()

        fun onSettingsChanged(settings: WebCardSettings)
    }

    override val surfaceId: String = SURFACE_ID
    override val surfaceKind: SurfaceKind = SurfaceKind.TRANSIENT

    private val wm: WindowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    private var root: FrameLayout? = null

    /** 退场动画期间仍挂在系统上的旧窗口；新窗口进城前先摘掉，避免两层叠着淡出。 */
    private var exitingRoot: FrameLayout? = null

    private var settings: WebCardSettings = WebCardSettings()
    private var attached = false
    private var hidden = false

    /** 软隐藏时内容侧据此暂停 WebView / 收键盘；窗口本身仍保留复用。 */
    private val hiddenState = mutableStateOf(false)

    /** 导航目标：重复 show 只改这里，内容侧 LaunchedEffect(url) 跟着加载，不重建窗口。 */
    private val urlState = mutableStateOf("")

    /** 用户落位后的稳定 frame（不含键盘让位的临时压缩）。 */
    private var restingFrame: WebCardFrame? = null

    private var imeBottomPx = 0
    private var moving = false
    private var resizing = false

    // 拖动 / 缩放的起手缓存：每帧查 currentWindowMetrics 会拖慢跟手。
    private var gestureScreenW = 0
    private var gestureScreenH = 0
    private var gestureSafeArea = WebCardSafeArea()
    private var cachedSafeArea = WebCardSafeArea()

    private val remeasure =
        Runnable {
            if (!attached) return@Runnable
            val (screenW, screenH) = screenBounds()
            val safeArea = safeArea()
            val resting = restingFrame ?: return@Runnable
            restingFrame = WebCardGeometry.clamp(resting, screenW, screenH, safeArea)
            // IME 绝对值始终从 currentWindowMetrics 读：窗口 insets 事件只当触发信号。
            wm.imeBottomOrNull()?.let { imeBottomPx = it }
            if (!hidden && !moving && !resizing) applyImeGeometry()
        }

    fun isShowing(): Boolean = attached

    @SuppressLint("RtlHardcoded")
    private fun layoutParams(frame: WebCardFrame): WindowManager.LayoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        // 可聚焦（WebView 输入要 IME）+ 卡外穿透：NOT_TOUCH_MODAL 允许可聚焦窗口的
        // 窗口外触摸继续派发给底下的窗口。不设 NOT_FOCUSABLE。
        flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        width = frame.width
        height = frame.height
        gravity = Gravity.LEFT or Gravity.TOP
        alpha = 1f
        x = frame.x
        y = frame.y
    }

    /** 已挂窗则按新设置重摆；否则建窗。 */
    fun show(url: String, newSettings: WebCardSettings) {
        settings = newSettings.coerced()
        urlState.value = url
        if (attached) {
            restingFrame = frameForSettings()
            // 软隐藏（面板打开）期间再次触发搜索：更新目标并真正恢复可见。
            if (hidden) restore() else applyImeGeometry()
            return
        }
        exitingRoot?.let { context.removeWindow(it) }
        exitingRoot = null
        val resting = frameForSettings()
        restingFrame = resting
        // 与悬浮球 / 胶囊同构：FrameLayout 做窗口根、owner 挂根一处（见 createWindowRoot）。
        // 服务进程没有 Activity：ComposeView 在 attach 时向上找这三个 owner，缺一即崩。
        val (_, created) = FloatBallLifecycleOwner.createWindowRoot(context) {
            SideGestureTheme {
                LunoMenuHost {
                    WebCardContent(
                        url = urlState.value,
                        hidden = hiddenState.value,
                        onMoveStart = ::beginMove,
                        onMoveBy = ::moveBy,
                        onMoveEnd = ::finishMove,
                        onResizeStart = ::beginResize,
                        onResizeBy = ::resizeBy,
                        onResizeCommit = ::commitResize,
                        onClose = { close() },
                    )
                }
            }
        }
        root = created
        if (!wm.safeAddView(created, layoutParams(resting))) {
            root = null
            restingFrame = null
            return
        }
        attached = true
        hidden = false
        hiddenState.value = false
        created.setOnApplyWindowInsetsListener { v, insets ->
            // 系统栏 / 键盘变化：事件值参考系随窗口位置漂移，只当触发信号；
            // 合并一拍后按 currentWindowMetrics 的绝对值复测。
            scheduleRemeasure()
            v.onApplyWindowInsets(insets)
        }
        created.requestApplyInsets()
        created.post { playIntro(created) }
    }

    fun onConfigurationChanged() {
        if (!attached) return
        handler.removeCallbacks(remeasure)
        // 旋转 / 折叠会换掉屏幕坐标系：进行中的拖动 / 缩放立即作废，避免继续用旧屏尺寸的增量。
        moving = false
        resizing = false
        imeBottomPx = 0
        gestureScreenW = 0
        gestureScreenH = 0
        gestureSafeArea = WebCardSafeArea()
        settings = settings.coerced()
        restingFrame = frameForSettings()
        applyImeGeometry()
    }

    /**
     * 关窗。退场按 `Floating` 家族播完再摘窗（时长取自档位，不写死常量，
     * 慢档下窗口不会在动画中途被拆掉）。
     */
    fun close(animated: Boolean = true) {
        val v = root
        val wasAttached = attached
        handler.removeCallbacks(remeasure)
        moving = false
        resizing = false
        imeBottomPx = 0
        restingFrame = null
        root = null
        attached = false
        if (v != null) {
            v.animate().cancel()
            if (animated) {
                v.pivotX = v.width / 2f
                v.pivotY = v.height / 2f
                v.animate().alpha(0f).scaleX(CLOSE_SCALE).scaleY(CLOSE_SCALE)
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
        if (wasAttached) host.onClose()
    }

    // ---- SurfaceHandle ----

    override fun softHide() {
        if (!attached) return
        hidden = true
        hiddenState.value = true
        imeBottomPx = 0
        handler.removeCallbacks(remeasure)
        val v = root ?: return
        v.animate().cancel()
        v.alpha = 0f
        v.clearFocusForIme()
        setInteractive(false)
    }

    override fun restore() {
        if (!attached) return
        val wasHidden = hidden
        hidden = false
        hiddenState.value = false
        val v = root ?: return
        v.animate().cancel()
        v.pivotX = v.width / 2f
        v.pivotY = v.height / 2f
        if (wasHidden) {
            v.alpha = 0f
            v.scaleX = RESTORE_SCALE
            v.scaleY = RESTORE_SCALE
            v.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setInterpolator(DecelerateInterpolator())
                .setDuration(motionMillis(MotionFamily.Floating).toLong())
                .start()
        } else {
            v.alpha = 1f
            v.scaleX = 1f
            v.scaleY = 1f
        }
        setInteractive(true)
        applyImeGeometry()
    }

    private fun setInteractive(enabled: Boolean) {
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val flags = if (enabled) {
            lp.flags and (
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                ).inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (flags == lp.flags) return
        lp.flags = flags
        wm.safeUpdateViewLayout(v, lp)
    }

    override fun detach() {
        handler.removeCallbacks(remeasure)
        if (attached) close(animated = false)
        exitingRoot?.let {
            context.removeWindow(it)
            exitingRoot = null
        }
        restingFrame = null
    }

    // ---- 几何 ----

    private fun screenBounds(): Pair<Int, Int> = wm.currentWindowMetrics.bounds.let { it.width() to it.height() }

    private fun safeArea(): WebCardSafeArea {
        // 查询失败沿用上一次的值，不要静默清成 0，否则卡片会溜进状态栏。
        wm.systemBarsSafeAreaOrNull()?.let {
            cachedSafeArea = WebCardSafeArea(top = it.top, bottom = it.bottom)
        }
        return cachedSafeArea
    }

    private fun dp2px(dp: Float): Int = (dp * density).roundToInt()

    private fun frameForSettings(): WebCardFrame {
        val (screenW, screenH) = screenBounds()
        return WebCardGeometry.restore(
            screenWidth = screenW,
            screenHeight = screenH,
            width = dp2px(settings.widthDp(landscape())),
            height = dp2px(settings.heightDp(landscape())),
            placement = settings.placement(landscape()),
            safeArea = safeArea(),
        )
    }

    private fun applyFrame(frame: WebCardFrame) {
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val before = lp.changeSnapshot()
        lp.width = frame.width
        lp.height = frame.height
        lp.x = frame.x
        lp.y = frame.y
        if (lp.changeSnapshot().contentEquals(before)) return
        wm.safeUpdateViewLayout(v, lp)
    }

    private fun applyImeGeometry() {
        if (!attached || hidden) return
        val resting = restingFrame ?: return
        val (screenW, screenH) = screenBounds()
        val safeArea = safeArea()
        val frame = if (imeBottomPx > 0) {
            WebCardGeometry.fitAboveIme(resting, imeBottomPx, screenW, screenH, safeArea)
        } else {
            WebCardGeometry.clamp(resting, screenW, screenH, safeArea)
        }
        applyFrame(frame)
    }

    private fun scheduleRemeasure() {
        handler.removeCallbacks(remeasure)
        handler.postDelayed(remeasure, SYSTEM_INSETS_REMEASURE_MS)
    }

    // ---- 拖动 ----

    /** 卡片可用的底边：键盘弹出时压到键盘上方，否则到导航栏安全区为止。 */
    private fun bottomLimit(screenHeight: Int, safeArea: WebCardSafeArea): Int {
        val barsBottom = screenHeight - safeArea.bottom
        return if (imeBottomPx > 0) min(barsBottom, screenHeight - imeBottomPx) else barsBottom
    }

    private fun beginMove() {
        moving = true
        val (screenW, screenH) = screenBounds()
        gestureScreenW = screenW
        gestureScreenH = screenH
        gestureSafeArea = safeArea()
    }

    /** 顶栏拖柄移位：增量改写窗口本身，松手才落库。 */
    private fun moveBy(dx: Float, dy: Float) {
        if (!moving) beginMove()
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val maxX = max(0, gestureScreenW - lp.width)
        val maxY = max(0, bottomLimit(gestureScreenH, gestureSafeArea) - gestureSafeArea.top - lp.height)
        val before = lp.changeSnapshot()
        lp.x = (lp.x + dx.roundToInt()).coerceIn(0, maxX)
        lp.y = (lp.y + dy.roundToInt()).coerceIn(gestureSafeArea.top, gestureSafeArea.top + maxY)
        if (lp.changeSnapshot().contentEquals(before)) return
        wm.safeUpdateViewLayout(v, lp)
    }

    /** 松手结算：位置按当前方向落库；键盘让位期间不把临时高度写回。 */
    private fun finishMove() {
        if (!moving) return
        moving = false
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val resting = restingFrame
        val (screenW, screenH) = screenBounds()
        val safeArea = safeArea()
        val frame = WebCardGeometry.snapToEdges(
            WebCardFrame(
                x = lp.x,
                y = lp.y,
                width = resting?.width ?: lp.width,
                height = resting?.height ?: lp.height,
            ),
            screenWidth = screenW,
            thresholdPx = dp2px(EDGE_SNAP_DP),
        ).let { WebCardGeometry.clamp(it, screenW, screenH, safeArea) }
        restingFrame = frame
        persistSettings(frame)
        applyImeGeometry()
    }

    // ---- 右下角手柄缩放 ----

    private fun beginResize() {
        resizing = true
        val (screenW, screenH) = screenBounds()
        gestureScreenW = screenW
        gestureScreenH = screenH
        gestureSafeArea = safeArea()
    }

    /** 增量改写窗口尺寸——没有「从快照重算」这一步，跳变无从发生。 */
    private fun resizeBy(dw: Float, dh: Float) {
        if (!resizing) beginResize()
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val marginPx = dp2px(RESIZE_MARGIN_DP)
        val maxW = dp2px(WebCardWidthRange.endInclusive).coerceAtMost(gestureScreenW - marginPx)
        val usable = max(0, bottomLimit(gestureScreenH, gestureSafeArea) - gestureSafeArea.top)
        val maxH = dp2px(WebCardHeightRange.endInclusive)
            .coerceAtMost(usable - marginPx)
            .coerceAtLeast(1)
        val minW = dp2px(WebCardWidthRange.start).coerceAtMost(maxW)
        val minH = dp2px(WebCardHeightRange.start).coerceAtMost(maxH)
        val before = lp.changeSnapshot()
        lp.width = (lp.width + dw.roundToInt()).coerceIn(minW, maxW)
        // 键盘可见时高度是临时压缩值：只接受宽度变化，避免把压缩高度落库。
        if (imeBottomPx <= 0) {
            lp.height = (lp.height + dh.roundToInt()).coerceIn(minH, maxH)
        }
        val maxX = max(0, gestureScreenW - lp.width)
        val maxY = max(0, usable - lp.height)
        lp.x = lp.x.coerceIn(0, maxX)
        lp.y = lp.y.coerceIn(gestureSafeArea.top, gestureSafeArea.top + maxY)
        if (lp.changeSnapshot().contentEquals(before)) return
        wm.safeUpdateViewLayout(v, lp)
    }

    /** 缩放松手落库：窗口像素 → dp 回写 settings（横竖屏各一份），宿主持久化。 */
    private fun commitResize() {
        if (!resizing) return
        resizing = false
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val resting = restingFrame
        val (screenW, screenH) = screenBounds()
        val safeArea = safeArea()
        // 键盘让位期间高度是临时压缩值：保留稳定高度，只接受宽度变化。
        val widthPx = lp.width
        val heightPx = if (imeBottomPx > 0) resting?.height ?: lp.height else lp.height
        settings = settings
            .withSize(
                landscape = landscape(),
                widthDp = widthPx / density,
                heightDp = heightPx / density,
            )
            .coerced()
        val frame = WebCardGeometry.clamp(
            WebCardFrame(lp.x, lp.y, widthPx, heightPx),
            screenW,
            screenH,
            safeArea,
        )
        restingFrame = frame
        persistSettings(frame)
        applyImeGeometry()
    }

    private fun persistSettings(frame: WebCardFrame) {
        val (screenW, screenH) = screenBounds()
        settings = settings.withPlacement(
            landscape = landscape(),
            placement = WebCardGeometry.placement(frame, screenW, screenH, safeArea()),
        )
        host.onSettingsChanged(settings)
    }

    private fun landscape(): Boolean = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun playIntro(v: View) {
        if (hidden) {
            v.alpha = 0f
            return
        }
        v.animate().cancel()
        v.pivotX = v.width / 2f
        v.pivotY = v.height / 2f
        v.alpha = 0f
        v.scaleX = INTRO_SCALE
        v.scaleY = INTRO_SCALE
        v.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setInterpolator(DecelerateInterpolator())
            .setDuration(motionMillis(MotionFamily.Floating).toLong())
            .start()
    }

    private companion object {
        const val SURFACE_ID = "web-card"

        /** 缩放上限再让出的屏边距：卡片不许顶满整屏。 */
        const val RESIZE_MARGIN_DP = 16f

        /** 拖动松手时离左右屏边多近就吸附过去。 */
        const val EDGE_SNAP_DP = 24f

        const val INTRO_SCALE = 0.96f
        const val RESTORE_SCALE = 0.98f
        const val CLOSE_SCALE = 0.96f

        /** 系统栏 / 键盘 insets 事件的合并复测延迟。 */
        const val SYSTEM_INSETS_REMEASURE_MS = 32L
    }
}
