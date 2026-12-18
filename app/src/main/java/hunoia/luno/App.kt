package hunoia.luno

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.StrictMode
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import com.aaron.compose.component.UDFComponentDefaults
import hunoia.luno.BuildConfig
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.bridge.ui.isMainThread
import hunoia.luno.bridge.vibration.initVibrationContext
import hunoia.luno.core.AppContext
import hunoia.luno.core.CrashHandler
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.runtime.Events
import hunoia.luno.quickaccess.icon.AppIconFetcherFactory
import hunoia.luno.quickaccess.icon.AppIconKeyer
import hunoia.luno.ui.UDFComponentDefaultsImpl
import hunoia.luno.ui.theme.toProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import me.weishu.reflection.Reflection
import rikka.shizuku.ShizukuProvider

class App :
    Application(),
    SingletonImageLoader.Factory {
    override fun newImageLoader(context: android.content.Context): ImageLoader = ImageLoader
        .Builder(context)
        // Coil 3 去掉了 ImageLoader 级别的全局 crossfade（改成按请求配置）；
        // 应用图标本来就是同步命中内存缓存，淡入收益不大，这里不再全局开。
        // 应用图标交给 Coil 缓存，不另设常驻 Drawable 缓存。
        .components {
            add(AppIconFetcherFactory())
            add(AppIconKeyer)
            // 悬浮球自定义动图：走 ImageDecoder（AnimatedImageDrawable），帧推进与解码在
            // 后台 / RenderThread，主线程每帧只做一次位图绘制。旧的 GifDecoder 走
            // android.graphics.Movie，每次 invalidate 都在主线程软件解码 + 缩放整帧：
            // 实测球面动图按屏幕刷新率（121fps）重绘，恒烧 ~15% CPU。
            add(AnimatedImageDecoder.Factory())
        }.memoryCache {
            MemoryCache
                .Builder()
                // 应用图标位图是这个缓存的主要占用（300 个应用约 44MB），
                // 10% 在 256MB 堆上只够约 170 张，滚到后半段就被 LRU 挤掉，
                // 回滚要重新走 PackageManager 出图（表现为图标短暂空白）。
                // 先按 Coil 默认（25%）的八折留 20%，真机 meminfo 后再调。
                .maxSizePercent(context, 0.20)
                .build()
        }.build()

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    private var isProviderProcess = true

    /** 上次记录的夜间模式，用来过滤非深浅色配置变化（旋转 / 字体等）。 */
    private var lastNightMode = Configuration.UI_MODE_NIGHT_UNDEFINED

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        isProviderProcess = base?.let { getProcessName() == it.packageName } ?: true
        ShizukuProvider.enableMultiProcessSupport(isProviderProcess)
        if (!isProviderProcess && base != null) {
            ShizukuProvider.requestBinderForNonProviderProcess(base)
        }
        Reflection.unseal(base)
    }

    // CrashHandler 在对象初始化时已捕获旧的 defaultHandler 并在末尾转发；
    // lint 看不到 object 内部，按调用点抑制。
    @SuppressLint("DefaultUncaughtExceptionDelegation")
    override fun onCreate() {
        super.onCreate()
        lastNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (BuildConfig.DEBUG) enableStrictMode()
        AppContext.init(applicationContext, scope)
        hunoia.luno.facade.LauncherEntry.install(hunoia.luno.domain.system.AppLauncherEntry)
        // 插件注册表：两个进程各装一次，按进程过滤；生成物来自 ModuleRules.plugins。
        val process =
            if (Application.getProcessName()?.endsWith(":service") == true) {
                hunoia.luno.core.extension.FeatureProcess.SERVICE
            } else {
                hunoia.luno.core.extension.FeatureProcess.MAIN
            }
        hunoia.luno.plugin.LunoPlugins.install(process)
        // 故障通知先注入，后面任何 LunoLog.e / 崩溃都能走同一条通知链；无权限时只落盘。
        hunoia.luno.domain.log.IncidentNotifier
            .install(applicationContext)
        LunoLog.i(
            LOG_TAG,
            "app: onCreate process=${Application.getProcessName()} pid=${android.os.Process.myPid()}",
        )
        if (BuildConfig.DEBUG) {
            // 图标空白排查入口：确认 Coil 内存缓存的实际上限与当前占用（MB）。
            val cache = SingletonImageLoader.get(this).memoryCache
            val max = cache?.maxSize ?: 0L
            val size = cache?.size ?: 0L
            LunoLog.i(
                LOG_TAG,
                "coil: memoryCache size=${size / 1024 / 1024}MB max=${max / 1024 / 1024}MB " +
                    "heap=${Runtime.getRuntime().maxMemory() / 1024 / 1024}MB",
            )
        }
        val appScope = AppContext.applicationScope ?: error("ApplicationScope not initialized")
        // 应用更新兜底：MY_PACKAGE_REPLACED 可能被 ROM 拦掉，主进程启动按 versionCode 比对补快照。
        if (isProviderProcess) {
            appScope.launch(Dispatchers.IO) {
                runCatching {
                    hunoia.luno.domain.backup.AutoBackupCenter.onMainProcessStart(applicationContext)
                }
            }
        }
        // 剪贴板历史上次进程崩溃可能留下无条目引用的图片副本：启动时清一次。
        appScope.launch(Dispatchers.IO) {
            runCatching {
                hunoia.luno.clipboard.ClipboardCenter
                    .onProcessStart()
            }
        }
        hunoia.luno.runtime.surface.ClipFloatDispatch.show = { context, id ->
            hunoia.luno.runtime.floatball.FloatBallService
                .showClipFloat(context, id)
        }
        hunoia.luno.runtime.surface.ActivityFloatDispatch.show = { context ->
            hunoia.luno.runtime.floatball.FloatBallService
                .showActivityFloat(context)
        }
        hunoia.luno.runtime.surface.WebCardDispatch.show = { context, url ->
            hunoia.luno.runtime.floatball.FloatBallService
                .showWebCard(context, url)
        }
        // 系统 Toast 可配置呈现：全局开关（Toast / 标准 / 实时 / 岛 / 胶囊）注入；
        // 未注入（或配置为 Toast）时保持系统 Toast。
        hunoia.luno.bridge.ui.setToastPresenter(
            hunoia.luno.domain.system
                .ConfigurableToastPresenter(),
        )
        Events.initScope(appScope) { isMainThread() }
        // 桌面小部件实时同步（architecture §7.5）：进程启动即订阅配置流。
        // receiver onUpdate 只在放置/周期更新触发，进程重启后不保证重发，故在此兜底。
        hunoia.luno.widget.WidgetSync
            .ensureStarted(applicationContext)
        // 习惯提醒：闹钟 / 部件打卡等入口可能在 MainActivity 未打开时拉起主进程，
        // 在这里订阅配置流才能保证「关提醒 / 打卡 / 删习惯」后立即撤销在屏通知与闹钟。
        //
        // 首次 emission 会完整重排一次全部闹钟，这是**有意保留**的：force-stop 会让系统
        // 清掉本应用所有闹钟，且没有公开 API 能可靠区分「force-stop 后重开」与普通进程
        // 重启；用签名 / 时间窗跳过会把提醒静默弄丢。重排在 IO 线程且只碰十几个闹钟，
        // 实测冷启动 80ms（首帧不受影响），不值得为此引入丢失风险。
        if (isProviderProcess) {
            // 分发规则首装 seed：把预设规则（文本 + 通知变体 + 按已装应用生成的链接规则）
            // 一次性合并进规则表（rulesSeeded 标记保证只做一次；已有配置按判重合并，
            // 用户已有的规则不动）。详见 feature/link 的 RecognitionRuleSeed。
            appScope.launch(Dispatchers.IO) {
                runCatching {
                    hunoia.luno.link.seedRecognitionRulesIfNeeded(
                        applicationContext,
                        current = {
                            hunoia.luno.domain.recognition.RecognitionSettingsActions
                                .actionSettings
                                .first()
                                .recognition
                        },
                        update = {
                            hunoia.luno.domain.recognition.RecognitionSettingsActions
                                .updateRecognition(it)
                        },
                    )
                }
            }
            hunoia.luno.records.reminder.habit.HabitReminderScheduler
                .startObserving(applicationContext)
            // 待办提醒同理：配置流一变更（设 / 改 / 删 / 完成 / 撤销）就重排，
            // 首次订阅同时负责「应用打开时补弹错过提醒」。
            hunoia.luno.records.reminder.todo.TodoReminderScheduler
                .startObserving(applicationContext)
            // 待办提醒镜像到系统日历：配置一变更就把 Luno 待办本地日历里的镜像事件对齐。
            hunoia.luno.records.calendar.TodoCalendarSync
                .startObserving(applicationContext)
            // 趋势提醒只按「每指标每天一次」调度，配置变更（开关 / 时间 / 删除）即时重排。
            hunoia.luno.records.reminder.trend.TrendReminderScheduler
                .startObserving(applicationContext)
        }
        // Surface 动作统一进 Dispatcher：进程级门面不依赖无障碍服务生命周期。
        hunoia.luno.runtime.SurfaceActionRuntime
            .install(applicationContext)
        // 动作编辑页的 Activity 选择器：契约在 :core:domain，实现在 :app。
        hunoia.luno.runtime.dispatch.ActivityOptions.install(
            hunoia.luno.runtime.QuickLaunchActivityOptionsSource(applicationContext),
        )
        // 手势/子手势删除后的孤儿资源回收：实现在 :feature:gridpanel，调用点在 :feature:gesture-runtime，
        // 直接依赖会成环，经 :core:runtime 的钩子注入。
        hunoia.luno.runtime.maintenance.PanelMaintenance.cleanupOrphanResources = {
            hunoia.luno.gridpanel.PanelResources
                .cleanup()
            // 删掉的触钮不再保留动效绑定：绑定按 buttonId 存，孤儿只会让页面多一行死配置。
            // 用挂起读取拿落盘后的真实快照：latest* 兜底缓存不一定已跟上这次删除。
            val buttonIds =
                hunoia.luno.domain.gesture.GestureConfig
                    .getButtons()
                    .map { it.id }
                    .toSet()
            run {
                val current =
                    hunoia.luno.domain.tune.TuneConfig
                        .getAction()
                        .floatBall.buttonAlert
                if (current.bindings.keys.all { it in buttonIds }) return@run
                hunoia.luno.domain.tune.TuneConfig.updateAction { config ->
                    config.copy(
                        floatBall =
                        config.floatBall.copy(
                            buttonAlert = config.floatBall.buttonAlert.retainButtons(buttonIds),
                        ),
                    )
                }
                hunoia.luno.domain.tune.TuneConfig
                    .syncActionSnapshot()
            }
        }
        initVibrationContext(applicationContext)
        DensityProvider.init(applicationContext)
        // 动效档位：两进程都要生效（主进程 Compose + :service 原生动效），进程启动即订阅。
        // MotionTuning.profile 是对象级 mutableStateOf，状态在对象首次访问时创建。订阅在
        // Default 线程收集，若抢在主线程首次 Compose 前于后台创建 state，主线程读 AppTheme 时
        // 抛「Reading a state that was created after the snapshot was taken」崩溃。此处先在主线程
        // 触碰，保证 state 在主线程创建；后台 onEach 只是普通跨线程写（Compose 全局快照安全处理）。
        hunoia.luno.ui.theme.MotionTuning.profile
        // 外观设置同一进程级状态：这里先触碰一次，保证 state 在主线程创建（同上）。
        hunoia.luno.ui.theme.UiAppearance.settings
        hunoia.luno.ui.theme.UiAppearance.customPalettes
        hunoia.luno.ui.theme.UiAppearance.paletteGradientAngles
        hunoia.luno.ui.theme.UiAppearance.paletteGradientShapes
        hunoia.luno.ui.theme.UiAppearance.paletteGradientEasings
        hunoia.luno.ui.theme.UiAppearance.paletteGradientDither
        hunoia.luno.ui.theme.UiAppearance.paletteGradientGrains
        // 应用图标包：桥接层在首次取图标前先拿一份真实设置（配置流随后覆盖），
        // 并注册包变更监听（图标包安装 / 更新 / 卸载后缓存失效）。
        hunoia.luno.bridge.system.AppIconPacks.init(applicationContext)
        // 图标包安装 / 更新 / 卸载：桥接层会失效自己的映射；上层图标缓存也要一起失效，
        // 否则包里新加的图标 / 换掉的 drawable 会被旧的 Drawable / 位图缓存挡住。
        runCatching {
            hunoia.luno.bridge.system.PackageChangeReceiver.register(applicationContext) {
                hunoia.luno.ui.icon.SearchIconCache.clear()
                hunoia.luno.ui.icon.AppIconCache.clear()
                hunoia.luno.quickaccess.icon.AppIconRequests.clear()
            }
        }
        hunoia.luno.bridge.system.AppIconPacks.settings =
            hunoia.luno.domain.tune.TuneConfig.latestAdvanced().ui.appIconPack
        appScope.launch(Dispatchers.IO) {
            // 等配置流首值：冷启动首帧 `latest*()` 可能还是默认值，会先把快捷方式打开再关掉。
            val settings = hunoia.luno.domain.tune.TuneConfig.advanced.first()
            hunoia.luno.home.shortcut.LauncherShortcuts.publish(
                applicationContext,
                settings.ui.launcherIcon,
            )
        }
        hunoia.luno.domain.tune.TuneConfig.advanced
            .onEach { advanced ->
                val previous = hunoia.luno.ui.theme.UiAppearance.settings
                hunoia.luno.ui.theme.MotionTuning.profile = advanced.motion.toProfile()
                hunoia.luno.ui.theme.UiAppearance.settings = advanced.ui
                // 部件「习惯色」按应用色板解析：主题变化后让桌面部件按新 scheme 重绘
                // （含冷启动首次从默认变为用户色板）。
                if (advanced.ui.theme != previous.theme) {
                    hunoia.luno.widget.WidgetSync.refreshAll(applicationContext)
                }
                hunoia.luno.bridge.system.AppIconPacks.settings = advanced.ui.appIconPack
                if (advanced.ui.appIconPack != previous.appIconPack) {
                    // 图标包 / 覆盖变化：清掉三份图标缓存 + Coil 内存缓存，下次取图按新设置。
                    hunoia.luno.ui.icon.SearchIconCache.clear()
                    hunoia.luno.ui.icon.AppIconCache.clear()
                    hunoia.luno.quickaccess.icon.AppIconRequests.clear()
                    runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
                }
                if (advanced.ui.launcherIcon != previous.launcherIcon) {
                    // 桌面图标 alias 也跟随配置：恢复默认外观 / 导入备份后不必等下次进 Activity 才对齐。
                    // 只让主进程写组件状态，:service 不碰。
                    if (isProviderProcess) {
                        appScope.launch(Dispatchers.IO) {
                            val previousIcon = previous.launcherIcon
                            val iconSettings = advanced.ui.launcherIcon
                            hunoia.luno.bridge.system.LauncherIconSwitcher.apply(
                                applicationContext,
                                iconSettings,
                            )
                            // 启用的 alias 变了：MIUI / 澎湃系桌面会丢弃挂在旧组件上的动态
                            // 快捷方式，必须等组件变更落地后重发；只改槽位内容则直接重发。
                            if (iconSettings.enabledEntries() != previousIcon.enabledEntries()) {
                                hunoia.luno.home.shortcut.LauncherShortcuts.publishAfterAliasSwitch(
                                    applicationContext,
                                    iconSettings,
                                )
                            } else {
                                hunoia.luno.home.shortcut.LauncherShortcuts.publish(
                                    applicationContext,
                                    iconSettings,
                                )
                            }
                            if (iconSettings.pin != previousIcon.pin) {
                                hunoia.luno.home.shortcut.LauncherPinEntry.applyUpdate(
                                    applicationContext,
                                    iconSettings.pin,
                                )
                            }
                        }
                    }
                }
            }.launchIn(appScope)
        // 主题 / 页面背景可选到达提示素材库里的用户自定义色板：定义仍只有一处，这里只同步只读列表。
        hunoia.luno.domain.tune.TuneConfig.action
            .onEach {
                val library = it.floatBall.notificationCapsule.alertLibrary
                val previousPalettes = hunoia.luno.ui.theme.UiAppearance.customPalettes
                hunoia.luno.ui.theme.UiAppearance.customPalettes = library.palettes
                hunoia.luno.ui.theme.UiAppearance.paletteGradientAngles = library.gradientAngles
                hunoia.luno.ui.theme.UiAppearance.paletteGradientShapes = library.gradientShapes
                hunoia.luno.ui.theme.UiAppearance.paletteGradientEasings = library.gradientEasings
                hunoia.luno.ui.theme.UiAppearance.paletteGradientDither = library.gradientDither
                hunoia.luno.ui.theme.UiAppearance.paletteGradientGrains = library.gradientGrains
                hunoia.luno.ui.theme.UiAppearance.paletteGradientGrainSizes = library.gradientGrainSizes
                hunoia.luno.ui.theme.UiAppearance.paletteGradientGrainContrasts = library.gradientGrainContrasts
                // 自定义色板定义变了：引用它的主题 / 部件取色要按新定义重绘。
                if (library.palettes != previousPalettes) {
                    hunoia.luno.widget.WidgetSync.refreshAll(applicationContext)
                }
            }.launchIn(appScope)

        UDFComponentDefaults.set(UDFComponentDefaultsImpl())

        // 两进程都连分发 Binder：主进程靠它转发，:service 靠它自查就绪。
        // 执行口不认识宿主组件，服务类与同进程就绪判断由这里注入。
        hunoia.luno.service.client.DispatchClient.serviceClass =
            hunoia.luno.service.DispatchService::class.java
        hunoia.luno.service.client.DispatchClient.localReady = {
            hunoia.luno.service.SideGestureService.current
                ?.isDispatchReady() == true
        }
        hunoia.luno.service.client.DispatchClient
            .bind(applicationContext)
        // 链接的应用内导航（选择页 / 选应用页）需要 context。
        hunoia.luno.link.AppLinkPorts.context = applicationContext
        // 记账写入口：主进程直写，:service 经 AIDL bind 主进程 LedgerWriteService。
        hunoia.luno.config.model.records.LedgerWritePorts.install(
            hunoia.luno.core.data.ledger.LedgerWriteClient(applicationContext),
        )
        // 笔记只读入口：快搜面板在 :service，经 AIDL bind 主进程 NotesReadService 拿快照。
        hunoia.luno.config.model.records.NotesReadPorts.install(
            hunoia.luno.core.data.notes.NotesReadClient(applicationContext),
        )
        // 识别器宿主：胶囊与识屏共用同一个实现，两进程各装一次。
        hunoia.luno.runtime.recognition.RecognitionHosts.install(
            hunoia.luno.recognition.AppRecognitionHost(applicationContext),
        )
        // OCR 模型按需下载到私有目录；init 只探测本地是否就绪并填充设置页展示态。
        hunoia.luno.domain.ocr.OcrModelCenter
            .init(applicationContext)
        // 抠图模型同样按需下载；init 探测本地是否就绪。
        hunoia.luno.domain.cutout.CutoutModelCenter
            .init(applicationContext)

        // 启动能力库的协作者注入（architecture §9.4）：能力库自己不认识配置流与查询层。
        hunoia.luno.search.SearchCapabilities.actionSearch = hunoia.luno.actions.LunoActionSearchSource
        hunoia.luno.launch.LaunchCapability.telemetry = hunoia.luno.config.DataLaunchTelemetry
        // 冻结/解冻写入成功后显式重扫应用清单：包广播是兜底，部分 ROM 对 pm disable 不发。
        hunoia.luno.launch.LaunchCapability.onPackageStateChanged = {
            hunoia.luno.quickaccess.query.catalog.AppListRepository
                .refresh()
        }
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler)
        // 无障碍服务掉线（进程崩溃后系统不重连连接 / 应用被划掉后实例被杀）后，
        // 主进程/:service 进程启动时检测，用 Shizuku 权限写回 token 强制重绑（免手动重开）。
        hunoia.luno.service.AccessibilityRecovery
            .tryRecover(applicationContext)
        // ANR / native crash 不会走 UncaughtExceptionHandler，启动时从系统历史退出原因补记。
        appScope.launch(Dispatchers.IO) {
            hunoia.luno.domain.log.IncidentExitScanner
                .scan(applicationContext)
        }
    }

    /**
     * 深浅色切换时主动重绘桌面部件：不依赖启动器是否重新 apply RemoteViews。
     * 只在夜间模式真正变化时触发，旋转 / 字体缩放等配置变化直接跳过。
     * 非主进程不刷新（WorkManager 只在主进程自动初始化）。
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nightMode = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMode == lastNightMode) return
        lastNightMode = nightMode
        if (isProviderProcess) {
            hunoia.luno.widget.WidgetSync
                .refreshAll(applicationContext)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            // 进程级搜索索引保留，但拼音索引/图标位图是大头；内存吃紧时退回小上限。
            // 会话原始列表不在这里清：面板可能正开着，清了数据源不会自动重装；
            // 它们按 TTL 在下次打开时回收。
            hunoia.luno.quickaccess.query.catalog.AppSearch
                .trimPinyinCache(1_000)
            hunoia.luno.ui.icon.SearchIconCache
                .clear()
        }
    }

    /** Debug 主线程看门狗：penaltyLog 只记日志，用于曝光主线程 IO/慢调用。 */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy
                .Builder()
                .detectAll()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy
                .Builder()
                .detectLeakedSqlLiteObjects()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build(),
        )
    }
}
