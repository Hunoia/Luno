package hunoia.luno.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import hunoia.luno.actions.DynamicShortcutSettings
import hunoia.luno.alert.FloatBallNotificationCapsule
import hunoia.luno.design.navigation.LocalNavController
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.domain.action.ActionLibrary
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.floatball.FloatBallResultCapsule
import hunoia.luno.home.Home
import hunoia.luno.home.MainTab
import hunoia.luno.home.PendingHomeTab
import hunoia.luno.records.HabitDetail
import hunoia.luno.records.NoteEdit
import hunoia.luno.records.TrendDetail
import hunoia.luno.records.todo.TodoListRequests
import hunoia.luno.settings.LogSettings
import hunoia.luno.settings.PendingIncidentView
import hunoia.luno.ui.component.page.pagePopEnter
import hunoia.luno.ui.component.page.pagePopExit
import hunoia.luno.ui.component.page.pagePushEnter
import hunoia.luno.ui.component.page.pagePushExit
import hunoia.luno.ui.component.row.LocalListDividerVisible
import hunoia.luno.ui.component.row.LocalListStyle
import hunoia.luno.ui.navigation.CapsuleTarget
import hunoia.luno.ui.navigation.PageRouter
import hunoia.luno.ui.navigation.PendingCapsuleSettings
import hunoia.luno.ui.navigation.PendingDynamicShortcuts
import hunoia.luno.ui.navigation.PendingHabitDetail
import hunoia.luno.ui.navigation.PendingNote
import hunoia.luno.ui.navigation.PendingPage
import hunoia.luno.ui.navigation.PendingTrendRecord
import hunoia.luno.ui.navigation.actions.LocalActionLibraryEntries
import hunoia.luno.ui.navigation.actions.LocalActionPanels
import hunoia.luno.ui.navigation.actions.LocalGridPanels
import hunoia.luno.ui.navigation.actions.LocalPanelRefIcon
import hunoia.luno.ui.navigation.actions.LocalSubGestures
import hunoia.luno.ui.theme.SideGestureTheme

@Composable
fun SideGestureApp(navController: NavHostController = rememberNavController()) {
    SideGestureTheme {
        val context = LocalContext.current
        // 二级页滑入方向：RTL 镜像（+1 恒为「从右侧进」的 LTR 语义）。
        val pageDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        // 点击跳转统一走节流闸门：过渡期间旧页仍可点，连点会压两层页面（见 NavTapGuard）。
        val guardedNavigate = rememberGuardedNavigate(navController)
        val actionLibrarySettings by ActionLibrary.settings
            .collectAsStateWithLifecycle(initialValue = ActionLibrary.latestSettings())
        val actionSettings by TuneConfig.action
            .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
        val subGestureSettings by GestureConfig.subGestures
            .collectAsStateWithLifecycle(initialValue = GestureConfig.latestSubGestures())
        // 设置列表视觉风格：全局开关，LunoGroup 读取后决定分段式 / 大卡分割线。
        val advancedSettings by TuneConfig.advanced
            .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
        // 习惯部件 / 提醒通知「打开详情页」：跨进程 Intent → [PendingHabitDetail]，消费一次就跳详情页。
        val pendingHabitDetailId by PendingHabitDetail.habitId.collectAsStateWithLifecycle()
        LaunchedEffect(pendingHabitDetailId) {
            val habitId = pendingHabitDetailId ?: return@LaunchedEffect
            PendingHabitDetail.consume()
            navController.navigate(HabitDetail(habitId)) { launchSingleTop = true }
        }
        // 快速搜索「笔记」：跨进程 Intent → [PendingNote]，消费一次就进编辑页。
        val pendingNoteId by PendingNote.noteId.collectAsStateWithLifecycle()
        LaunchedEffect(pendingNoteId) {
            val noteId = pendingNoteId ?: return@LaunchedEffect
            PendingNote.consume()
            navController.navigate(hunoia.luno.records.NoteEdit(noteId)) { launchSingleTop = true }
        }
        // 趋势部件 / 提醒通知 → [PendingTrendRecord]：有指标进详情（可自动弹快速记录），无指标回主页趋势 tab。
        val pendingTrendOpen by PendingTrendRecord.open.collectAsStateWithLifecycle()
        LaunchedEffect(pendingTrendOpen) {
            val open = pendingTrendOpen ?: return@LaunchedEffect
            PendingTrendRecord.consume()
            val metricId = open.metricId
            if (metricId == null) {
                PendingHomeTab.request(MainTab.Records)
                navController.popBackStack(Home, inclusive = false)
            } else {
                navController.navigate(TrendDetail(metricId, open.openRecord)) { launchSingleTop = true }
            }
        }
        // 代办面板部件「打开代办列表页」：跨进程 Intent → [TodoListRequests]，回主页代办 tab。
        // consume 由嵌入的代办内容完成（它读 todoId 决定开添加/编辑弹窗）；这里只负责导航。
        val pendingTodoList by TodoListRequests.open.collectAsStateWithLifecycle()
        LaunchedEffect(pendingTodoList) {
            if (pendingTodoList == null) return@LaunchedEffect
            PendingHomeTab.request(MainTab.Todos)
            navController.popBackStack(Home, inclusive = false)
        }
        // 胶囊管理菜单「打开设置」：跨进程 Intent → [PendingCapsuleSettings]，消费一次即进对应胶囊设置页。
        // internal.openPage：:service 只发页面 id，导航图就绪后消费一次。
        val pendingPage by PendingPage.requested.collectAsStateWithLifecycle()
        LaunchedEffect(pendingPage) {
            val pageId = pendingPage ?: return@LaunchedEffect
            PendingPage.consume()
            PageRouter.open(navController, pageId)
        }
        val pendingCapsuleSettings by PendingCapsuleSettings.requested.collectAsStateWithLifecycle()
        LaunchedEffect(pendingCapsuleSettings) {
            val target = pendingCapsuleSettings ?: return@LaunchedEffect
            PendingCapsuleSettings.consume()
            when (target) {
                CapsuleTarget.NOTIFICATION -> guardedNavigate(FloatBallNotificationCapsule)
                CapsuleTarget.RESULT -> guardedNavigate(FloatBallResultCapsule)
            }
        }
        // 自动记账失败 → 通知「手动记一笔」：草稿走 records 的进程内收件箱；
        // 记账已是一级 tab，切回去由 tab 内容消费草稿并弹录入层。
        val pendingLedgerDraft by hunoia.luno.records.ledger.LedgerDraftInbox.request
            .collectAsStateWithLifecycle()
        LaunchedEffect(pendingLedgerDraft) {
            if (pendingLedgerDraft == null) return@LaunchedEffect
            PendingHomeTab.request(MainTab.Ledger)
            navController.popBackStack(Home, inclusive = false)
        }
        // 故障通知点击 → 运行日志页；日志页自己消费该请求并展开故障记录。
        // 已经在日志页时不要重复导航：launchSingleTop 仍会重建页面，会把刚展开的
        // 故障 sheet 连同局部状态一起丢掉。
        val pendingIncident by PendingIncidentView.requested.collectAsStateWithLifecycle()
        LaunchedEffect(pendingIncident) {
            if (!pendingIncident) return@LaunchedEffect
            if (navController.currentDestination?.hasRoute(LogSettings::class) == true) {
                return@LaunchedEffect
            }
            navController.navigate(LogSettings) { launchSingleTop = true }
        }
        // 临时默认桌面的 HOME 入口按 Home → 回主界面并跳到动态快捷方式导入页。
        val pendingDynamicShortcuts by PendingDynamicShortcuts.requested.collectAsStateWithLifecycle()
        LaunchedEffect(pendingDynamicShortcuts) {
            if (!pendingDynamicShortcuts) return@LaunchedEffect
            PendingDynamicShortcuts.consume()
            navController.navigate(DynamicShortcutSettings) { launchSingleTop = true }
        }
        CompositionLocalProvider(
            LocalNavController provides navController,
            LocalActionLibraryEntries provides actionLibrarySettings.entries,
            LocalActionPanels provides actionSettings.actionPanels.panels,
            LocalGridPanels provides actionSettings.actionGridPanels.panels +
                hunoia.luno.gridpanel.SinglePanelCatalog.shells(context, actionSettings),
            LocalPanelRefIcon provides { id ->
                hunoia.luno.gridpanel.resolvePanelRefIcon(id, actionSettings.actionGridPanels.panels)
            },
            LocalSubGestures provides subGestureSettings.subGestures,
            LocalListStyle provides advancedSettings.listStyle,
            LocalListDividerVisible provides advancedSettings.listDividerVisible,
        ) {
            Surface(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    modifier = Modifier.fillMaxSize(),
                    navController = navController,
                    startDestination = Home,
                    // 二级页：新页整页滑入、被盖住的列表页反向匀速后撤 15% 屏宽（§5.1）；
                    // pop 严格反向。一级 tab 走 LunoTabPager 的整屏慢滑。
                    enterTransition = { pagePushEnter(pageDirection) },
                    exitTransition = { pagePushExit(pageDirection) },
                    popEnterTransition = { pagePopEnter(pageDirection) },
                    popExitTransition = { pagePopExit(pageDirection) },
                ) {
                    // 模块声明的导航片段（NavContributor）；新增页面不再改本文件。
                    hunoia.luno.plugin.LunoPlugins.nav(this, navController)
                }
            }
        }
    }
}
