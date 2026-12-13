package hunoia.luno.quickaccess.panel

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil3.imageLoader
import hunoia.luno.config.model.QuickAppLauncherSettings
import hunoia.luno.config.model.system.AppUsageStats
import hunoia.luno.core.AppContext
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.domain.AppInfo
import hunoia.luno.quickaccess.query.catalog.AppListRepository
import hunoia.luno.quickaccess.query.catalog.AppSearch.sortApps
import hunoia.luno.quickaccess.query.catalog.QuickAppLauncherAppList
import hunoia.luno.quickaccess.search.QuickLaunchFacade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 快速启动的内容态：应用列表 / 排序 / 查询词 / 键盘 / 拉起。
 *
 * 不持有窗口、scrim、进出场与关闭编排 —— 这些归承载它的单功能面板。
 * 搜索 / 键盘 / 候选 / 启动语义只在这里维护一份。
 */
class QuickLaunchContentState(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
    initialSettings: QuickAppLauncherSettings,
    private val requestEnableDisabledPackage: (String, (Boolean) -> Unit) -> Unit,
    private val onLaunch: (AppInfo, Boolean) -> Boolean,
    private val onLaunched: () -> Unit,
) {
    private companion object {
        /** 候选行首屏的预热数量：只够铺满候选行，网格可见范围另由 [prewarmIcons] 驱动。 */
        const val PREWARM_COUNT = 16

        /** 预热并发上限。解码是 IO + CPU 混合，4 条足够把单核压满，再高只会互相抢。 */
        const val PREWARM_CONCURRENCY = 4
    }

    /** 进程级共享限流：候选行与网格的预热批次共用，避免每次滚动各开 4 条相乘。 */
    private val prewarmGate = Semaphore(PREWARM_CONCURRENCY)
    private var prewarmJob: Job? = null

    var appListState by mutableStateOf(QuickAppLauncherAppList(emptyList(), emptySet()))
        private set
    var tokens by mutableStateOf(emptyList<String>())
        private set
    var launcherSettings by mutableStateOf(initialSettings)
        private set

    /** Luno 触发的应用启动统计（包名维度）：与布局配置分开订阅。 */
    var usageStats by mutableStateOf(AppUsageStats())
        private set

    /**
     * 调整面板拖拽中的实时预览：窗口全屏化后不再有窗口级缩放，拖拽预览走重组。
     * 为 null 时用已落盘的 [launcherSettings]；落盘值到达即清掉，避免覆盖已持久化的值。
     */
    var previewSettings by mutableStateOf<QuickAppLauncherSettings?>(null)
        private set

    var keyboardExpanded by mutableStateOf(true)

    init {
        coroutineScope.launch {
            hunoia.luno.domain.search.SearchCenter.launcher.collectLatest {
                launcherSettings = it
                previewSettings = null
            }
        }
        coroutineScope.launch {
            hunoia.luno.domain.search.SearchCenter.appUsage.collectLatest { usageStats = it }
        }
        // 应用列表走进程级共享仓（与网格面板的抽屉部件同一份，见 AppListRepository）：
        // 扫包与包变更广播只注册一次，面板/启动器各自只订阅结果。
        AppListRepository.acquire()
        coroutineScope.launch {
            AppListRepository.state.collectLatest { appListState = it }
        }
    }

    fun setPreviewLayout(settings: QuickAppLauncherSettings) {
        previewSettings = settings
    }

    /**
     * 组合销毁时调用。state 跨会话常驻，旋转 / 服务销毁都会丢弃它；
     * 不退订共享仓会让引用计数永远不退，包变更广播跟着泄漏。
     */
    fun dispose() {
        AppListRepository.release()
    }

    val filteredApps: List<AppInfo> by derivedStateOf {
        sortApps(appListState.apps, usageStats, tokens)
    }

    fun addToken(token: String) {
        tokens = tokens + token
    }

    fun clearTokens() {
        tokens = emptyList()
    }

    fun toggleKeyboard() {
        keyboardExpanded = !keyboardExpanded
    }

    fun expandKeyboard() {
        keyboardExpanded = true
    }

    /**
     * 候选行首屏预热：只取查询命中的前 [PREWARM_COUNT] 个（由调用方传 `filteredApps`，已排序）。
     * 网格的可见范围不走这里，见 [prewarmIcons]。
     */
    fun prewarmCandidates(apps: List<AppInfo>, iconSizePx: Int) {
        prewarmIcons(apps.take(PREWARM_COUNT), iconSizePx)
    }

    /**
     * 预热调用方给定的列表（网格传「可见项 + 一屏 buffer」，不要传整表）。
     *
     * 挂在 `AppContext.applicationScope` 而非面板 scope：面板收起即销毁，预热会被中途取消。
     * 新批次会取消上一批未完成的预热；已在 Coil 内存缓存里的项只是命中检查，成本可忽略。
     * 并发用共享 [prewarmGate] 限流而不用 `ImageLoader.Builder.fetcherDispatcher` ——
     * 后者是全局的，会连带限掉用户滚动时正在加载的可见图标。
     */
    fun prewarmIcons(apps: List<AppInfo>, iconSizePx: Int) {
        if (iconSizePx <= 0) return
        val targets = apps.distinctBy { it.packageName to it.userId }
        if (targets.isEmpty()) return
        val loader = context.imageLoader
        prewarmJob?.cancel()
        prewarmJob =
            AppContext.applicationScope!!.launch {
                targets
                    .map { app ->
                        async {
                            prewarmGate.withPermit {
                                runCatching {
                                    loader.execute(
                                        QuickLaunchFacade.appIconRequest(
                                            context,
                                            app.packageName,
                                            iconSizePx,
                                            app.userId,
                                        ),
                                    )
                                }
                            }
                        }
                    }.awaitAll()
            }
    }

    fun launchApp(app: AppInfo, isDisabled: Boolean, miniWindow: Boolean) {
        QuickLaunchFacade.launchApp(
            context = context,
            coroutineScope = coroutineScope,
            app = app,
            isDisabled = isDisabled,
            miniWindow = miniWindow,
            requestEnableDisabledPackage = requestEnableDisabledPackage,
            log = { message -> hunoia.luno.core.LunoLog.i(LOG_TAG, message) },
            onLaunch = onLaunch,
            onLaunched = onLaunched,
        )
    }
}

internal enum class Page { App, Settings }
