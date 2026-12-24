package hunoia.luno.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import hunoia.luno.action.controller.ImageInserter
import hunoia.luno.action.controller.TextInserter
import hunoia.luno.clipboard.ClipboardCapture
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.model.AdvancedSettings
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.MiniWindowSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.config.model.miniWindowSettings
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.ImageInsertResult
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.domain.TextInsertResult
import hunoia.luno.core.domain.gridPanelId
import hunoia.luno.gridpanel.LastMediaApp
import hunoia.luno.quickaccess.launch.DisabledPackageEnabler
import hunoia.luno.quickaccess.launch.Launcher
import hunoia.luno.runtime.GestureCoordinator
import hunoia.luno.runtime.gesture.GestureHost
import hunoia.luno.runtime.overlay.RuntimePanelOverlay
import hunoia.luno.runtime.overlay.ScreenPickOverlay
import hunoia.luno.search.QuickLaunchFacade
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SideGestureService :
    AccessibilityService(),
    GestureHost {
    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    companion object {
        private var currentRef: java.lang.ref.WeakReference<SideGestureService>? = null
        var current: SideGestureService?
            get() = currentRef?.get()
            private set(value) {
                currentRef = if (value != null) java.lang.ref.WeakReference(value) else null
            }
    }

    override val context: android.content.Context get() = this
    override val accessibilityService: android.accessibilityservice.AccessibilityService get() = this
    override val coroutineScope = MainScope()

    private lateinit var gestureCoordinator: GestureCoordinator
    private val speechResultReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: android.content.Context,
                intent: Intent,
            ) {
                val text = intent.getStringExtra("text")?.takeIf { it.isNotEmpty() } ?: return
                val result = TextInserter.insertFocused(this@SideGestureService, text)
                if (result != TextInsertResult.Inserted &&
                    result != TextInsertResult.InsertedViaClipboard
                ) {
                    ClipboardCenter.writeTextImmediate(text, "speech_recognition")
                }
            }
        }
    private var speechReceiverRegistered = false
    private val disabledPackageEnabler by lazy {
        DisabledPackageEnabler(
            scopeProvider = { coroutineScope },
            log = { message ->
                hunoia.luno.core.LunoLog
                    .i(LOG_TAG, message)
            },
        )
    }

    override val runtimePanelOverlay by lazy {
        RuntimePanelOverlay(this)
    }

    /** 屏幕内容识别拾取窗：必须住在无障碍服务这一侧。
     *  非 lazy：构造时就要订阅面板开关事件，否则第一次从面板触发时会错过 Shown。
     *  引擎走进程内单例，SurfaceActionRuntime（悬浮球/网格面板）共享同一实例。 */
    private val ocrEngine: hunoia.luno.capability.ocr.PpOcrEngine =
        hunoia.luno.domain.ocr.OcrEngineHolder
            .get(this)

    /** 条码识别引擎：与 OCR 同源注入 ScreenPickOverlay，进程内单例。 */
    private val qrEngine: hunoia.luno.capability.qr.ZxingQrEngine =
        hunoia.luno.domain.qr.QrEngineHolder
            .get()

    /** 识别结果执行口：识屏与建议胶囊共用（+ 与 :app 的宿主实现同一份）。 */
    private val recognitionExecutor by lazy {
        hunoia.luno.recognition
            .AppRecognitionHost(this)
            .executor()
    }

    private val screenPickOverlay =
        ScreenPickOverlay(
            this,
            ocrEngine = ocrEngine,
            qrEngine = qrEngine,
            onSearch = { query ->
                hunoia.luno.quickaccess.QuickSearchActivity
                    .start(this, query)
            },
            onOcrResult = { ocr, a11y, image, ocrLoader, preferOcr ->
                hunoia.luno.ui.ocr.OcrResultActivity.start(
                    this,
                    hunoia.luno.ui.ocr.OcrResultPayload(
                        ocrText = ocr,
                        a11yText = a11y,
                        image = image,
                        ocrLoader = ocrLoader,
                        preferOcr = preferOcr,
                    ),
                )
            },
            onAnnotate = { bitmap ->
                hunoia.luno.annotate.ImageAnnotateActivity
                    .startWithBitmap(this, bitmap)
            },
            // 悬浮显示：识屏层只提交内容，窗口归浮球宿主（同一 :service 进程，直接进程内调用）。
            onFloatText = { text ->
                hunoia.luno.runtime.floatball.FloatBallService
                    .showTransientText(this, text)
            },
            onFloatImage = { jpeg ->
                hunoia.luno.runtime.floatball.FloatBallService
                    .showTransientImage(this, jpeg)
            },
            screenPickSettings = {
                if (::gestureCoordinator.isInitialized) {
                    gestureCoordinator.currentScreenPickSettings()
                } else {
                    hunoia.luno.config.model
                        .ScreenPickSettings()
                }
            },
            // 工具条建议槽与建议胶囊同一份规则：只读运行时快照，不在这里编译缓存。
            recognitionSettings = {
                if (::gestureCoordinator.isInitialized) {
                    gestureCoordinator.currentRecognitionSettings()
                } else {
                    hunoia.luno.config.model.recognition
                        .RecognitionSettings()
                }
            },
            recognition = { recognitionExecutor },
        )

    /** 屏幕标注浮层实例；onClosed 时置空。 */
    private var annotateOverlay: hunoia.luno.annotate.ui.AnnotateOverlay? = null

    /** 截屏 + 挂窗是异步的；在途时不允许重复开第二层。 */
    private var annotateOpening = false

    /** 标注截屏/挂窗任务：锁屏时连在途任务一起作废，避免锁屏后标注层才挂上来。 */
    private var annotateOpenJob: Job? = null

    /** 标注期间球/面板一直隐藏，避免盖在画布上（关层时恢复）。 */
    private var annotateSurfacesHidden = false

    /** 识别屏幕内容动作入口（动作执行已在 :service 进程直连）。返回是否成功弹起。 */
    fun showScreenPick(): Boolean {
        if (!isDispatchReady()) return false
        // 挂窗是同步的：锁屏/系统拒绝时直接返回失败，动作层才能给出正确结果。
        return screenPickOverlay.show()
    }

    /** 屏幕标注浮层（计划 2026-11-04-annotate）。
     *  进页默认穿透、不截屏：用屏幕尺寸占位文档坐标，尺寸在退出穿透重截后换成真实值。 */
    fun showScreenAnnotate(): Boolean {
        if (!isDispatchReady()) return false
        if (annotateOverlay?.isShown == true || annotateOpening) return true
        // 残留的旧浮层（open 失败 / 已 close 但宿主没清引用）必须先拆掉：
        // 直接新建会把它挂在屏幕上的窗口漏掉，还会多一层抢触摸的画布。
        annotateOverlay?.let {
            hunoia.luno.core.LunoLog
                .i(LOG_TAG, "annotate open: closing stale overlay")
            it.close("stale")
        }
        annotateOverlay = null
        annotateOpening = true
        // 整段标注期间收起自家球/面板：一来不进截图，二来不会盖在画布上抢触摸。
        hunoia.luno.runtime.surface.SurfaceController
            .softHideAll()
        annotateSurfacesHidden = true
        hunoia.luno.core.LunoLog
            .i(LOG_TAG, "annotate open: softHideAll→surfacesHidden=true")
        annotateOpenJob =
            coroutineScope.launch {
                var openedOk = false
                try {
                    kotlinx.coroutines.delay(64)
                    // 等一下自家浮层软隐藏完成，避免挂窗时抢触摸；不截屏了，尺寸只用来占位。
                    // 期间可能已经锁屏：此时不能再把标注层挂到 keyguard 上面。
                    if (isKeyguardLocked()) return@launch
                    val overlay =
                        hunoia.luno.annotate.ui.AnnotateOverlay(
                            service = this@SideGestureService,
                            // 浮层重截前会先隐藏自己两窗；自家 Surface 已在打开时收起，这里只负责抓图。
                            captureScreenshot = {
                                hunoia.luno.annotate.screenshot.AnnotateScreenshot
                                    .capture(this@SideGestureService)
                            },
                            onClosed = {
                                annotateOverlay = null
                                restoreAnnotateSurfaces()
                            },
                        )
                    annotateOverlay = overlay
                    // open() 现在是 suspend（先读偏好再挂窗）：保持 annotateOpening 到真正挂完，
                    // 否则读盘这几毫秒内再触发动作会建出第二个浮层。
                    val opened =
                        overlay.open(
                            imageWidth = resources.displayMetrics.widthPixels,
                            imageHeight = resources.displayMetrics.heightPixels,
                        )
                    if (opened) {
                        openedOk = true
                    } else {
                        annotateOverlay = null
                        hunoia.luno.core.LunoLog.w(
                            LOG_TAG,
                            "annotate overlay open failed",
                        )
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 构造 / 挂窗抛异常也必须复位 opening 并恢复被收起的自家 Surface，
                    // 否则标注入口永远被 annotateOpening 短路、球和面板也一直隐藏。
                    hunoia.luno.core.LunoLog.w(
                        LOG_TAG,
                        "annotate open failed: ${e::class.simpleName} ${e.message}",
                    )
                    runCatching { annotateOverlay?.close("open-failed") }
                    annotateOverlay = null
                } finally {
                    annotateOpening = false
                    if (!openedOk) restoreAnnotateSurfaces()
                }
            }
        return true
    }

    private fun restoreAnnotateSurfaces() {
        if (!annotateSurfacesHidden) return
        annotateSurfacesHidden = false
        hunoia.luno.runtime.surface.SurfaceController
            .restoreAll()
        hunoia.luno.core.LunoLog
            .i(LOG_TAG, "annotate restore: surfacesHidden cleared→restoreAll")
    }

    private fun isKeyguardLocked(): Boolean = runCatching {
        getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
    }.getOrDefault(false)

    /**
     * 锁屏收口：无障碍 overlay 会盖在 keyguard 上，锁屏时全部关闭、在途任务作废。
     * 解锁不自动恢复，需用户重新触发。
     */
    fun closeOverlaysForLock() {
        annotateOpenJob?.cancel()
        annotateOpenJob = null
        annotateOpening = false
        annotateOverlay?.close("lock")
        annotateOverlay = null
        restoreAnnotateSurfaces()
        screenPickOverlay.close()
    }

    /**
     * 全屏手势识屏入口：落到幽灵卡（不经过轻点取词 / 拖动框选）。
     * 后续拖动/抬手由 GlobalGestureRuntime 从同一股内核触摸流转发进来。
     */
    fun showScreenPickPortal(
        x: Int,
        y: Int,
        sessionId: String?,
    ): Boolean {
        if (!isDispatchReady()) {
            hunoia.luno.runtime.overlay.text.ScreenPickSessionRegistry
                .cancel(sessionId)
            return false
        }
        val preCapture =
            hunoia.luno.runtime.overlay.text.ScreenPickSessionRegistry
                .consume(sessionId)
        val shown = screenPickOverlay.showPortalAt(x, y, preCapture)
        if (!shown) {
            hunoia.luno.runtime.overlay.text.ScreenPickSessionRegistry
                .cancel(sessionId)
        }
        if (hunoia.luno.gesture.BuildConfig.DEBUG) {
            hunoia.luno.core.LunoLog
                .i(LOG_TAG, "screen pick portal at ($x,$y) shown=$shown")
        }
        return shown
    }

    fun moveScreenPickPortal(
        x: Int,
        y: Int,
    ) {
        screenPickOverlay.movePortal(x, y)
    }

    fun releaseScreenPickPortal(
        x: Int,
        y: Int,
    ) {
        screenPickOverlay.releasePortal(x, y)
    }

    /** 幽灵卡是否正在显示（抬手保留后，下一次按下由 overlay 自己处理）。 */
    fun isScreenPickPortalVisible(): Boolean = screenPickOverlay.isPortalActive

    /** 识屏拾取层是否在屏（普通框选态也算：此时长按由 overlay 自己处理）。 */
    fun isScreenPickVisible(): Boolean = screenPickOverlay.isShown

    /** 前台 Activity 是否 Luno 自身界面（设置/搜索/链接选择等）。 */
    fun isOwnUiForeground(): Boolean = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() == packageName

    /**
     * 触点是否落在 Luno 自家窗口上（浮球/面板/识屏层）：按 layer 从高到低找第一个
     * 包含触点的窗口，取它的包名。自家 overlay 的 root 偶发为空时继续往下找，
     * 交由调用方的面板/Surface 状态兜底。
     */
    fun isOwnWindowAt(
        x: Int,
        y: Int,
    ): Boolean {
        val own = packageName
        val currentWindows = runCatching { windows }.getOrNull() ?: return false
        for (window in currentWindows.sortedByDescending { it.layer }) {
            val bounds = android.graphics.Rect()
            window.getBoundsInScreen(bounds)
            if (!bounds.contains(x, y)) continue
            val pkg = runCatching { window.root?.packageName?.toString() }.getOrNull()
            if (pkg != null) return pkg == own
        }
        return false
    }

    /**
     * 剪贴板拖拽落点输入：在屏幕 (x,y) 下的输入框里直接写入文本（仅个别编辑器才用剪贴板粘贴兜底）。
     * 面板浮窗自己吞掉系统拖放事件，跨应用输入只能走无障碍节点（见 TextInserter）。
     */
    fun insertTextAt(
        text: String,
        x: Int,
        y: Int,
    ): TextInsertResult = TextInserter.insertAt(this, text, x, y)

    /**
     * 图片拖拽落点粘贴：先把本地副本写回剪贴板（拿到共享 URI），再粘进落点输入框。
     * 目标编辑器不支持图片粘贴时返回 Failed，由调用方静默收口。
     */
    suspend fun pasteImageAt(
        imagePath: String,
        mime: String?,
        x: Int,
        y: Int,
    ): ImageInsertResult {
        if (!hunoia.luno.clipboard.ClipboardCenter
                .copyImageFileToClipboard(imagePath, mime)
        ) {
            return ImageInsertResult.Failed
        }
        return ImageInserter.pasteAt(this, x, y)
    }

    override val advancedSettings: AdvancedSettings?
        get() =
            if (::gestureCoordinator.isInitialized) {
                gestureCoordinator.runtimeSettingsStore.snapshot().advancedSettings
            } else {
                null
            }

    /** 球直发网格面板：悬空引用（面板被删）静默收口，空面板照常弹（本体是编辑入口）。
     *  实现在 service 侧，避免 runtime 包直接依赖 gridpanel。 */
    fun showGridPanelDirect(
        action: StoredAction,
        anchorX: Int,
        anchorY: Int,
    ) {
        coroutineScope.launch {
            val panelId = action.gridPanelId() ?: return@launch
            val actionSettings =
                runCatching {
                    hunoia.luno.domain.tune.TuneConfig
                        .getAction()
                }.onFailure {
                    hunoia.luno.core.LunoLog
                        .w(LOG_TAG, "grid panel direct config read failed: ${it.message}")
                }.getOrDefault(
                    hunoia.luno.config.model.data
                        .ActionSettings(),
                )
            hunoia.luno.gridpanel.GridPanelOverlay.showIfExists(
                actionSettings,
                panelId,
                anchorX,
                anchorY,
            )
        }
    }

    override fun dispatchAction(
        action: StoredAction,
        idempotencyKey: String?,
        origin: hunoia.luno.core.domain.DispatchOrigin,
        onSettled: ((typeId: String, result: hunoia.luno.core.domain.ActionResult) -> Unit)?,
    ) {
        if (::gestureCoordinator.isInitialized) {
            gestureCoordinator.dispatchAction(action, idempotencyKey, origin, onSettled)
        }
    }

    /**
     * 悬浮球点按动作统一转发入口：动作分类在容器（见 GestureCoordinator.forwardBallTap）。
     * 网格面板项的点按也走这里（GestureCommand.forwardPanelTap 安装为同一入口）：
     * 与球点按同一条锚点链（BallTapActionEvent → 容器 runGestureActions 分类），
     * 子手势/音量刮擦/嵌套弧形面板项因此自动获得正确语义。
     * 面板浮窗自身没有手势会话（SAW 窗口，宿主是 a11y 服务），绝不能绕过容器直发。
     */
    fun forwardBallTap(
        action: StoredAction,
        anchorX: Int,
        anchorY: Int,
        colorSpec: ColorSpec,
        foregroundHint: String? = null,
    ): Boolean {
        if (!::gestureCoordinator.isInitialized) return false
        gestureCoordinator.forwardBallTap(action, anchorX, anchorY, colorSpec, foregroundHint)
        return true
    }

    /** 分发链就绪：coordinator 已初始化。供 DispatchService 跨进程查询。 */
    fun isDispatchReady(): Boolean = ::gestureCoordinator.isInitialized

    override fun onServiceConnected() {
        super.onServiceConnected()
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        onSetOverlay()
    }

    private fun onSetOverlay() {
        current = this
        hunoia.luno.runtime.overlay.core.AccessibilityOverlayHost
            .attach(this)
        ensureReportViewIds()
        if (!speechReceiverRegistered) {
            registerReceiver(
                speechResultReceiver,
                IntentFilter(hunoia.luno.quickaccess.SpeechRecognitionActivity.ACTION_SPEECH_RESULT),
                RECEIVER_NOT_EXPORTED,
            )
            speechReceiverRegistered = true
        }
        hunoia.luno.core.LunoLog.i(
            LOG_TAG,
            "service: onSetOverlay pid=${android.os.Process.myPid()}",
        )
        // 媒体「上次播放应用」常驻跟踪：面板关闭时媒体部件不组合，由服务常驻监听写入
        // LastMediaApp。幂等，onSetOverlay 只会真正注册一次。
        LastMediaApp.ensureListening(this)
        // debug-only 探测入口（app/src/debug 的 ScreenPickProbeReceiver）；release 恒为 null。
        ScreenPickProbe.hook = { x, y -> probeCapture(x, y) }
        // 剪贴板捕获的唯一监听点：常驻无障碍服务覆盖面大于球/面板，且不受应用窗口可见性限制。
        ClipboardCapture.start(coroutineScope)
        // 不在服务启动时预热 OCR：三份模型（det + 两档 rec）常驻要吃掉 native ~70MB、
        // GPU ~110MB，而识屏是低频动作。识屏层开窗时 ensureWarm()，加载藏在框选期间；
        // 空闲两分钟后引擎自行释放（见 PpOcrEngine.scheduleIdleRelease）。
        if (::gestureCoordinator.isInitialized) gestureCoordinator.onDestroy()
        gestureCoordinator = GestureCoordinator(this)
        // 球侧（:feature:floatball）经注入点下发命令，避免反向依赖宿主服务。
        hunoia.luno.runtime.surface.GestureCommand.showGridPanel = { action, anchorX, anchorY ->
            showGridPanelDirect(action, anchorX, anchorY)
        }
        hunoia.luno.runtime.surface.GestureCommand.forwardBallTap = { action, anchorX, anchorY, colorSpec ->
            forwardBallTap(action, anchorX, anchorY, colorSpec)
        }
        hunoia.luno.runtime.surface.GestureCommand.forwardPanelTap = { action, x, y, colorSpec, foregroundHint ->
            forwardBallTap(action, x, y, colorSpec, foregroundHint)
        }
        // 结果胶囊点击：走手势容器的执行口（无障碍执行器只在它那里），并回真实成败。
        hunoia.luno.runtime.surface.GestureCommand.dispatchCapsuleAction = { action, key, onSettled ->
            if (::gestureCoordinator.isInitialized) {
                gestureCoordinator.dispatchAction(
                    action = action,
                    idempotencyKey = key,
                    origin = hunoia.luno.core.domain.DispatchOrigin.CAPSULE,
                    onSettled = { _, result ->
                        onSettled(result is hunoia.luno.core.domain.ActionResult.Success)
                    },
                )
            } else {
                onSettled(false)
            }
        }
        // 网格面板是全屏浮层，挂上之后无障碍 `windows` 会变空；面板 show() 时先快照一次。
        hunoia.luno.runtime.surface.GestureCommand.snapshotForegroundApp = { getCurrentAppForWindow() }
        hunoia.luno.runtime.surface.GestureCommand.insertText = { text, x, y -> insertTextAt(text, x, y) }
        hunoia.luno.runtime.surface.GestureCommand.insertTextFocused = { text ->
            TextInserter.insertFocused(this, text)
        }
        hunoia.luno.runtime.surface.GestureCommand.submitFocused = {
            TextInserter.submitFocused(this)
        }
        hunoia.luno.runtime.surface.GestureCommand.pasteImageFocused = {
            ImageInserter.pasteFocused(this)
        }
        hunoia.luno.runtime.surface.GestureCommand.pasteImageAt = { path, mime, x, y ->
            pasteImageAt(path, mime, x, y)
        }
        hunoia.luno.runtime.surface.GestureCommand.showOcrSegmentText = { text ->
            hunoia.luno.domain.ocr.ClipboardOcrLauncher.launchSegmentText(this, text)
        }
        hunoia.luno.runtime.surface.GestureCommand.showClipboardOcr = { uri, mime ->
            hunoia.luno.domain.ocr.ClipboardOcrLauncher.launchImage(this, uri, mime) is
                hunoia.luno.core.domain.ActionResult.Success
        }
        // 长按建议球「立即扫一次当前界面」：扫描器惰性创建，开关判定在协调器侧。
        // 网格面板「加项」要起选择页：路由与宿主 Activity 都在 :app，面板模块只发中性请求。
        hunoia.luno.gridpanel.GridPanelCommand.openItemPicker = { pick ->
            // 横屏用 freeform 小窗打开选择页（复用现有小窗几何，含 MIUI 合成补偿）；
            // 竖屏维持全屏透明 Activity。面板让位/回显行为不变。
            val landscape =
                resources.configuration.orientation ==
                    Configuration.ORIENTATION_LANDSCAPE
            val options =
                if (landscape) {
                    Launcher.miniWindowActivityOptions(
                        context = this,
                        miniWindowSettings =
                        advancedSettings?.miniWindowSettings()
                            ?: MiniWindowSettings(),
                    )
                } else {
                    null
                }
            hunoia.luno.picker.ActionSelectHostActivity.start(
                this,
                hunoia.luno.actions.select.ActionSelect(
                    gridPanelId = pick.gridPanelId,
                    gridPanelPageIndex = pick.pageIndex,
                    gridPanelReplaceItemId = pick.replaceItemId.orEmpty(),
                ),
                options,
            )
        }
        gestureCoordinator.onSetOverlay()
    }

    /** debug 探测：在指定屏幕坐标跑一次快照+命中，把结果打到 logcat（tag 同 LOG_TAG）。 */
    private fun probeCapture(
        x: Int,
        y: Int,
    ) {
        coroutineScope.launch {
            val snapshot =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    runCatching {
                        hunoia.luno.runtime.overlay.text
                            .A11yTextSnapshotReader(
                                this@SideGestureService,
                                packageName,
                            ).capture(x, y)
                    }.onFailure {
                        hunoia.luno.core.LunoLog
                            .w(LOG_TAG, "probe capture failed: ${it.message}")
                    }.getOrNull()
                } ?: return@launch
            val tolerance = 8
            val hit =
                hunoia.luno.runtime.overlay.text.TextSnapshotOps
                    .hitText(snapshot, x, y, tolerance)
            val sb =
                StringBuilder(
                    "probe@($x,$y): leaves=${snapshot.leaves.size} " +
                        "charLeaves=${snapshot.leaves.count { it.hasCharGeometry }} " +
                        "images=${snapshot.images.size} layouts=${snapshot.layouts.size} complete=${snapshot.complete} " +
                        "pkg=${snapshot.targetPackage} hit=${hit?.text?.take(40)}",
                )
            snapshot.layouts.take(3).forEach { rect ->
                sb.append("\n  lay ").append(rect)
            }
            snapshot.leaves.forEach { leaf ->
                sb
                    .append("\n  leaf ")
                    .append(leaf.bounds)
                    .append(" cd=")
                    .append(leaf.fromContentDescription)
                    .append(' ')
                    .append(leaf.text.take(30))
            }
            snapshot.images.take(10).forEach { img ->
                sb.append("\n  img ").append(img.bounds)
            }
            hunoia.luno.core.LunoLog
                .i(LOG_TAG, sb.toString())
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!::gestureCoordinator.isInitialized) return
        gestureCoordinator.onAccessibilityEvent(event)
    }

    override fun onInterrupt() {
    }

    /**
     * 补上 `FLAG_REPORT_VIEW_IDS`。
     *
     * 情景识别靠 `findAccessibilityNodeInfosByViewId` 定向读内置浏览器顶部那条域名
     * （整棵树深度优先，带预算的遍历根本到不了标题栏）。但 XML 里的 flags 只在**服务被
     * 重新绑定**时生效：应用更新后用户没去开关无障碍，就仍是旧 flags，读地址栏恒为空，
     * 表现为「XWeb 页面拿不到真实链接、时灵时不灵」。运行时对齐一次就够了。
     */
    private fun ensureReportViewIds() {
        val info = runCatching { serviceInfo }.getOrNull() ?: return
        val required = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        if (info.flags and required != 0) return
        info.flags = info.flags or required
        val applied = runCatching { serviceInfo = info }.isSuccess
        hunoia.luno.core.LunoLog.i(
            LOG_TAG,
            "service: reportViewIds patched applied=$applied flags=${info.flags}",
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 注意：这里**不**释放常驻面板窗口。manifest 没声明 android:configChanges，
        // 无障碍服务不一定收得到这个回调（实测旋转后进程 PID 不变、回调未确认送达），
        // 靠它做旋转重建不可靠。旋转后的尺寸修正在 UI 层做 ——
        // QuickLaunchBody / GridPanel 监听 LocalConfiguration 的 orientation 变化后重算内容与图标尺寸。
        if (!::gestureCoordinator.isInitialized) return
        gestureCoordinator.onConfigurationChanged(newConfig)
    }

    override fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        super.onCreate()
        // 后台电量历史采集：与 DaemonService 共用引用计数，最后一个停止才注销。
        BatteryHistoryRecorder.start(this)
    }

    override fun onDestroy() {
        BatteryHistoryRecorder.stop(this)
        if (speechReceiverRegistered) {
            unregisterReceiver(speechResultReceiver)
            speechReceiverRegistered = false
        }
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDestroy()
        hunoia.luno.runtime.overlay.core.AccessibilityOverlayHost
            .detach()
        if (current === this) currentRef = null
        ClipboardCapture.stop()
        disabledPackageEnabler.release()
        if (::gestureCoordinator.isInitialized) gestureCoordinator.onDestroy()
        // 胶囊点击命令持在本服务里；服务销毁后球侧回落进程级 Surface 执行口，避免打到死实例。
        hunoia.luno.runtime.surface.GestureCommand.dispatchCapsuleAction = null
        runtimePanelOverlay.close()
        // 拾取窗持有全局面板事件订阅，必须显式退订。
        screenPickOverlay.release()
        // 标注浮层不随服务自动回收；关掉它并恢复被隐藏的球/面板。
        annotateOpenJob?.cancel()
        annotateOpenJob = null
        annotateOverlay?.close("service-destroy")
        annotateOverlay = null
        restoreAnnotateSurfaces()
        // 识别器随服务销毁释放（模型 native 资源）；下次服务重建会重新懒加载。
        ocrEngine.close()
        coroutineScope.cancel()
    }

    override fun nowInLauncher(): Boolean = QuickLaunchFacade.isLauncherPackage(this, getCurrentPackageName())

    override fun isLauncherPackage(packageName: String): Boolean = QuickLaunchFacade.isLauncherPackage(this, packageName)

    override fun requestEnableDisabledPackage(
        packageName: String,
        onResult: (Boolean) -> Unit,
    ) {
        disabledPackageEnabler.request(packageName, onResult)
    }

    override fun getCurrentPackageName(): String {
        val top = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!top.isNullOrBlank() && top != packageName) return top

        // 面板/浮层是自身 overlay 窗口：打开时「活动窗口」就是 Luno，
        // 会把「当前应用」污染成自身（小窗当前应用会小窗 Luno）。
        // 从窗口列表按层级找第一个非自身应用窗口（面板下的真实应用）；
        // 扫不到（如停在 Luno 主页、底层应用窗口已停止）再退回最近应用历史
        // （PreviousAppTracker 维护，已过滤自身 + 黑名单 + 不可启动）。
        val fromWindows =
            runCatching {
                windows
                    .sortedByDescending { it.layer }
                    .firstOrNull { w ->
                        w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                            runCatching { w.root?.packageName?.toString() }
                                .getOrNull()
                                ?.let { it != packageName && it != "com.android.systemui" } == true
                    }?.root
                    ?.packageName
                    ?.toString()
            }.getOrNull()
        if (!fromWindows.isNullOrBlank()) {
            if (hunoia.luno.gesture.BuildConfig.DEBUG) {
                hunoia.luno.core.LunoLog
                    .i(LOG_TAG, "currentPackage: window fallback=$fromWindows")
            }
            return fromWindows
        }

        // 不再回退最近应用历史：面板盖在桌面上/没有应用窗口时就是「无目标」，
        // 交给调用方决定提示；环境跟踪只吃上面的窗口扫描结果。
        if (hunoia.luno.gesture.BuildConfig.DEBUG) {
            hunoia.luno.core.LunoLog
                .i(LOG_TAG, "currentPackage: no non-self application window")
        }
        return ""
    }

    /**
     * 严格解析「当前应用」：最上层可见的 `TYPE_APPLICATION` 窗口。
     *
     * 面板/悬浮球是自家的 overlay 类型，天然不参与；Luno 的 Activity 在前台时
     * 会正常返回自身包名，允许小窗 Luno 自己。桌面或无应用窗口返回空串。
     */
    override fun getCurrentAppForWindow(): String {
        val appWindows =
            runCatching {
                windows.mapNotNull { window ->
                    // AccessibilityService.windows 只给出当前屏上的窗口；API 37 已移除
                    // isVisibleToUser()，这里用窗口类型 + 层级即可。
                    if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) {
                        return@mapNotNull null
                    }
                    val packageName =
                        runCatching { window.root?.packageName?.toString() }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                    ForegroundAppResolver.AppWindow(packageName = packageName, layer = window.layer)
                }
            }.getOrDefault(emptyList())

        val resolved =
            ForegroundAppResolver.resolve(appWindows) { packageName ->
                QuickLaunchFacade.isLauncherPackage(this, packageName)
            }
        if (hunoia.luno.gesture.BuildConfig.DEBUG) {
            hunoia.luno.core.LunoLog.i(
                LOG_TAG,
                "currentAppForWindow=${resolved.ifEmpty { "<none>" }} " +
                    "windows=${appWindows.map { it.packageName to it.layer }}",
            )
        }
        return resolved
    }
}
