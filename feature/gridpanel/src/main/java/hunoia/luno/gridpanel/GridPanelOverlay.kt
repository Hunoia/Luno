package hunoia.luno.gridpanel

import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.system.canDrawOverlays
import hunoia.luno.bridge.system.gotoOverlaySettings
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.config.model.GridPanelGeometry
import hunoia.luno.config.model.PanelKeyboardMode
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.singlePanelWidgetId
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.actionPanelId
import hunoia.luno.core.runtime.ActionSelectClosedEvent
import hunoia.luno.core.runtime.Events
import hunoia.luno.core.runtime.PanelShownEvent
import hunoia.luno.domain.action.ActionLibrary
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.domain.GridPanelCenter
import hunoia.luno.gridpanel.ui.ClipboardDragBarLayer
import hunoia.luno.gridpanel.ui.GridPanelDragGhostLayer
import hunoia.luno.gridpanel.widget.PanelAppWidgetHostView
import hunoia.luno.runtime.overlay.core.OverlayPanelHost
import hunoia.luno.ui.component.menu.LunoMenuHost
import hunoia.luno.ui.navigation.actions.LocalActionLibraryEntries
import hunoia.luno.ui.navigation.actions.LocalActionPanels
import hunoia.luno.ui.navigation.actions.LocalGridPanels
import hunoia.luno.ui.navigation.actions.LocalPanelRefIcon
import hunoia.luno.ui.navigation.actions.LocalSubGestures
import hunoia.luno.ui.theme.MotionFamily
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.ui.theme.motionMillis
import kotlinx.coroutines.launch
import hunoia.luno.bridge.ui.showActionToastLong as showToastLong
import hunoia.luno.core.LunoLog as Log

/**
 * 面板悬浮窗（TYPE_APPLICATION_OVERLAY）：网格 / 单功能两种内容模式共用同一 Surface。
 * 面板要「无障碍没开也能用」，a11y 窗口不行；代价是吃悬浮窗授权。
 * 窗口生命周期骨架见 [OverlayPanelHost]；这里只留面板自己的编排与组合内容。
 */
object GridPanelOverlay : OverlayPanelHost(
    logTag = LOG_TAG,
    logPrefix = "grid overlay",
) {

    override val surfaceId: String = "grid-panel"

    override fun softHide() = hide()

    override fun restore() = restoreVisibility()

    private const val TAG = LOG_TAG

    /** 挂窗失败后的补挂次数 / 间隔：覆盖 app-op 与窗口侧的短暂竞态，全部失败才引导授权。 */
    private const val MAX_ATTACH_RETRIES = 2
    private const val ATTACH_RETRY_DELAY_MS = 200L

    private var attachRetries = 0
    private var attachRetryRunnable: Runnable? = null

    // 组合消费的状态：重复 show 原位换面板/锚点。
    private var panelIdState by mutableStateOf("")

    /**
     * 编辑态：**窗口级单一实例**，随面板会话存在。
     *
     * 放在这里而不是 `GridPanelRoot` 的 remember 里：切换面板后可能残留旧的手势闭包，
     * 组合内状态会被旧闭包读到切换前的那一份（长按进不了编辑；编辑态点空白反而关面板）。
     * 单一实例保证任何一份闭包读写的都是当前编辑态。切换面板 / 重开 / 关闭都显式复位。
     */
    private val editModeState = mutableStateOf(false)
    private var anchorXState by mutableIntStateOf(0)
    private var anchorYState by mutableIntStateOf(0)

    /**
     * 面板打开时的前台应用快照（空串 = 桌面/无应用，null = 未采集）。
     * 面板自身是全屏 `TYPE_APPLICATION_OVERLAY`，挂上后无障碍 `windows` 会变空，
     * 「当前应用」类动作必须用打开面板前的那一刻，而不是点选时的实时解析。
     */
    private var foregroundHint: String? = null

    /** 组合注册的返回键处理器：返回 true 表示已消费（如退出编辑态）。 */
    private var backHandler: (() -> Boolean)? = null

    /** 选择页关闭后的抑制窗口截止时刻：返回下层应用的那次包切换事件不能当成
     *  「小部件拉起应用」而关掉面板。不能以 fromPackage == 本应用判断——包名
     *  tracker 是粘性的，只要用过一次选择页就停在 hunoia.luno，之后所有小部件
     *  拉起应用的事件都会被吞掉（表现为部分部件点击后面板不关闭）。 */
    private var suppressForegroundCloseUntil = 0L

    /**
     * 临时让位（标注打开 / 选择页）期间为 true：窗口还在但 alpha 0 不可触摸。
     * 让位不是关闭：不发 Dismissed、不清 shownEventPosted、不重置编辑态 / 前台快照，
     * 恢复时也不重发 Shown。只有真正关闭（closeImmediate）才收口会话。
     */
    private var yielded = false

    /** 当前面板的键盘行为；每次真正切换 / 打开面板时按配置刷新。 */
    private var keyboardMode = PanelKeyboardMode.Dismiss

    /** 返回键：优先让组合消费（编辑态退编辑），否则播退场动画关闭。 */
    fun dismissFromBack(): Boolean {
        if (!shownEventPosted) return false
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { dismissFromBack() }
            return true
        }
        val handled = backHandler?.invoke() == true
        if (!handled) (closeAnimated ?: { closeImmediate() }).invoke()
        return true
    }

    /**
     * 前台包变化：第三方桌面小部件的点击由 RemoteViews 内部处理，Luno 拿不到
     * 回调；它拉起新应用后只能靠窗口切换事件收口，否则全屏面板会一直盖在新应用上。
     */
    fun onForegroundPackageChanged(fromPackage: String, toPackage: String) {
        if (!shownEventPosted) return
        if (toPackage.isEmpty() || toPackage == context.packageName) return
        // 音量回弹球、灵动胶囊等都挂在 systemui/媒体系统插件包下，永远不是「部件拉起应用」。
        if (isSystemOverlayPackage(toPackage)) {
            Log.i(TAG, "foreground change ignored (system overlay target): $fromPackage -> $toPackage")
            return
        }
        // 关面板只认「部件刚被点过」：目标包等于 provider 包时给 1.5s，
        // 跨包拉起只给 800ms 短窗口。音量回弹球、灵动胶囊等系统级界面变化
        // 也会触发前台包变化，但它们通常没有部件点击，或落在短窗口之外。
        // 选择页刚关闭的窗口内同理（返回下层应用，无部件点击）。
        if (SystemClock.elapsedRealtime() < suppressForegroundCloseUntil) {
            Log.i(TAG, "foreground change suppressed (select page return): $fromPackage -> $toPackage")
            return
        }
        if (!PanelAppWidgetHostView.recentWidgetLaunch(toPackage)) {
            Log.i(TAG, "foreground change ignored (no matching widget tap): $fromPackage -> $toPackage")
            return
        }
        Log.i(TAG, "foreground change after widget tap, closing panel: $fromPackage -> $toPackage")
        (closeAnimated ?: { closeImmediate() }).invoke()
    }

    private val closedSubscriber: (ActionSelectClosedEvent) -> Unit = {
        // 选择页结束：面板回显（编辑态原样继续 —— 组合里的 editMode/localItems 都在）。
        suppressForegroundCloseUntil = SystemClock.elapsedRealtime() + 1_500L
        Log.i(TAG, "select closed, re-show panel=$panelIdState")
        show(panelIdState, anchorXState, anchorYState)
    }

    /**
     * 球侧直发的入口：容器不在线（无障碍没开）时球自己读配置再调这里。
     * 悬空引用（面板被删）静默收口，**空面板照常弹** —— 面板本体就是编辑入口。
     * 走容器的路径（触钮/侧滑/子手势）由 executor 解析面板后调 [show]。
     */
    fun showIfExists(actionSettings: ActionSettings, panelId: String, anchorX: Int, anchorY: Int) {
        val exists = actionSettings.actionGridPanels.panelById(panelId) != null ||
            singlePanelWidgetId(panelId) != null
        if (!exists) return
        show(panelId, anchorX, anchorY)
    }

    fun show(panelId: String, anchorX: Int, anchorY: Int) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show(panelId, anchorX, anchorY) }
            return
        }
        // 用户新一次触发：作废上一轮补挂，重新计数。
        resetAttachRetry()
        showNow(panelId, anchorX, anchorY)
    }

    /** [show] 的主线程实现；挂窗补挂走这里（不重置重试计数）。 */
    private fun showNow(panelId: String, anchorX: Int, anchorY: Int) {
        // 锁屏 / 息屏不开面板：TYPE_APPLICATION_OVERLAY 会被 keyguard 盖住，
        // 开了也只会在解锁后突然冒出；重试晚到屏幕已灭时同样要停（见 onAddViewFailed）。
        if (isKeyguardLocked() || !isScreenInteractive()) return
        // canDrawOverlays 是 AppOps 查询，不充「能否挂窗」的事实源：HyperOS 等 ROM 会在
        // 权限已授时偶发返回 false（同口径见 MainOverlayController 的有界重试）。这里只记
        // 日志、照常 attach；真挂不上由 onAddViewFailed 兜底引导，避免误跳设置页。
        if (!context.canDrawOverlays()) {
            Log.w(TAG, "grid overlay show: canDrawOverlays=false, attaching anyway panel=$panelId")
        }
        // 新一次展示不复用上一轮部件点击留下的拉起候选。
        if (!shownEventPosted) PanelAppWidgetHostView.clearTapCandidate()
        // 面板项里引用自身（旧数据/手改配置）：已经显示的就是这块面板，重复 show 只会
        // 重置锚点、重播入场；就地 no-op。但若此前只是临时让位（选择页返回），
        // 需要把窗口恢复可见，不能直接返回。
        if (shownEventPosted && panelId == panelIdState) {
            if (yielded) restoreVisibility()
            return
        }
        keyboardMode = keyboardModeFor(panelId)
        // 只在真正从「未显示」到「显示」时快照：窗口挂上后 windows 会被本面板挡住。
        // 选择页回显等仍处于 shown 状态的 show 保留首次快照。
        if (!shownEventPosted) {
            foregroundHint = hunoia.luno.runtime.surface.GestureCommand.snapshotForegroundApp?.invoke()
        }
        if (!shownEventPosted) {
            yielded = false
            setEditMode(false, "show-new")
        }
        panelIdState = panelId
        anchorXState = anchorX
        anchorYState = anchorY
        val current = view
        val windowReady = when {
            current == null -> attach()

            !attached -> {
                // 窗口被系统移除（ROM 激进清理）：原实例重新挂，组合未销毁直接复用。
                wm.safeAddView(current, layoutParamsFor()).also { ok ->
                    if (ok) correctWindowOrigin(current)
                }
            }

            else -> {
                restoreVisibility()
                true
            }
        }
        // 挂窗失败（悬浮窗权限被撤 / ROM 拒绝）：不要发 Shown —— 否则 FloatBallService
        // 的 panelCount 会 +1 而永远等不到配对的 Dismissed，球被永久隐藏。
        // attach() 失败时自己会走 onAddViewFailed；已有窗口复挂失败在这里补同一条收口。
        if (!windowReady || view == null) {
            if (current != null) onAddViewFailed()
            return
        }
        resetAttachRetry()
        // 第三方部件点击命中 Activity 型 PendingIntent 时，抬手就让面板开始退场，
        // 不再等 MIUI 延迟数百毫秒的前台窗口事件。
        PanelAppWidgetHostView.setLaunchCloseListener { closeForLaunch() }
        lifecycleOwner?.resume()
        if (!shownEventPosted) {
            shownEventPosted = true
            Events.post(PanelShownEvent())
        }
    }

    /**
     * 挂窗失败才是「打不开」的事实源：先有界补挂，仍失败再判权限。
     * 权限查询为 false 才引导去授权；为 true 说明是 ROM 拒绝窗口，不误跳设置页。
     */
    override fun onAddViewFailed() {
        if (attachRetries < MAX_ATTACH_RETRIES) {
            attachRetries += 1
            Log.w(TAG, "grid overlay addView failed, retry $attachRetries/$MAX_ATTACH_RETRIES")
            val retry =
                Runnable {
                    attachRetryRunnable = null
                    showNow(panelIdState, anchorXState, anchorYState)
                }
            attachRetryRunnable = retry
            mainHandler.postDelayed(retry, ATTACH_RETRY_DELAY_MS)
            return
        }
        resetAttachRetry()
        val granted = context.canDrawOverlays()
        Log.w(TAG, "grid overlay addView failed after retries, canDrawOverlays=$granted")
        if (granted) {
            // 权限在、窗口仍被 ROM 拒绝：给出失败反馈，但不要把用户送去已经开着的权限页。
            showToastLong(R.string.grid_panel_open_failed)
        } else {
            showToastLong(R.string.grid_panel_need_overlay_permission)
            context.gotoOverlaySettings()
        }
    }

    private fun resetAttachRetry() {
        attachRetryRunnable?.let(mainHandler::removeCallbacks)
        attachRetryRunnable = null
        attachRetries = 0
    }

    /** 编辑态让位：窗口隐身但保留（组合与 surface 都在，选择页叠在其上）。
     *  立即不可点，视觉淡出 150ms，播完 lp alpha 收底 —— 不再瞬间硬切。
     *  让位不是关闭：不发 Dismissed、不清 shownEventPosted（否则恢复后返回键 / 前景监听
     *  全部失效，选择页返回还会重拍前台快照把 Luno 自己当成当前应用）。 */
    private fun hide() {
        yielded = true
        PanelAppWidgetHostView.clearTapCandidate()
        PanelAppWidgetHostView.setLaunchCloseListener(null)
        val current = view ?: return
        val lp = current.layoutParams as? WindowManager.LayoutParams ?: return
        // 组合还在但已经看不见：停掉采样 / 收流等可见性效果，恢复时再拉起。
        setCompositionActive(false)
        if (lp.alpha == 0f) return
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        wm.safeUpdateViewLayout(current, lp)
        current.animate()
            .alpha(0f)
            .setDuration(motionMillis(MotionFamily.PanelCard).toLong())
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                // 能跑到这里 = 淡出完整播完（restore 会 cancel 本动画），lp alpha 安全收底。
                val settled = current.layoutParams as? WindowManager.LayoutParams ?: return@withEndAction
                settled.alpha = 0f
                wm.safeUpdateViewLayout(current, settled)
            }
            .start()
    }

    /**
     * 拉起别的 Activity（部件 / 待办弹窗）导致面板退场：**先交出焦点再播退场动画**。
     *
     * 面板窗口是 focusable 的悬浮窗，退场动画播完才移除；如果一直拿着焦点，新 Activity
     * 要等整段动画结束才拿到窗口焦点，键盘再晚一截才弹 —— 表现就是「点了没反应，弹窗/
     * 键盘过一会儿才出来」。降焦点不影响淡出画面，新窗口可以先获得焦点、IME 先起，
     * 两边并行后卡片正好在面板淡出时接上，也不会出现「面板没了、空白一瞬」的闪动。
     */
    private fun closeForLaunch() {
        val current = view
        val lp = current?.layoutParams as? WindowManager.LayoutParams
        if (current != null && lp != null &&
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE == 0
        ) {
            lp.flags = lp.flags or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            wm.safeUpdateViewLayout(current, lp)
        }
        (closeAnimated ?: { closeImmediate() }).invoke()
    }

    /** 组合的 onCloseAnimated 落点：移窗、销毁 owner（组合随之释放）。 */
    override fun closeImmediate() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { closeImmediate() }
            return
        }
        PanelAppWidgetHostView.clearTapCandidate()
        PanelAppWidgetHostView.setLaunchCloseListener(null)
        yielded = false
        setEditMode(false, "close")
        postDismissed()
        removeAndTeardown()
    }

    override fun onBackKeyUp() {
        dismissFromBack()
    }

    override fun onCompositionStarted() {
        Events.subscribe(ActionSelectClosedEvent::class, closedSubscriber)
    }

    override fun teardownExtra() {
        Events.unsubscribe(ActionSelectClosedEvent::class, closedSubscriber)
        resetAttachRetry()
        backHandler = null
        yielded = false
        setEditMode(false, "teardown")
    }

    /** 编辑态复位单口：记一条 d 级日志，方便以后查「编辑态自己消失了」。 */
    private fun setEditMode(value: Boolean, reason: String) {
        Log.d(TAG, "editState <- $value ($reason) panel=$panelIdState")
        editModeState.value = value
    }

    private fun restoreVisibility() {
        yielded = false
        val current = view ?: return
        val lp = current.layoutParams as? WindowManager.LayoutParams ?: return
        setCompositionActive(true)
        // hide() 让位时清掉了部件点击拉起监听，恢复可见必须重新挂回。
        PanelAppWidgetHostView.setLaunchCloseListener { closeForLaunch() }
        val targetFlags = (
            lp.flags and
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() and
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            )
            .withKeyboardMode()
        if (lp.alpha == 1f && targetFlags == lp.flags) {
            current.requestFocus()
            return
        }
        val wasHidden = lp.alpha != 1f ||
            (
                lp.flags and (
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    )
                ) != 0
        lp.flags = targetFlags
        if (!wasHidden) {
            // 只是键盘行为切换：不需要重播淡入。
            wm.safeUpdateViewLayout(current, lp)
            current.requestFocus()
            return
        }
        lp.alpha = 1f
        wm.safeUpdateViewLayout(current, lp)
        // 让位期间的淡出可能还在飞（同 instance 动画先取消），从 0 淡回到场。
        current.animate().cancel()
        current.alpha = 0f
        current.animate()
            .alpha(1f)
            .setDuration(motionMillis(MotionFamily.PanelCard).toLong())
            .setInterpolator(DecelerateInterpolator())
            .start()
        current.requestFocus()
    }

    override fun layoutParamsFor(): WindowManager.LayoutParams = super.layoutParamsFor().apply { flags = flags.withKeyboardMode() }

    private fun keyboardModeFor(panelId: String): PanelKeyboardMode {
        val settings = runCatching { GridPanelCenter.latestActionSettings() }.getOrNull()
            ?: return PanelKeyboardMode.Dismiss
        val widgetId = singlePanelWidgetId(panelId)
        return if (widgetId != null) {
            SinglePanelCatalog.resolve(settings, widgetId).keyboardMode
        } else {
            settings.actionGridPanels.panelById(panelId)?.keyboardMode ?: PanelKeyboardMode.Dismiss
        }
    }

    /** 保留键盘：面板仍可获焦（BACK 归面板），但不成为 IME 目标，键盘留在下层。 */
    private fun Int.withKeyboardMode(): Int = if (keyboardMode == PanelKeyboardMode.Keep) {
        this or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
    } else {
        this and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM.inv()
    }

    private fun isKeyguardLocked(): Boolean = runCatching {
        context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
    }.getOrDefault(false)

    /** 息屏判定：查询失败按「亮着」处理，不让一次异常把正常触发也吞掉。 */
    private fun isScreenInteractive(): Boolean = runCatching {
        context.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
    }.getOrDefault(true)

    @Composable
    override fun PanelContent() {
        SideGestureTheme {
            LunoMenuHost {
                // 配置直读 TuneConfig（跨进程 DataStore 门面），不依赖 a11y 运行态快照。
                // ---- 无障碍没开时面板照常渲染，这是无 a11y 可用的另一半。 ----
                // 这里兜底必须是 null 而不是 `TuneConfig.latestAction()`：本处拿配置就是为了门控渲染
                // （settings / library 为 null 就不画）。空默认会让首帧 panelById 落空，
                // GridPanelRoot 走「面板已删除」分支且不吃 appearance 动画，会糊一帧
                // 32% 黑遮罩；null 表示还没读到，此刻不渲染，出场交给 0→1 淡入。
                val actionSettings by hunoia.luno.gridpanel.domain.GridPanelCenter.actionSettings
                    .collectAsStateWithLifecycle(initialValue = null)
                val librarySettings by hunoia.luno.domain.action.ActionLibrary.settings
                    .collectAsStateWithLifecycle(initialValue = null)
                val subGestureSettings by hunoia.luno.domain.gesture.GestureConfig.subGestures
                    .collectAsStateWithLifecycle(initialValue = GestureConfig.latestSubGestures())
                val settings = actionSettings ?: return@LunoMenuHost
                val library = librarySettings ?: return@LunoMenuHost
                val landscape = LocalConfiguration.current.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val scope = rememberCoroutineScope()
                val singleRef = SinglePanelCatalog.resolveRef(context, settings, panelIdState)
                val resolvedPanel = singleRef?.second ?: settings.actionGridPanels.panelById(panelIdState)
                // 底栏成员：总开关 + 至少两块面板才渲染；否则连高度都不预留。
                val dockEntries = remember(settings) {
                    if (hunoia.luno.gridpanel.PanelDockCatalog.isVisible(settings)) {
                        hunoia.luno.gridpanel.PanelDockCatalog.entries(context, settings)
                    } else {
                        emptyList()
                    }
                }
                // 拖拽幽灵：跟着手指跨越面板边界，必须画在整个面板之上（格子会被裁剪）。
                val dragGhost = remember(panelIdState) { GridPanelDragGhost() }
                // 动作库为空会让库引用项掉图标、嵌套面板项显示裸 typeId。
                CompositionLocalProvider(
                    LocalActionLibraryEntries provides library.entries,
                    LocalActionPanels provides settings.actionPanels.panels,
                    LocalGridPanels provides settings.actionGridPanels.panels +
                        SinglePanelCatalog.shells(context, settings),
                    LocalPanelRefIcon provides { id ->
                        resolvePanelRefIcon(id, settings.actionGridPanels.panels)
                    },
                    LocalSubGestures provides subGestureSettings.subGestures,
                    // 自绘小部件里启动外部应用后，用同一个退场动画关掉面板。
                    LocalGridPanelClose provides { closeForLaunch() },
                    LocalGridPanelDragGhost provides dragGhost,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        GridPanelRoot(
                            panelId = panelIdState,
                            panel = resolvedPanel,
                            panelAppearance = resolvedPanel?.effectiveAppearance(settings.panelAppearance)
                                ?: settings.panelAppearance,
                            anchorX = anchorXState,
                            anchorY = anchorYState,
                            singleContent = singleRef?.first?.let { single ->
                                { metrics, editMode ->
                                    hunoia.luno.gridpanel.SinglePanelContent(
                                        panel = single,
                                        metrics = metrics,
                                        editMode = editMode,
                                    )
                                }
                            },
                            onCommitGeometry = singleRef?.first?.let { single ->
                                { geometry: GridPanelGeometry ->
                                    scope.launch {
                                        hunoia.luno.gridpanel.domain.GridPanelCenter.updateSinglePanel(single.widgetId) {
                                            if (landscape) it.copy(landscape = geometry) else it.copy(portrait = geometry)
                                        }
                                    }
                                }
                            },
                            dispatch = { action, x, y ->
                                val handled = hunoia.luno.runtime.surface.GestureCommand.forwardPanelTap
                                    ?.invoke(
                                        action,
                                        x,
                                        y,
                                        hunoia.luno.config.model.ColorSpec.Unset,
                                        foregroundHint,
                                    ) == true
                                // 动作面板（弧形菜单）是另一扇浮窗：网格面板先退场，
                                // 否则两层浮层叠在一起，点选也会落在被盖住的那一层上。
                                if (handled && action.actionPanelId() != null) {
                                    (closeAnimated ?: { closeImmediate() }).invoke()
                                }
                                handled
                            },
                            onPickItem = { pick ->
                                // 先让位再起选择页，否则面板会盖住新页并被误点；让位不可逆，
                                // 启动失败必须把面板放回来，否则窗口永远停在 alpha 0。
                                // 选择页路由由 :app 注入，面板模块不认识导航类型。
                                hide()
                                if (GridPanelCommand.openItemPicker?.invoke(pick) != true) {
                                    Log.e(TAG, "grid overlay start action select failed, restore panel")
                                    restoreVisibility()
                                }
                                true
                            },
                            onClose = { (closeAnimated ?: { closeImmediate() }).invoke() },
                            onCloseAnimated = { closeImmediate() },
                            onRegisterCloseAnimated = { callback -> closeAnimated = callback },
                            onRegisterBackHandler = { handler -> backHandler = handler },
                            dockEntries = dockEntries,
                            // 只换内容：不走 show()——不重挂窗、不重算前台快照、
                            // 不重过锁屏/悬浮窗权限检查、不重发 Shown/Dismissed（面板计数不动）。
                            onSwitchPanel = { id ->
                                // 换面板 = 退出编辑态（同步复位，不等重组）。
                                setEditMode(false, "switch:$id")
                                panelIdState = id
                            },
                            editState = editModeState,
                        )
                        GridPanelDragGhostLayer(dragGhost)
                        ClipboardDragBarLayer(dragGhost)
                    }
                }
            }
        }
    }
}

/**
 * 系统级前台包（音量球、灵动胶囊、媒体控制插件等）：它们也会改变前台窗口，
 * 不是小部件拉起应用，不能因此关面板。
 */
fun isSystemOverlayPackage(packageName: String): Boolean {
    val pkg = packageName.lowercase()
    return pkg.contains("systemui") ||
        pkg.contains("miui.misound") ||
        pkg.contains("miui.volume") ||
        pkg.contains("miui.mediaeditor") ||
        pkg == "com.android.media"
}
