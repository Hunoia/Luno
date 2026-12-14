package hunoia.luno.runtime.overlay

import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.bridge.ui.windowManager
import hunoia.luno.core.LOG_TAG
import hunoia.luno.gesture.BuildConfig
import hunoia.luno.runtime.gesture.GestureHost
import hunoia.luno.runtime.overlay.core.WindowLayoutFactory
import hunoia.luno.core.LunoLog as Log

class MainOverlayController(
    private val host: GestureHost,
) {
    private var composeView: ComposeView? = null

    /**
     * ActionPanel 是否正在显示。为 false 时窗口收成 1x1,把常驻的全屏 RGBA_8888 buffer
     * (本机 1200x2670 ≈ 12.2MB)从常驻变成按需。
     *
     * 起始就是 false:`replaceContent` 只在手势按钮配置流发射时调用,那一刻面板必然是隐藏的,
     * 所以服务启动后不需要先占着 12MB 再缩回去。
     */
    private var panelVisible: Boolean = false

    /** 挂窗失败后重试用：内容与待执行的重试任务（都只在主线程读写）。 */
    private var pendingContent: (@Composable () -> Unit)? = null
    private var retryRunnable: Runnable? = null
    private var attachAttempts = 0
    private val handler = Handler(Looper.getMainLooper())

    fun replaceContent(content: @Composable () -> Unit) {
        pendingContent = content
        cancelRetry()
        attachAttempts = 0
        attach(content)
    }

    /**
     * 挂主 overlay 窗口。
     *
     * 失败几乎都是**预期竞态**（重装后无障碍 token 作废、权限被撤、服务重绑），不是代码缺陷，
     * 所以记 WARN（见 `OverlayWindows.safeAddView`）。但悬浮球有 `refreshWindowsLocked`
     * 自愈，主 overlay 没有——不重试就永久缺失，面板与指针光标全都出不来。
     *
     * 这里用的是 `TYPE_ACCESSIBILITY_OVERLAY`，token 随无障碍连接失效；`canDrawOverlays()`
     * 为 false 只说明此刻无障碍不在，不代表用户撤了「显示在其他应用上层」。所以不能像以前
     * 那样一看到 false 就永久放弃，改为**有界重试**覆盖一次正常的 unbind → bind 窗口；
     * 中间失败记 DEBUG，最终放弃才记 WARN，避免权限真被撤时刷屏。
     */
    private fun attach(content: @Composable () -> Unit) {
        val wm = host.context.windowManager()
        composeView?.let { host.context.removeWindow(it) }
        composeView = null
        val lp = WindowLayoutFactory.mainOverlayLayoutParams(fullScreen = panelVisible)
        val view = ComposeView(host.context).apply {
            setViewTreeLifecycleOwner(host)
            setViewTreeViewModelStoreOwner(host)
            setViewTreeSavedStateRegistryOwner(host)
            setContent { content() }
        }
        if (wm.safeAddView(view, lp)) {
            composeView = view
            attachAttempts = 0
            return
        }
        if (attachAttempts >= MAX_ATTACH_ATTEMPTS - 1) {
            Log.w(
                LOG_TAG,
                "main overlay addView still failing after $MAX_ATTACH_ATTEMPTS attempts; " +
                    "TYPE_ACCESSIBILITY_OVERLAY token invalid (service re-binding) or overlay permission revoked",
            )
            return
        }
        Log.d(LOG_TAG, "main overlay addView failed, retry ${attachAttempts + 1}/${MAX_ATTACH_ATTEMPTS - 1}")
        attachAttempts += 1
        val retry =
            Runnable {
                retryRunnable = null
                val latest = pendingContent ?: return@Runnable
                attach(latest)
            }
        retryRunnable = retry
        handler.postDelayed(retry, ATTACH_RETRY_DELAY_MS)
    }

    private fun cancelRetry() {
        retryRunnable?.let(handler::removeCallbacks)
        retryRunnable = null
    }

    /**
     * ActionPanel 显隐时调用。放大必须在 visible 翻 true **之前**完成：
     * ActionPanel 靠 onGloballyPositioned 拿 parentSize 摆菜单项，窗口还是 1x1 时
     * 头几帧会按 1x1 定位再跳回全屏。缩小由调用方等淡出结束后再发。
     */
    fun setPanelVisible(visible: Boolean) {
        if (panelVisible == visible) return
        panelVisible = visible
        applySize()
    }

    fun updateLayout() {
        if (panelVisible) applySize()
    }

    /** 只有尺寸真的变了才发跨进程 updateViewLayout。 */
    private fun applySize() {
        val view = composeView ?: return
        val wm = host.context.windowManager()
        val currentLp = view.layoutParams as? WindowManager.LayoutParams ?: return
        val desired = WindowLayoutFactory.mainOverlayLayoutParams(fullScreen = panelVisible)
        if (currentLp.width == desired.width && currentLp.height == desired.height) return
        currentLp.width = desired.width
        currentLp.height = desired.height
        currentLp.x = desired.x
        currentLp.y = desired.y
        wm.safeUpdateViewLayout(view, currentLp)
    }

    fun release() {
        if (BuildConfig.DEBUG) Log.i(LOG_TAG, "MainOverlayController release")
        cancelRetry()
        pendingContent = null
        composeView?.let { host.context.removeWindow(it) }
        composeView = null
    }

    private companion object {
        /** 有界重试的上限：约 3 秒，覆盖一次正常的 unbind → bind 窗口。 */
        const val MAX_ATTACH_ATTEMPTS = 6
        const val ATTACH_RETRY_DELAY_MS = 500L
    }
}
