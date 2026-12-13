package hunoia.luno.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import hunoia.luno.R
import hunoia.luno.actions.library.ActionLibraryEditScreen
import hunoia.luno.actions.shortcut.DynamicShortcutsScreen
import hunoia.luno.appcontrol.AppControlScreen
import hunoia.luno.clipboard.ClipboardScreen
import hunoia.luno.core.domain.RecentApp
import hunoia.luno.core.domain.barePackageName
import hunoia.luno.domain.action.ActionLibrary
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.floatball.settings.FloatBallEditScreen
import hunoia.luno.floatball.settings.NotificationCapsuleSettingsScreen
import hunoia.luno.floatball.settings.ResultCapsuleSettingsScreen
import hunoia.luno.floatball.settings.alert.ActionAlertSettingsScreen
import hunoia.luno.floatball.settings.alert.AlertLayerAddScreen
import hunoia.luno.floatball.settings.alert.AlertLayerEditorScreen
import hunoia.luno.floatball.settings.alert.AlertPaletteEditScreen
import hunoia.luno.floatball.settings.alert.AlertPaletteManagerScreen
import hunoia.luno.floatball.settings.alert.AlertPaletteViewScreen
import hunoia.luno.floatball.settings.alert.AlertPresetEditorScreen
import hunoia.luno.floatball.settings.alert.AlertPresetLibraryScreen
import hunoia.luno.floatball.settings.alert.AlertSettingsScreen
import hunoia.luno.floatball.settings.alert.LockScreenAlertSettingsScreen
import hunoia.luno.floatball.settings.alert.TouchButtonAlertSettingsScreen
import hunoia.luno.gesture.settings.GestureButtonSettings
import hunoia.luno.gesture.settings.SubGestureEditor
import hunoia.luno.gesture.settings.button.GestureButtonSettingsScreen
import hunoia.luno.gesture.settings.global.GlobalGestureTriggerEditor
import hunoia.luno.gesture.settings.global.GlobalGestureTriggerEditorScreen
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditor
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditorScreen
import hunoia.luno.gesture.settings.subgesture.SubGestureSettingsScreen
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityEditScreen
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityScreen
import hunoia.luno.picker.ActionSelect
import hunoia.luno.picker.ActionSelectContent
import hunoia.luno.picker.FloatBallSlot
import hunoia.luno.quickaccess.settings.SearchEngineEditScreen
import hunoia.luno.quickaccess.settings.SearchEngineSettingsScreen
import hunoia.luno.quickaccess.settings.SearchSourceSettingsScreen
import hunoia.luno.recognition.RecognitionRuleEditScreen
import hunoia.luno.recognition.RecognitionSettingsScreen
import hunoia.luno.records.habit.HabitDetailScreen
import hunoia.luno.records.habit.HabitEditScreen
import hunoia.luno.records.todo.TodoListRequests
import hunoia.luno.records.todo.TodoSettingsScreen
import hunoia.luno.records.trend.TrendBatchRecordScreen
import hunoia.luno.records.trend.TrendCompareScreen
import hunoia.luno.records.trend.TrendDetailScreen
import hunoia.luno.records.trend.TrendEditScreen
import hunoia.luno.ui.component.page.pagePopEnter
import hunoia.luno.ui.component.page.pagePopExit
import hunoia.luno.ui.component.page.pagePushEnter
import hunoia.luno.ui.component.page.pagePushExit
import hunoia.luno.ui.component.row.LocalListDividerVisible
import hunoia.luno.ui.component.row.LocalListStyle
import hunoia.luno.ui.component.sheet.APP_PICKER_RESULT_USER_ID
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import hunoia.luno.ui.home.HomeScreen
import hunoia.luno.ui.home.MainTab
import hunoia.luno.ui.navigation.AccessibilityManager
import hunoia.luno.ui.navigation.ActionLibraryEdit
import hunoia.luno.ui.navigation.ActionPanelEdit
import hunoia.luno.ui.navigation.ActionPanelList
import hunoia.luno.ui.navigation.AppControl
import hunoia.luno.ui.navigation.AppIconPackSettings
import hunoia.luno.ui.navigation.AppPicker
import hunoia.luno.ui.navigation.AppearanceSettings
import hunoia.luno.ui.navigation.AutoBackupSettings
import hunoia.luno.ui.navigation.ButtonVisibility
import hunoia.luno.ui.navigation.ButtonVisibilityEdit
import hunoia.luno.ui.navigation.CapsuleTarget
import hunoia.luno.ui.navigation.Clipboard
import hunoia.luno.ui.navigation.DynamicShortcutSettings
import hunoia.luno.ui.navigation.FloatBallActionAlert
import hunoia.luno.ui.navigation.FloatBallAlert
import hunoia.luno.ui.navigation.FloatBallAlertBlocklist
import hunoia.luno.ui.navigation.FloatBallAlertLayerAdd
import hunoia.luno.ui.navigation.FloatBallAlertLayerEditor
import hunoia.luno.ui.navigation.FloatBallAlertPaletteEdit
import hunoia.luno.ui.navigation.FloatBallAlertPaletteManager
import hunoia.luno.ui.navigation.FloatBallAlertPaletteView
import hunoia.luno.ui.navigation.FloatBallAlertPresetEditor
import hunoia.luno.ui.navigation.FloatBallAlertPresetLibrary
import hunoia.luno.ui.navigation.FloatBallButtonAlert
import hunoia.luno.ui.navigation.FloatBallDropZoneAdjust
import hunoia.luno.ui.navigation.FloatBallEdit
import hunoia.luno.ui.navigation.FloatBallLockAlert
import hunoia.luno.ui.navigation.FloatBallNotificationCapsule
import hunoia.luno.ui.navigation.FloatBallResultCapsule
import hunoia.luno.ui.navigation.GridPanelEdit
import hunoia.luno.ui.navigation.HabitDetail
import hunoia.luno.ui.navigation.HabitEdit
import hunoia.luno.ui.navigation.HabitList
import hunoia.luno.ui.navigation.Home
import hunoia.luno.ui.navigation.HomeDockSettings
import hunoia.luno.ui.navigation.HomeFeatureSettings
import hunoia.luno.ui.navigation.LauncherIconSettings
import hunoia.luno.ui.navigation.LocalActionLibraryEntries
import hunoia.luno.ui.navigation.LocalActionPanels
import hunoia.luno.ui.navigation.LocalGridPanels
import hunoia.luno.ui.navigation.LocalNavController
import hunoia.luno.ui.navigation.LocalPanelRefIcon
import hunoia.luno.ui.navigation.LocalSubGestures
import hunoia.luno.ui.navigation.LogSettings
import hunoia.luno.ui.navigation.MiniWindowAdjust
import hunoia.luno.ui.navigation.MiniWindowSettings
import hunoia.luno.ui.navigation.ModelSettings
import hunoia.luno.ui.navigation.NoteEdit
import hunoia.luno.ui.navigation.NotesArchive
import hunoia.luno.ui.navigation.NotificationBlocklist
import hunoia.luno.ui.navigation.NotificationPresetEditor
import hunoia.luno.ui.navigation.NotificationSettings
import hunoia.luno.ui.navigation.OverscrollPageSettings
import hunoia.luno.ui.navigation.PageRouter
import hunoia.luno.ui.navigation.PendingAppPicker
import hunoia.luno.ui.navigation.PendingCapsuleSettings
import hunoia.luno.ui.navigation.PendingDynamicShortcuts
import hunoia.luno.ui.navigation.PendingHabitDetail
import hunoia.luno.ui.navigation.PendingHomeTab
import hunoia.luno.ui.navigation.PendingIncidentView
import hunoia.luno.ui.navigation.PendingPage
import hunoia.luno.ui.navigation.PendingTrendRecord
import hunoia.luno.ui.navigation.PersistentNotificationSettings
import hunoia.luno.ui.navigation.PointerAdjust
import hunoia.luno.ui.navigation.PointerSettings
import hunoia.luno.ui.navigation.PrivilegedPermissions
import hunoia.luno.ui.navigation.RecentAppsBlocklist
import hunoia.luno.ui.navigation.RecentsGestureSettings
import hunoia.luno.ui.navigation.RecognitionRuleEdit
import hunoia.luno.ui.navigation.RecognitionRules
import hunoia.luno.ui.navigation.SceneRecognizeList
import hunoia.luno.ui.navigation.ScreenPickSettings
import hunoia.luno.ui.navigation.SearchEngineEdit
import hunoia.luno.ui.navigation.SearchEngineSettings
import hunoia.luno.ui.navigation.SearchSourceSettings
import hunoia.luno.ui.navigation.SinglePanelEdit
import hunoia.luno.ui.navigation.StatusBarIconSettings
import hunoia.luno.ui.navigation.TodoSettings
import hunoia.luno.ui.navigation.TrendBatchRecord
import hunoia.luno.ui.navigation.TrendCompare
import hunoia.luno.ui.navigation.TrendDetail
import hunoia.luno.ui.navigation.TrendEdit
import hunoia.luno.ui.navigation.rememberGuardedNavigate
import hunoia.luno.ui.settings.accessibility.AccessibilityManagerScreen
import hunoia.luno.ui.settings.action.AppIconPackSettingsScreen
import hunoia.luno.ui.settings.action.AppearanceSettingsScreen
import hunoia.luno.ui.settings.action.DropZoneAdjustScreen
import hunoia.luno.ui.settings.action.HomeDockSettingsScreen
import hunoia.luno.ui.settings.action.HomeFeatureSettingsScreen
import hunoia.luno.ui.settings.action.LauncherIconSettingsScreen
import hunoia.luno.ui.settings.action.LogSettingsScreen
import hunoia.luno.ui.settings.action.MiniWindowAdjustScreen
import hunoia.luno.ui.settings.action.MiniWindowSettingsScreen
import hunoia.luno.ui.settings.action.OverscrollPageSettingsScreen
import hunoia.luno.ui.settings.action.PointerAdjustScreen
import hunoia.luno.ui.settings.action.PointerSettingsScreen
import hunoia.luno.ui.settings.action.RecentAppsBlocklistScreen
import hunoia.luno.ui.settings.action.RecentsGestureSettingsScreen
import hunoia.luno.ui.settings.action.ScreenPickSettingsScreen
import hunoia.luno.ui.settings.action.gridpanel.GridPanelEditScreen
import hunoia.luno.ui.settings.action.panel.ActionPanelEditScreen
import hunoia.luno.ui.settings.action.panel.ActionPanelListScreen
import hunoia.luno.ui.settings.backup.AutoBackupSettingsScreen
import hunoia.luno.ui.settings.model.ModelSettingsScreen
import hunoia.luno.ui.settings.notification.NotificationPresetEditorScreen
import hunoia.luno.ui.settings.notification.NotificationSettingsScreen
import hunoia.luno.ui.settings.notification.PersistentNotificationSettingsScreen
import hunoia.luno.ui.settings.permission.PrivilegedPermissionsScreen
import hunoia.luno.ui.settings.statusbar.StatusBarIconSettingsScreen
import hunoia.luno.ui.theme.SideGestureTheme
import kotlinx.coroutines.launch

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
                    myComposable<Home> {
                        HomeScreen(
                            onNavToGestureButtonSettings = { button ->
                                guardedNavigate(GestureButtonSettings(button.id))
                            },
                            onNavToSubGestureEditor = { subGestureId ->
                                guardedNavigate(SubGestureEditor(subGestureId))
                            },
                            onNavToGlobalZoneEditor = { zoneId ->
                                guardedNavigate(GlobalGestureZoneEditor(zoneId))
                            },
                            onNavToSearchEngines = { guardedNavigate(SearchEngineSettings) },
                            onNavToFloatBallSettings = { guardedNavigate(FloatBallEdit) },
                            onNavToNotificationCapsuleSettings = {
                                guardedNavigate(FloatBallNotificationCapsule)
                            },
                            onNavToAlertPresetLibrary = {
                                guardedNavigate(FloatBallAlertPresetLibrary)
                            },
                            onNavToAlertPaletteManager = {
                                guardedNavigate(FloatBallAlertPaletteManager)
                            },
                            onNavToActionAlert = {
                                guardedNavigate(FloatBallActionAlert)
                            },
                            onNavToLockAlert = { guardedNavigate(FloatBallLockAlert) },
                            onNavToButtonAlert = { guardedNavigate(FloatBallButtonAlert()) },
                            onNavToButtonVisibility = { guardedNavigate(ButtonVisibility) },
                            onNavToActionPanels = { guardedNavigate(ActionPanelList) },
                            onNavToMiniWindowSettings = { guardedNavigate(MiniWindowSettings) },
                            onNavToPointerSettings = { guardedNavigate(PointerSettings) },
                            onNavToDynamicShortcuts = {
                                guardedNavigate(DynamicShortcutSettings)
                            },
                            onNavToRecentsGestureSettings = {
                                guardedNavigate(RecentsGestureSettings)
                            },
                            onNavToAppearanceSettings = { guardedNavigate(AppearanceSettings) },
                            onNavToRecognition = { guardedNavigate(RecognitionRules) },
                            onNavToActionSelect = {
                                guardedNavigate(ActionSelect(copyDeepLink = true))
                            },
                            onNavToPrivilegedPermissions = {
                                guardedNavigate(PrivilegedPermissions)
                            },
                            onNavToAccessibilityManager = {
                                guardedNavigate(AccessibilityManager)
                            },
                            onNavToPersistentNotificationSettings = {
                                guardedNavigate(PersistentNotificationSettings)
                            },
                            onNavToNotificationSettings = {
                                guardedNavigate(NotificationSettings)
                            },
                            onNavToStatusBarIconSettings = {
                                guardedNavigate(StatusBarIconSettings)
                            },
                            onNavToLogSettings = {
                                guardedNavigate(LogSettings)
                            },
                            onNavToAutoBackup = {
                                guardedNavigate(AutoBackupSettings)
                            },
                            onNavToClipboard = {
                                guardedNavigate(Clipboard)
                            },
                            onNavToAppControl = {
                                guardedNavigate(AppControl)
                            },
                            onNavToHabitEdit = { habitId ->
                                guardedNavigate(HabitEdit(habitId ?: ""))
                            },
                            onNavToHabitDetail = { habitId ->
                                guardedNavigate(HabitDetail(habitId))
                            },
                            onNavToHabitList = {
                                guardedNavigate(HabitList)
                            },
                            onNavToTodoSettings = {
                                guardedNavigate(TodoSettings)
                            },
                            onNavToTrendEdit = { metricId ->
                                guardedNavigate(TrendEdit(metricId ?: ""))
                            },
                            onNavToTrendDetail = { metricId ->
                                guardedNavigate(TrendDetail(metricId))
                            },
                            onNavToTrendBatch = {
                                guardedNavigate(TrendBatchRecord)
                            },
                            onNavToTrendCompare = {
                                guardedNavigate(TrendCompare)
                            },
                            onNavToLedgerCategories = {
                                guardedNavigate(hunoia.luno.ui.navigation.LedgerCategories)
                            },
                            onNavToLedgerAccountDetail = { accountId ->
                                guardedNavigate(hunoia.luno.ui.navigation.LedgerAccountDetail(accountId))
                            },
                            onNavToLedgerStats = { month ->
                                guardedNavigate(hunoia.luno.ui.navigation.LedgerStats(month.toString()))
                            },
                            onNavToNoteEdit = { noteId ->
                                guardedNavigate(NoteEdit(noteId ?: ""))
                            },
                            onNavToNotesArchive = {
                                guardedNavigate(NotesArchive)
                            },
                            onNavToScreenPickSettings = {
                                guardedNavigate(ScreenPickSettings)
                            },
                            onNavToModelSettings = {
                                guardedNavigate(ModelSettings)
                            },
                            onNavToActionLibraryEdit = { entryId, typeId ->
                                guardedNavigate(ActionLibraryEdit(entryId, typeId))
                            },
                        )
                    }
                    myComposable<GestureButtonSettings> {
                        GestureButtonSettingsScreen(
                            onBack = { navController.navigateUp() },
                            onNavToButtonAlert = { buttonId ->
                                guardedNavigate(FloatBallButtonAlert(buttonId))
                            },
                            onNavToActionSelect = { target ->
                                guardedNavigate(
                                    ActionSelect(
                                        gestureButtonId = target.gestureButtonId,
                                        slot = target.slot,
                                        directionLabel = target.directionLabel,
                                        triggerType = target.triggerType,
                                        subGestureId = target.subGestureId,
                                        globalGestureTriggerId = target.globalGestureTriggerId,
                                    ),
                                )
                            },
                        )
                    }
                    myComposable<ActionSelect> {
                        val target = it.toRoute<ActionSelect>()
                        // 「只挑一个动作」且指定了回传键：把结果写进调用方 entry 的
                        // savedStateHandle（主进程内），由 ConsumePickedAction 回页消费。
                        if (target.pickActionToken.isNotBlank() && target.pickActionResultKey.isNotBlank()) {
                            hunoia.luno.core.Events.SubscribeEvent(
                                hunoia.luno.core.ActionPickedEvent::class,
                            ) { event ->
                                if (event.token == target.pickActionToken) {
                                    navController.previousBackStackEntry?.savedStateHandle?.set(
                                        target.pickActionResultKey,
                                        hunoia.luno.core.domain.JsonSerializer.encodeToString(event.action),
                                    )
                                }
                            }
                        }
                        ActionSelectContent(
                            onDismissRequest = { navController.popBackStack() },
                            actionSelect = target,
                        )
                    }
                    myComposable<ScreenPickSettings> {
                        ScreenPickSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onNavToRecognition = { guardedNavigate(RecognitionRules) },
                        )
                    }
                    myComposable<ModelSettings> {
                        ModelSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<LogSettings> {
                        LogSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<AutoBackupSettings> {
                        AutoBackupSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<Clipboard> {
                        ClipboardScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<AppControl> {
                        AppControlScreen(
                            onBack = { navController.popBackStack() },
                            appPicker = { request -> NavigatingAppPicker(request) },
                        )
                    }
                    // 应用选择器：全屏导航路由（统一页面切换动画），读写经 PendingAppPicker。
                    // 结果经「调用方 entry」的 savedStateHandle 回传（entry 作用域，不串页）。
                    myComposable<AppPicker> {
                        val request = remember { PendingAppPicker.consume() }
                        val singleSelect = request?.confirmOnSelect ?: true
                        if (request == null) {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            fun deliverResult(packages: List<String>, userId: Int?) {
                                val sh = navController.previousBackStackEntry?.savedStateHandle ?: return
                                sh[request.resultKey] = packages
                                sh[APP_PICKER_RESULT_USER_ID] = userId ?: -1
                            }
                            RecentAppsBlocklistScreen(
                                title = stringResource(R.string.app_picker_select_title),
                                current = request.selectedPackageNames,
                                onSave = { ordered ->
                                    deliverResult(ordered, null)
                                    request.onConfirm(ordered)
                                    // 单选：点行后调用方再调 onBack() 收页；多选保存即收页。
                                    if (!singleSelect) {
                                        request.onDismiss()
                                        navController.popBackStack()
                                    }
                                },
                                onBack = {
                                    request.onDismiss()
                                    navController.popBackStack()
                                },
                                singleSelect = singleSelect,
                                onPick = if (singleSelect) request.onSelect else null,
                                selectedUserId = if (singleSelect) request.selectedUserId else null,
                                // 选择器回传的是「应用」而非「实例」：多选消费方（冻结名单 / 触钮显隐）
                                // 都按裸包名匹配，不能把 `pkg#userId` 当成包名存下去。
                                selectionKey = { it.packageName },
                            )
                        }
                    }
                    myComposable<RecognitionRules> {
                        RecognitionSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onEditRule = { ruleId ->
                                guardedNavigate(RecognitionRuleEdit(ruleId))
                            },
                            onCreateRule = {
                                guardedNavigate(RecognitionRuleEdit(""))
                            },
                            onNavToSceneList = { guardedNavigate(SceneRecognizeList) },
                            onNavToResultCapsuleSettings = {
                                guardedNavigate(FloatBallResultCapsule)
                            },
                        )
                    }
                    myComposable<RecognitionRuleEdit> {
                        RecognitionRuleEditScreen(
                            ruleId = it.toRoute<RecognitionRuleEdit>().ruleId,
                            prefillPattern = it.toRoute<RecognitionRuleEdit>().pattern,
                            onBack = { navController.popBackStack() },
                            appPicker = { request -> NavigatingAppPicker(request) },
                            actionPicker = { ctx -> hunoia.luno.domain.recognition.ActionPick.launch(ctx) },
                            subscribePickedAction = { token, onPicked ->
                                // 选择页在 :service 的独立 Activity，结果走进程内事件；token 隔离本次挑选。
                                hunoia.luno.core.Events.SubscribeEvent(
                                    hunoia.luno.core.ActionPickedEvent::class,
                                ) { event ->
                                    if (event.token == token) onPicked(event.action)
                                }
                            },
                        )
                    }
                    myComposable<RecentAppsBlocklist> {
                        val scope = rememberCoroutineScope()
                        val actionSettings by TuneConfig.action
                            .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
                        RecentAppsBlocklistScreen(
                            onBack = { navController.popBackStack() },
                            current = actionSettings.recentAppsBlocklist,
                            // 只有这里要区分主应用 / 分身：历史按 `pkg#userId` 存，消费方
                            // `PreviousAppTracker` 也按 blockKey 匹配。
                            selectionKey = { RecentApp.blockKey(it.packageName, it.userId) },
                            onSave = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction { it.copy(recentAppsBlocklist = ordered) }
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                    myComposable<RecentsGestureSettings> {
                        RecentsGestureSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onNavToBlocklist = { guardedNavigate(RecentAppsBlocklist) },
                        )
                    }
                    myComposable<PrivilegedPermissions> {
                        PrivilegedPermissionsScreen(
                            onBack = { navController.popBackStack() },
                            onNavToAccessibilityManager = {
                                guardedNavigate(AccessibilityManager)
                            },
                        )
                    }
                    myComposable<AccessibilityManager> {
                        AccessibilityManagerScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<PersistentNotificationSettings> {
                        PersistentNotificationSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<NotificationSettings> {
                        NotificationSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onOpenPreset = { id -> guardedNavigate(NotificationPresetEditor(id)) },
                        )
                    }
                    myComposable<NotificationPresetEditor> {
                        NotificationPresetEditorScreen(
                            presetId = it.toRoute<NotificationPresetEditor>().id,
                            onBack = { navController.popBackStack() },
                            onOpenPreset = { id -> guardedNavigate(NotificationPresetEditor(id)) },
                        )
                    }
                    myComposable<StatusBarIconSettings> {
                        StatusBarIconSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<MiniWindowSettings> {
                        MiniWindowSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onAdjustBounds = { guardedNavigate(MiniWindowAdjust) },
                        )
                    }
                    myComposable<MiniWindowAdjust> {
                        MiniWindowAdjustScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<PointerSettings> {
                        PointerSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onAdjustPosition = { follow -> guardedNavigate(PointerAdjust(follow)) },
                        )
                    }
                    myComposable<DynamicShortcutSettings> {
                        DynamicShortcutsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<AppearanceSettings> {
                        AppearanceSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onInspectPalette = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteView(paletteId))
                            },
                            onNavToAppIconPack = { guardedNavigate(AppIconPackSettings) },
                            onNavToLauncherIcon = { guardedNavigate(LauncherIconSettings) },
                            onNavToHomeDock = { guardedNavigate(HomeDockSettings) },
                            onNavToHomeFeature = { guardedNavigate(HomeFeatureSettings) },
                            onNavToOverscrollPage = { guardedNavigate(OverscrollPageSettings) },
                        )
                    }
                    myComposable<HomeDockSettings> {
                        HomeDockSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<HomeFeatureSettings> {
                        HomeFeatureSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<OverscrollPageSettings> {
                        OverscrollPageSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<AppIconPackSettings> {
                        AppIconPackSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<LauncherIconSettings> {
                        LauncherIconSettingsScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<PointerAdjust> {
                        PointerAdjustScreen(
                            follow = it.toRoute<PointerAdjust>().follow,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<FloatBallEdit> {
                        FloatBallEditScreen(
                            onBack = { navController.popBackStack() },
                            onEditTapAction = {
                                guardedNavigate(ActionSelect(floatBallSlot = FloatBallSlot.TAP))
                            },
                            onEditLongPressAction = {
                                guardedNavigate(ActionSelect(floatBallSlot = FloatBallSlot.LONG_PRESS))
                            },
                            onEditDropAction = {
                                guardedNavigate(ActionSelect(floatBallSlot = FloatBallSlot.DROP_CENTER))
                            },
                            onAdjustDropZone = {
                                guardedNavigate(FloatBallDropZoneAdjust)
                            },
                        )
                    }
                    myComposable<FloatBallDropZoneAdjust> {
                        DropZoneAdjustScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<FloatBallNotificationCapsule> {
                        NotificationCapsuleSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onNavToNotificationBlocklist = { guardedNavigate(NotificationBlocklist) },
                            onNavToAlert = { guardedNavigate(FloatBallAlert) },
                            onNavToAlertBlocklist = { guardedNavigate(FloatBallAlertBlocklist) },
                        )
                    }
                    myComposable<FloatBallActionAlert> {
                        ActionAlertSettingsScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<FloatBallLockAlert> {
                        LockScreenAlertSettingsScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<FloatBallButtonAlert> { entry ->
                        val route = entry.toRoute<FloatBallButtonAlert>()
                        TouchButtonAlertSettingsScreen(
                            onBack = { navController.popBackStack() },
                            focusButtonId = route.buttonId,
                            onInspectPalette = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteView(paletteId))
                            },
                        )
                    }
                    myComposable<FloatBallAlert> {
                        AlertSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onNavToAlertBlocklist = {
                                guardedNavigate(FloatBallAlertBlocklist)
                            },
                        )
                    }
                    myComposable<FloatBallAlertPresetLibrary> {
                        AlertPresetLibraryScreen(
                            onBack = { navController.popBackStack() },
                            onEditPreset = { presetId ->
                                guardedNavigate(FloatBallAlertPresetEditor(presetId))
                            },
                        )
                    }
                    myComposable<FloatBallAlertPresetEditor> { entry ->
                        val route = entry.toRoute<FloatBallAlertPresetEditor>()
                        AlertPresetEditorScreen(
                            presetId = route.presetId,
                            onBack = { navController.popBackStack() },
                            onEditLayer = { layerId ->
                                guardedNavigate(
                                    FloatBallAlertLayerEditor(route.presetId, layerId),
                                )
                            },
                            onAddLayer = {
                                guardedNavigate(FloatBallAlertLayerAdd(route.presetId))
                            },
                            onGone = { navController.popBackStack() },
                            onInspectPalette = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteView(paletteId))
                            },
                        )
                    }
                    myComposable<FloatBallAlertLayerAdd> { entry ->
                        val route = entry.toRoute<FloatBallAlertLayerAdd>()
                        AlertLayerAddScreen(
                            presetId = route.presetId,
                            onBack = { navController.popBackStack() },
                            onAdded = { layerId ->
                                // 添加页只做一次选择：从返回栈移掉，层编辑器的返回直接回预设编辑器。
                                navController.popBackStack()
                                guardedNavigate(
                                    FloatBallAlertLayerEditor(route.presetId, layerId),
                                )
                            },
                            onGone = { navController.popBackStack() },
                        )
                    }
                    myComposable<FloatBallAlertLayerEditor> { entry ->
                        val route = entry.toRoute<FloatBallAlertLayerEditor>()
                        AlertLayerEditorScreen(
                            presetId = route.presetId,
                            layerId = route.layerId,
                            onBack = { navController.popBackStack() },
                            onGone = { navController.popBackStack() },
                            onInspectPalette = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteView(paletteId))
                            },
                        )
                    }
                    myComposable<FloatBallAlertPaletteManager> {
                        val scope = rememberCoroutineScope()
                        AlertPaletteManagerScreen(
                            onBack = { navController.popBackStack() },
                            onViewPalette = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteView(paletteId))
                            },
                            onEditPalette = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteEdit(paletteId))
                            },
                            onSetTheme = { paletteId ->
                                scope.launch { applyPaletteTheme(paletteId) }
                            },
                        )
                    }
                    myComposable<FloatBallAlertPaletteView> { entry ->
                        val route = entry.toRoute<FloatBallAlertPaletteView>()
                        val scope = androidx.compose.runtime.rememberCoroutineScope()
                        AlertPaletteViewScreen(
                            paletteId = route.paletteId,
                            onBack = { navController.popBackStack() },
                            onEdit = { paletteId ->
                                guardedNavigate(FloatBallAlertPaletteEdit(paletteId))
                            },
                            onSetTheme = { paletteId ->
                                scope.launch { applyPaletteTheme(paletteId) }
                            },
                        )
                    }
                    myComposable<FloatBallAlertPaletteEdit> { entry ->
                        val route = entry.toRoute<FloatBallAlertPaletteEdit>()
                        AlertPaletteEditScreen(
                            paletteId = route.paletteId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<FloatBallAlertBlocklist> {
                        val scope = rememberCoroutineScope()
                        val actionSettings by TuneConfig.action
                            .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
                        RecentAppsBlocklistScreen(
                            onBack = { navController.popBackStack() },
                            title = stringResource(
                                hunoia.luno.floatball.R.string.float_ball_capsule_alert_blocklist,
                            ),
                            // 动效黑名单按裸包名匹配（AlertPolicy）；历史 `pkg#uid` 归一后展示。
                            current = actionSettings.floatBall.notificationCapsule.alert.appBlocklist
                                .map(::barePackageName)
                                .distinct(),
                            selectionKey = { it.packageName },
                            onSave = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction {
                                        val alert = it.floatBall.notificationCapsule.alert
                                        it.copy(
                                            floatBall = it.floatBall.copy(
                                                notificationCapsule = it.floatBall.notificationCapsule.copy(
                                                    alert = alert.copy(appBlocklist = ordered),
                                                ),
                                            ),
                                        )
                                    }
                                    TuneConfig.syncActionSnapshot()
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                    myComposable<FloatBallResultCapsule> {
                        ResultCapsuleSettingsScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<SceneRecognizeList> {
                        val scope = rememberCoroutineScope()
                        val actionSettings by TuneConfig.action
                            .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
                        RecentAppsBlocklistScreen(
                            onBack = { navController.popBackStack() },
                            title = stringResource(hunoia.luno.link.R.string.recognition_scene_list),
                            // 情景名单按裸包名匹配（SceneScanGate）；历史 `pkg#uid` 归一后展示。
                            current = actionSettings.recognition.scenePackages
                                .map(::barePackageName)
                                .distinct(),
                            selectionKey = { it.packageName },
                            onSave = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction {
                                        it.copy(
                                            recognition = it.recognition.copy(scenePackages = ordered),
                                        )
                                    }
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                    myComposable<ButtonVisibility> {
                        ButtonVisibilityScreen(
                            onBack = { navController.popBackStack() },
                            onEdit = { profileId ->
                                guardedNavigate(ButtonVisibilityEdit(profileId))
                            },
                            onNavToRecentAppsBlocklist = { guardedNavigate(RecentAppsBlocklist) },
                        )
                    }
                    myComposable<ButtonVisibilityEdit> {
                        val facades = LocalFacades.current
                        ButtonVisibilityEditScreen(
                            profileId = it.toRoute<ButtonVisibilityEdit>().profileId,
                            onBack = { navController.popBackStack() },
                            appPicker = { request -> NavigatingAppPicker(request) },
                            onPickTriggerAction = { profileId, enter ->
                                guardedNavigate(
                                    ActionSelect(
                                        visibilityProfileId = profileId,
                                        visibilityEnter = enter,
                                    ),
                                )
                            },
                            onPickCapsuleAction = { token, resultKey ->
                                guardedNavigate(
                                    ActionSelect(
                                        pickActionToken = token,
                                        pickActionResultKey = resultKey,
                                    ),
                                )
                            },
                            onSaved = { hasCapsule ->
                                // 结果胶囊的宿主是浮球服务：只配了场景胶囊、球/通知胶囊都没开时也要拉起。
                                if (hasCapsule) facades.system.refreshFloatBall(context)
                            },
                        )
                    }
                    myComposable<NotificationBlocklist> {
                        val scope = rememberCoroutineScope()
                        val actionSettings by TuneConfig.action
                            .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
                        RecentAppsBlocklistScreen(
                            onBack = { navController.popBackStack() },
                            title = stringResource(R.string.notification_blocklist),
                            // 裸包名匹配（历史 `pkg#uid` 归一），否则消费方按 packageName 匹配不上。
                            current = normalizeNotificationBlocklist(actionSettings.floatBall.notificationCapsule.blocklist),
                            selectionKey = { it.packageName },
                            onSave = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction {
                                        it.copy(
                                            floatBall = it.floatBall.copy(
                                                notificationCapsule = it.floatBall.notificationCapsule.copy(
                                                    blocklist = ordered,
                                                ),
                                            ),
                                        )
                                    }
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                    myComposable<ActionPanelList> {
                        ActionPanelListScreen(
                            onBack = { navController.popBackStack() },
                            onEditActionPanel = { panelId -> guardedNavigate(ActionPanelEdit(panelId)) },
                            onEditSinglePanel = { widgetId -> guardedNavigate(SinglePanelEdit(widgetId)) },
                            onEditGridPanel = { panelId -> guardedNavigate(GridPanelEdit(panelId)) },
                        )
                    }
                    myComposable<SinglePanelEdit> {
                        hunoia.luno.ui.settings.action.gridpanel.SinglePanelEditScreen(
                            widgetId = it.toRoute<SinglePanelEdit>().widgetId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<ActionPanelEdit> {
                        ActionPanelEditScreen(
                            panelId = it.toRoute<ActionPanelEdit>().panelId,
                            onBack = { navController.popBackStack() },
                            onPickItem = { guardedNavigate(it) },
                        )
                    }
                    myComposable<GridPanelEdit> {
                        GridPanelEditScreen(
                            panelId = it.toRoute<GridPanelEdit>().panelId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<HabitList> {
                        hunoia.luno.records.habit.HabitListScreen(
                            onBack = { navController.popBackStack() },
                            onOpenHabit = { habitId -> guardedNavigate(HabitDetail(habitId)) },
                            onNewHabit = { guardedNavigate(HabitEdit("")) },
                        )
                    }
                    myComposable<NoteEdit> {
                        hunoia.luno.records.note.NoteEditScreen(
                            noteId = it.toRoute<NoteEdit>().noteId.takeIf { id -> id.isNotBlank() },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<NotesArchive> {
                        hunoia.luno.records.note.NotesArchiveScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<HabitEdit> {
                        HabitEditScreen(
                            habitId = it.toRoute<HabitEdit>().habitId.takeIf { h -> h.isNotBlank() },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<HabitDetail> {
                        HabitDetailScreen(
                            habitId = it.toRoute<HabitDetail>().habitId,
                            onBack = { navController.popBackStack() },
                            onEdit = { habitId -> guardedNavigate(HabitEdit(habitId)) },
                        )
                    }
                    myComposable<TodoSettings> {
                        TodoSettingsScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<TrendDetail> {
                        val route = it.toRoute<TrendDetail>()
                        TrendDetailScreen(
                            metricId = route.metricId,
                            openRecord = route.openRecord,
                            onBack = { navController.popBackStack() },
                            onEditMetric = { metricId -> guardedNavigate(TrendEdit(metricId)) },
                        )
                    }
                    myComposable<TrendEdit> {
                        TrendEditScreen(
                            metricId = it.toRoute<TrendEdit>().metricId.takeIf { id -> id.isNotBlank() },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<TrendBatchRecord> {
                        TrendBatchRecordScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<TrendCompare> {
                        TrendCompareScreen(onBack = { navController.popBackStack() })
                    }
                    myComposable<hunoia.luno.ui.navigation.LedgerAccountDetail> {
                        hunoia.luno.records.ledger.LedgerAccountDetailScreen(
                            accountId = it.toRoute<hunoia.luno.ui.navigation.LedgerAccountDetail>().accountId,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<hunoia.luno.ui.navigation.LedgerStats> {
                        val routeMonth = it.toRoute<hunoia.luno.ui.navigation.LedgerStats>().month
                        hunoia.luno.records.ledger.LedgerStatsScreen(
                            initialMonth = runCatching { java.time.YearMonth.parse(routeMonth) }
                                .getOrElse { java.time.YearMonth.now() },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<hunoia.luno.ui.navigation.LedgerCategories> {
                        hunoia.luno.records.ledger.LedgerCategoriesScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<SearchEngineSettings> {
                        SearchEngineSettingsScreen(
                            onBack = { navController.popBackStack() },
                            onNavToSources = { guardedNavigate(SearchSourceSettings) },
                            onNavToEdit = { engineId ->
                                guardedNavigate(SearchEngineEdit(engineId))
                            },
                        )
                    }
                    myComposable<SearchSourceSettings> {
                        SearchSourceSettingsScreen(
                            onBack = { navController.popBackStack() },
                        )
                    }
                    myComposable<SearchEngineEdit> {
                        SearchEngineEditScreen(
                            engineId = it.toRoute<SearchEngineEdit>().engineId,
                            onBack = { navController.popBackStack() },
                            appPicker = { request -> NavigatingAppPicker(request) },
                        )
                    }
                    myComposable<GlobalGestureZoneEditor> { entry ->
                        val route = entry.toRoute<GlobalGestureZoneEditor>()
                        GlobalGestureZoneEditorScreen(
                            zoneId = route.zoneId,
                            onBack = { navController.navigateUp() },
                            onNavToTriggerEditor = { triggerId ->
                                guardedNavigate(GlobalGestureTriggerEditor(route.zoneId, triggerId))
                            },
                        )
                    }
                    myComposable<GlobalGestureTriggerEditor> { entry ->
                        val route = entry.toRoute<GlobalGestureTriggerEditor>()
                        GlobalGestureTriggerEditorScreen(
                            zoneId = route.zoneId,
                            triggerId = route.triggerId,
                            onBack = { navController.navigateUp() },
                            onNavToActionSelect = { target ->
                                guardedNavigate(
                                    ActionSelect(
                                        gestureButtonId = target.gestureButtonId,
                                        slot = target.slot,
                                        directionLabel = target.directionLabel,
                                        triggerType = target.triggerType,
                                        subGestureId = target.subGestureId,
                                        globalGestureTriggerId = target.globalGestureTriggerId,
                                    ),
                                )
                            },
                        )
                    }
                    myComposable<SubGestureEditor> {
                        SubGestureSettingsScreen(
                            onBack = { navController.navigateUp() },
                            onNavToActionSelect = { target ->
                                guardedNavigate(
                                    ActionSelect(
                                        gestureButtonId = target.gestureButtonId,
                                        slot = target.slot,
                                        directionLabel = target.directionLabel,
                                        triggerType = target.triggerType,
                                        subGestureId = target.subGestureId,
                                        globalGestureTriggerId = target.globalGestureTriggerId,
                                    ),
                                )
                            },
                        )
                    }
                    myComposable<ActionLibraryEdit> {
                        ActionLibraryEditScreen(
                            onBack = { navController.popBackStack() },
                            entryId = it.toRoute<ActionLibraryEdit>().entryId,
                            typeId = it.toRoute<ActionLibraryEdit>().typeId,
                            appPicker = { request -> NavigatingAppPicker(request) },
                        )
                    }
                }
            }
        }
    }
}
