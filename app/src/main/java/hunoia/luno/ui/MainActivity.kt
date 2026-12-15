package hunoia.luno.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import hunoia.luno.bridge.system.LauncherIconSwitcher
import hunoia.luno.domain.AppGraph
import hunoia.luno.domain.log.IncidentNotifier
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.home.MainTab
import hunoia.luno.home.PendingHomeTab
import hunoia.luno.home.shortcut.LauncherShortcuts
import hunoia.luno.records.HabitExtras
import hunoia.luno.records.TodoExtras
import hunoia.luno.records.TrendExtras
import hunoia.luno.records.reminder.habit.HabitReminderNotifier
import hunoia.luno.records.todo.TodoListRequests
import hunoia.luno.settings.PendingIncidentView
import hunoia.luno.ui.SideGestureApp
import hunoia.luno.ui.navigation.CapsuleTarget
import hunoia.luno.ui.navigation.PendingCapsuleSettings
import hunoia.luno.ui.navigation.PendingDynamicShortcuts
import hunoia.luno.ui.navigation.PendingHabitDetail
import hunoia.luno.ui.navigation.PendingTrendRecord
import hunoia.luno.ui.shortcut.ShortcutImportHomeActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    /**
     * 缓存 NavController 供 composition 重建后复用：Activity 不因转屏重建，但 composition
     * 会 dispose + recreate，`rememberNavController()` 的 saver 第二次重建时恢复不出栈。
     * 不能自己 new：`ComposeNavGraphNavigator` 是 internal，缺 navigator 会在 `setGraph` 闪退。
     * 进程被杀仍回 Home。
     */
    private var cachedNavController: NavHostController? = null

    /** 系统 Toast 在 MIUI 上会受「通知」权限限制：未授权时后台 Toast 被系统静默丢弃。 */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        myEnableEdgeToEdge()
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()

        // 更新/重启后的恢复广播可能被 ROM 的自启动管控拦下（接收器跑不到），
        // 主进程随本 Activity 启动时按落盘配置兜底恢复常驻服务，进程内只做一次。
        AppGraph.runtime.restoreServicesOnce(applicationContext)

        // 超级岛鉴权预热：配置里真的会用到岛时跑一次（内部自检能力 / 通道 / Shizuku），
        // 让 SystemUI 提前缓存本包的焦点鉴权结果，首次提醒不必等 XMSF 回包。失败静默。
        lifecycleScope.launch(Dispatchers.IO) {
            HabitReminderNotifier.warmupIsland(applicationContext)
        }

        handleHabitDetailIntent(intent)
        handleTodoListIntent(intent)
        handleTrendIntent(intent)
        handleIncidentIntent(intent)
        handleDynamicShortcutIntent(intent)
        handleLauncherShortcutIntent(intent)
        handleLedgerDraftIntent(intent)
        handleCapsuleSettingsIntent(intent)
        handlePageIntent(intent)
        handleNoteIntent(intent)

        // 桌面图标 alias 自愈：配置是事实源，清数据 / 系统重置后按配置重新对齐。
        // 必须等配置流首值（DataStore 真实值）：`latest*()` 在冷启动首帧可能还是默认值，
        // 拿默认值自愈会把用户选过的图标 / 名称 / 隐藏状态覆盖回默认。
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val settings = TuneConfig.advanced.first().ui.launcherIcon
                LauncherIconSwitcher.apply(applicationContext, settings)
                // 自愈可能刚切过组件：重发一次长按快捷方式，绑定到当前启用的 launcher 组件。
                LauncherShortcuts.publishAfterAliasSwitch(applicationContext, settings)
            }
        }

        setContent {
            // 门面注入点（architecture §8.4）：页面与状态持有者只读 LocalFacades。
            CompositionLocalProvider(LocalFacades provides AppGraph) {
                val created = rememberNavController()
                // 无 key 的 remember：重建时重新求值，但 cached 已非 null，稳定返回同一实例。
                val navController = remember { cachedNavController ?: created.also { cachedNavController = it } }
                SideGestureApp(navController)
            }
        }

        // 只隐藏启动器拉起的主 task；图片标注等独立 task 不受影响。开关变化即时生效。
        val ownTaskId = taskId
        lifecycleScope.launch {
            AppGraph.system.hideLunoFromRecents.collect { hidden ->
                AppGraph.system.applyHideLunoFromRecents(this@MainActivity, ownTaskId, hidden)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleHabitDetailIntent(intent)
        handleTodoListIntent(intent)
        handleTrendIntent(intent)
        handleIncidentIntent(intent)
        handleDynamicShortcutIntent(intent)
        handleLauncherShortcutIntent(intent)
        handleLedgerDraftIntent(intent)
        handleCapsuleSettingsIntent(intent)
        handlePageIntent(intent)
        handleNoteIntent(intent)
    }

    /** `internal.openPage` 的唯一入口：只收页面 id，导航由 [hunoia.luno.ui.navigation.PageRouter] 完成。 */
    private fun handlePageIntent(intent: Intent?) {
        val pageId = intent?.getStringExtra(hunoia.luno.ui.navigation.PageExtras.EXTRA_PAGE_ID) ?: return
        intent.removeExtra(hunoia.luno.ui.navigation.PageExtras.EXTRA_PAGE_ID)
        hunoia.luno.ui.navigation.PendingPage.request(pageId)
    }

    /**
     * 快速搜索「笔记」结果：`:service` 只能带 noteId 拉起主界面。
     * 这里收件，导航由 [SideGestureApp] 消费 [hunoia.luno.ui.navigation.PendingNote] 完成。
     */
    private fun handleNoteIntent(intent: Intent?) {
        val noteId = intent?.getStringExtra(hunoia.luno.bridge.system.EXTRA_OPEN_NOTE_ID) ?: return
        intent.removeExtra(hunoia.luno.bridge.system.EXTRA_OPEN_NOTE_ID)
        hunoia.luno.ui.navigation.PendingNote.request(noteId)
    }

    /**
     * 自动记账失败 → 通知「手动记一笔」；或识别规则选了「打开记一笔」：
     * 把草稿 / 预填 JSON 交给 records 的 [hunoia.luno.records.ledger.LedgerDraftInbox]，
     * 记账页消费后预填录入弹层。
     */
    private fun handleLedgerDraftIntent(intent: Intent?) {
        intent ?: return
        val draftJson = intent.getStringExtra(
            hunoia.luno.recognition.LedgerNotificationExtras.EXTRA_DRAFT_JSON,
        )
        val openEntryJson = intent.getStringExtra(
            hunoia.luno.recognition.LedgerNotificationExtras.EXTRA_OPEN_ENTRY_JSON,
        )
        intent.removeExtra(hunoia.luno.recognition.LedgerNotificationExtras.EXTRA_DRAFT_JSON)
        intent.removeExtra(hunoia.luno.recognition.LedgerNotificationExtras.EXTRA_OPEN_ENTRY_JSON)
        draftJson?.let { json ->
            runCatching {
                hunoia.luno.core.domain.JsonSerializer.decodeFromString<hunoia.luno.config.model.records.LedgerEntry>(json)
            }.getOrNull()?.let(hunoia.luno.records.ledger.LedgerDraftInbox::request)
        }
        openEntryJson?.let { json ->
            runCatching {
                hunoia.luno.core.domain.JsonSerializer.decodeFromString<hunoia.luno.config.model.records.LedgerEntryPrefill>(json)
            }.getOrNull()?.let(hunoia.luno.records.ledger.LedgerDraftInbox::request)
        }
    }

    /** 长按桌面图标的「设置」快捷方式：一次性切到设置 tab。 */
    private fun handleLauncherShortcutIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(LauncherShortcuts.EXTRA_OPEN_SETTINGS, false) != true) return
        intent.removeExtra(LauncherShortcuts.EXTRA_OPEN_SETTINGS)
        PendingHomeTab.request(MainTab.Settings)
    }

    /** 胶囊管理菜单「打开设置」：跨进程 Intent → [PendingCapsuleSettings]，导航图消费一次即进设置页。 */
    private fun handleCapsuleSettingsIntent(intent: Intent?) {
        val target = intent?.getStringExtra(hunoia.luno.runtime.floatball.CapsuleExtras.EXTRA_OPEN_CAPSULE_SETTINGS) ?: return
        intent.removeExtra(hunoia.luno.runtime.floatball.CapsuleExtras.EXTRA_OPEN_CAPSULE_SETTINGS)
        when (target) {
            hunoia.luno.runtime.floatball.CapsuleExtras.TARGET_NOTIFICATION ->
                PendingCapsuleSettings.request(CapsuleTarget.NOTIFICATION)

            hunoia.luno.runtime.floatball.CapsuleExtras.TARGET_RESULT ->
                PendingCapsuleSettings.request(CapsuleTarget.RESULT)
        }
    }

    /**
     * 习惯部件 / 提醒通知的「打开详情页」：`HabitExtras.EXTRA_DETAIL_HABIT_ID` 带 habit id。
     * 导航由 [SideGestureApp] 消费 [PendingHabitDetail] 完成；这里只负责收件。
     */
    private fun handleHabitDetailIntent(intent: Intent?) {
        val habitId = intent?.getStringExtra(HabitExtras.EXTRA_DETAIL_HABIT_ID) ?: return
        intent.removeExtra(HabitExtras.EXTRA_DETAIL_HABIT_ID)
        // 同步写目标 tab：HomeScreen 冷启动的初始值在首帧前读它，避免先画主页再切 / 推页面。
        // 习惯不再占一级 tab：底层落在记录页（习惯区块仍在那儿），详情页在它之上推入。
        PendingHomeTab.request(MainTab.Records)
        PendingHabitDetail.request(habitId)
    }

    /**
     * 代办部件的「打开代办列表页」：`TodoExtras.EXTRA_OPEN_TODO_LIST` 标记存在即触发。
     * `TodoExtras.EXTRA_TODO_ID` 存在 = 列表页再打开该条编辑；不存在 = 只进列表页。
     * 导航由 [SideGestureApp] 消费 [TodoListRequests] 完成；这里只负责收件。
     */
    private fun handleTodoListIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(TodoExtras.EXTRA_OPEN_TODO_LIST, false) != true) return
        val todoId = intent.getStringExtra(TodoExtras.EXTRA_TODO_ID)
        intent.removeExtra(TodoExtras.EXTRA_OPEN_TODO_LIST)
        intent.removeExtra(TodoExtras.EXTRA_TODO_ID)
        // 同步写目标 tab：HomeScreen 冷启动的初始值在首帧前读它，避免先画主页再切。
        PendingHomeTab.request(MainTab.Todos)
        TodoListRequests.request(todoId)
    }

    /**
     * 趋势部件 / 提醒通知：`TrendExtras.EXTRA_OPEN_TREND` 标记存在即触发；
     * `EXTRA_TREND_METRIC_ID` 存在 = 进该指标详情，`EXTRA_TREND_OPEN_RECORD` = 自动弹快速记录。
     * 导航由 [SideGestureApp] 消费 [PendingTrendRecord] 完成；这里只负责收件。
     */
    private fun handleTrendIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(TrendExtras.EXTRA_OPEN_TREND, false) != true) return
        val metricId = intent.getStringExtra(TrendExtras.EXTRA_TREND_METRIC_ID)
        val openRecord = intent.getBooleanExtra(TrendExtras.EXTRA_TREND_OPEN_RECORD, false)
        intent.removeExtra(TrendExtras.EXTRA_OPEN_TREND)
        intent.removeExtra(TrendExtras.EXTRA_TREND_METRIC_ID)
        intent.removeExtra(TrendExtras.EXTRA_TREND_OPEN_RECORD)
        // 同步写目标 tab：冷启动首帧就落在记录页；详情页在它之上推入，返回也回到记录页。
        PendingHomeTab.request(MainTab.Records)
        PendingTrendRecord.request(metricId, openRecord)
    }

    /** 故障通知点击：导航到运行日志页并展开故障记录。 */
    private fun handleIncidentIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(IncidentNotifier.EXTRA_OPEN_INCIDENTS, false) != true) return
        intent.removeExtra(IncidentNotifier.EXTRA_OPEN_INCIDENTS)
        PendingIncidentView.request()
    }

    /**
     * 临时默认桌面的 HOME 入口被按 Home 时，[ShortcutImportHomeActivity] 把用户拉回主界面
     * 并带这个标记；导航由 [SideGestureApp] 消费 [PendingDynamicShortcuts] 跳到导入页。
     */
    private fun handleDynamicShortcutIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(
                ShortcutImportHomeActivity.EXTRA_OPEN_DYNAMIC_SHORTCUTS,
                false,
            ) != true
        ) {
            return
        }
        intent.removeExtra(ShortcutImportHomeActivity.EXTRA_OPEN_DYNAMIC_SHORTCUTS)
        PendingDynamicShortcuts.request()
    }

    private fun requestNotificationPermissionIfNeeded() {
        val granted =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private fun ComponentActivity.myEnableEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.auto(DefaultLightScrim, DefaultDarkScrim),
    )
}

private val DefaultLightScrim = Color.argb(0xBF, 0xFF, 0xFF, 0xFF)
private val DefaultDarkScrim = Color.argb(0xBF, 0x00, 0x00, 0x00)
