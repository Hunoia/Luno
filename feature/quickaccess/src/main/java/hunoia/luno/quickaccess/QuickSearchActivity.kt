package hunoia.luno.quickaccess

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import hunoia.luno.bridge.system.ClipboardContent
import hunoia.luno.bridge.system.PackageChangeReceiver
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.DispatchOrigin
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.core.runtime.Events
import hunoia.luno.core.runtime.PanelDismissedEvent
import hunoia.luno.core.runtime.PanelShownEvent
import hunoia.luno.quickaccess.BuildConfig
import hunoia.luno.quickaccess.R
import hunoia.luno.quickaccess.panel.QuickSearchContent
import hunoia.luno.quickaccess.query.QuickSearchIndexProvider
import hunoia.luno.quickaccess.query.SOURCE_CALC
import hunoia.luno.quickaccess.query.SearchAction
import hunoia.luno.quickaccess.query.SearchResult
import hunoia.luno.runtime.dispatch.ActionDispatch
import hunoia.luno.runtime.environment.BroadcastObserver
import hunoia.luno.ui.component.menu.LunoMenuHost
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.ui.theme.UiAppearance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import hunoia.luno.core.LunoLog as Log

/**
 * 全屏透明搜索面板：状态栏、通知弹窗、键盘 insets 全部交还系统，
 * 全屏背景模糊只糊窗口背后，不影响状态栏。
 * 约定：singleTask + noHistory，重复触发走 onNewIntent（内容保留，不重置）。
 */
class QuickSearchActivity : ComponentActivity() {

    /** 带词打开：识屏幽灵卡「搜索」把识别文本带进来。 */
    private val initialQuery = mutableStateOf("")

    private val index by lazy { QuickSearchIndexProvider.get(applicationContext) }

    /** 面板开着时装卸应用：立即重扫，结果经 indexVersion 触发重搜。 */
    private val onPackageChanged: () -> Unit = {
        lifecycleScope.launch(Dispatchers.IO) { runCatching { index.invalidateApps() } }
    }

    /** 锁屏立即退场：熄屏后退场动画未必播完，直接 finish 并压掉转场。 */
    private val screenObserver by lazy {
        BroadcastObserver(context = this, onScreenOff = ::closeForLock)
    }

    /** 窗口级背景模糊：跟随外观设置的模糊 0 档（0 = 关闭）。 */
    private fun applyBlur() {
        if (UiAppearance.floatingBlurSetting.blurDp > 0) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes.blurBehindRadius = 80
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
    }

    private fun closeForLock() {
        if (isFinishing || isDestroyed) return
        closingState.value = true
        finishAfterExit()
    }

    override fun onStart() {
        super.onStart()
        // 锁屏兜底：外部 am start / 任务栈复用等入口也可能把面板拉起来。没有 showWhenLocked
        // 会落到 keyguard 之后、解锁后突然冒出，所以一律直接退场。
        if (keyguardLocked(this)) {
            Log.i(LOG_TAG, "QuickSearchActivity finish: keyguard locked")
            finish()
            return
        }
        screenObserver.register()
        PackageChangeReceiver.register(this, onPackageChanged)
    }

    override fun onStop() {
        screenObserver.unregister()
        PackageChangeReceiver.unregister(this, onPackageChanged)
        super.onStop()
    }

    /**
     * 剪贴板状态：窗口拿到焦点后读（取剪贴板要窗口焦点，onResume 时焦点通常还没到）。
     * 只记长度不记内容。
     */
    private val clipState = mutableStateOf<String?>(null)

    /** 锁屏态：锁屏时空页/搜索都不展剪贴内容（KeyguardManager 实时读，随焦点一起更新）。 */
    private val lockedState = mutableStateOf(false)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (BuildConfig.DEBUG) Log.i("LunoQuickSearch", "focus=$hasFocus")
        lockedState.value = runCatching {
            getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        }.getOrDefault(false)
        if (!hasFocus) return
        // singleTask 复用：requestClose 里摘的 blur 在这里补回，
        // 否则 200ms 内重开的面板没糊。新鲜 onCreate 走默认值，不受影响。
        applyBlur()
        // 剪贴板读取与入库都走唯一入口 ClipboardCenter（Shizuku 优先 + 自写抑制 + 入库规则），
        // 且必须离开主线程：主线程读剪贴板在部分 ROM 上是 binder 同步等待。
        lifecycleScope.launch {
            // 一次读取同时完成入库：refresh 返回同一份内容，不再 read 一次再 refresh 一次。
            val content = runCatching { ClipboardCenter.refresh() }.getOrNull()
            val text = (content as? ClipboardContent.Text)
                ?.text?.trim()?.takeIf { it.isNotEmpty() }
            clipState.value = text
            if (BuildConfig.DEBUG) Log.i("LunoQuickSearch", "clipLen=${text?.length}")
        }
    }

    internal val closingState = mutableStateOf(false)

    /** 图片搜索：PickImage 先记住目标包，选图回来再执行 ShareImage。 */
    private var pendingImagePackage: String? = null
    private val imageSearchLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val pkg = pendingImagePackage
        pendingImagePackage = null
        if (uri != null && !pkg.isNullOrBlank()) {
            executeAction(SearchAction.ShareImage(uri.toString(), pkg))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // 全屏背景模糊：Activity 在状态栏下层（BASE_APPLICATION），blur 只糊窗口背后的层，
        // 状态栏不受影响。模糊 0 档 = 关闭，窗口级 blur 一起摘（与 Haze 族同一语义）。
        applyBlur()
        if (BuildConfig.DEBUG) Log.i(LOG_TAG, "QuickSearchActivity onCreate taskId=$taskId")
        initialQuery.value = intent?.getStringExtra(EXTRA_QUERY).orEmpty()
        if (!shownEventPosted) {
            shownEventPosted = true
            Events.post(PanelShownEvent())
        }
        // 会话数据按 TTL 复用：只有距上次打开超过 10 分钟才丢弃，避免每次打开都
        // 重扫联系人/媒体/文件并重建拼音索引（大图库上约 0.5s CPU）。
        index.beginSession()
        // 数据准备放后台：首次输入不再卡主线程，且每次打开都刷新应用/快捷方式。
        lifecycleScope.launch(Dispatchers.IO) {
            index.ensureLoaded()
            runCatching { index.refreshApps() }
        }
        // 系统应用开关变化时重扫索引（搜索面板可能在服务进程里长时间存在）。
        lifecycleScope.launch(Dispatchers.IO) {
            hunoia.luno.domain.search.SearchCenter.showSystemApps.collect { visibility ->
                hunoia.luno.quickaccess.query.catalog.AppCatalog.setSystemAppsVisibility(visibility)
                index.invalidateApps()
            }
        }
        // 返回键不直接 finish：走退场动画。
        onBackPressedDispatcher.addCallback(
            this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = requestClose()
            },
        )
        setContent {
            SideGestureTheme {
                LunoMenuHost {
                    QuickSearchContent(
                        index = index,
                        clipboardText = clipState.value,
                        closing = closingState.value,
                        locked = lockedState.value,
                        onClose = { requestClose() },
                        onExitFinished = { finishAfterExit() },
                        onResult = { result, confirmedQuery ->
                            handleResultTap(result, confirmedQuery)
                        },
                        onAction = { action, confirmedQuery ->
                            if (action !is SearchAction.SetQuery) {
                                recordQuery(confirmedQuery)
                            }
                            executeAction(action)
                        },
                        onTogglePin = { query, key -> toggleResultPin(query, key) },
                        onOpenAppSettings = {
                            // 权限被勾不再询问时跳本应用详情页，手动开。
                            runCatching {
                                startActivity(
                                    Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        "package:$packageName".toUri(),
                                    ),
                                )
                            }
                        },
                        initialQuery = initialQuery.value,
                    )
                }
            }
        }
    }

    /** 结果点按统一入口：计算器复制、其余记历史后执行通用动作。 */
    private fun handleResultTap(result: SearchResult, confirmedQuery: String) {
        if (result.source != SOURCE_CALC) recordQuery(confirmedQuery)
        executeAction(result.primary)
    }

    private fun executeAction(action: SearchAction) {
        when (action) {
            is SearchAction.Run -> dispatchOrToast(action.action)

            is SearchAction.Open -> {
                val ok = runCatching { startActivity(action.intent) }.isSuccess
                if (!ok) showToast(hunoia.luno.core.bridge.R.string.launch_no_handler)
                requestClose()
            }

            is SearchAction.OpenUrl -> {
                if (!launchSearchUrl(this, action)) showToast(hunoia.luno.core.bridge.R.string.launch_no_handler)
                requestClose()
            }

            is SearchAction.InjectQuery -> {
                if (!launchInjectQuery(this, action)) showToast(hunoia.luno.core.bridge.R.string.launch_no_handler)
                requestClose()
            }

            is SearchAction.PickImage -> {
                pendingImagePackage = action.packageName
                runCatching { imageSearchLauncher.launch("image/*") }.onFailure {
                    pendingImagePackage = null
                    showToast(hunoia.luno.core.bridge.R.string.launch_no_handler)
                }
            }

            is SearchAction.ShareImage -> {
                val ok = runCatching {
                    val uri = action.uri.toUri()
                    val mime = contentResolver.getType(uri) ?: "image/*"
                    startActivity(
                        Intent(Intent.ACTION_SEND).apply {
                            type = mime
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            if (action.packageName.isNotBlank()) setPackage(action.packageName)
                        },
                    )
                }.isSuccess
                if (!ok) showToast(hunoia.luno.core.bridge.R.string.launch_no_handler)
                requestClose()
            }

            is SearchAction.Copy -> {
                copyText(action.text)
                requestClose()
            }

            is SearchAction.OpenNote -> {
                // 笔记编辑页在主进程：只带 noteId 拉起主界面，由 MainActivity 消费并导航。
                val intent = hunoia.luno.bridge.system.mainActivityIntent(
                    this,
                    mapOf(hunoia.luno.bridge.system.EXTRA_OPEN_NOTE_ID to action.noteId),
                )
                val ok = intent != null && runCatching { startActivity(intent) }.isSuccess
                if (!ok) showToast(hunoia.luno.core.bridge.R.string.launch_no_handler)
                requestClose()
            }

            is SearchAction.Share -> shareUri(action.uri, action.mime).also { requestClose() }

            // 由 QuickSearchContent 直接回填；万一走到这里不处理。
            is SearchAction.SetQuery -> Unit

            // 「每次询问」由面板层弹选择器，选完再回抛具体动作；走到这里说明选择器没接住。
            is SearchAction.AskContent -> Unit
        }
    }

    /** 分发 + 未就绪提示 + 成功关面板：点按与长按的 App/详情页共用。 */
    private fun dispatchOrToast(action: StoredAction) {
        lifecycleScope.launch {
            if (ActionDispatch.send(action, DispatchOrigin.QUICK_SEARCH)) {
                requestClose()
            } else {
                showToast(hunoia.luno.design.R.string.dispatch_service_not_ready)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask 重复触发：面板已在前台，保留当前内容；只重扫包列表，避免
        // 上次打开期间装卸的应用在复用时仍按旧索引搜不到。
        if (BuildConfig.DEBUG) Log.i(LOG_TAG, "QuickSearchActivity onNewIntent taskId=$taskId")
        intent?.getStringExtra(EXTRA_QUERY)?.takeIf { it.isNotBlank() }?.let {
            initialQuery.value = it
        }
        lifecycleScope.launch(Dispatchers.IO) { runCatching { index.invalidateApps() } }
    }

    override fun onDestroy() {
        if (BuildConfig.DEBUG) Log.i("LunoQuickSearch", "destroyed=${System.currentTimeMillis()}")
        if (shownEventPosted) {
            shownEventPosted = false
            Events.post(PanelDismissedEvent())
        }
        // 索引本身留在进程里复用；会话数据只在 TTL 过期时释放（内存吃紧由
        // App.onTrimMemory 兜底），正常关闭不丢，下次打开直接复用。
        if (isFinishing) {
            index.trimSessionSourcesIfExpired()
        }
        super.onDestroy()
    }

    /** Shown/Dismissed 事件配对闩锁（onNewIntent 复用实例时不重复发 Shown）。 */
    private var shownEventPosted = false

    companion object {
        private const val EXTRA_QUERY = "hunoia.luno.quickaccess.extra.QUERY"

        /**
         * 从手势/Service 上下文启动搜索面板。
         * BAL（后台启动限制）：无障碍服务不在豁免名单，但应用有常驻可见窗口（手势触钮）
         * 时 BAL_ALLOW_VISIBLE_WINDOW 放行——悬浮触钮点开 Activity 是标准路径。
         * 真机若被拦：logcat 会有 "Background activity start ... blocked"。
         *
         * @return 是否成功发起；识屏幽灵卡的「搜索」槽用它决定是否提示失败。
         */
        fun start(context: Context, query: String = ""): Boolean {
            // 锁屏禁止显示搜索面板：manifest 已去掉 showWhenLocked，这里直接拒绝，
            // 避免面板落到 keyguard 后面、解锁后突然出现。
            if (keyguardLocked(context)) {
                Log.i(LOG_TAG, "QuickSearchActivity start rejected: keyguard locked")
                return false
            }
            val intent = Intent(context, QuickSearchActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (query.isNotBlank()) putExtra(EXTRA_QUERY, query)
            }
            val ok = runCatching { context.startActivity(intent) }.isSuccess
            if (!ok) {
                Log.w(LOG_TAG, "QuickSearchActivity start failed")
                showToast(R.string.quick_search_start_failed)
            }
            return ok
        }
    }
}

/** 锁屏（含熄屏未解锁）判定：面板不允许在 keyguard 之上或之后展示。 */
private fun keyguardLocked(context: Context): Boolean = runCatching {
    context.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
}.getOrDefault(false)
