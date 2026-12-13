package hunoia.luno.ui.navigation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import hunoia.luno.R
import hunoia.luno.actions.ActionLibraryEdit
import hunoia.luno.actions.DynamicShortcutSettings
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.alert.FloatBallActionAlert
import hunoia.luno.alert.FloatBallAlertPaletteManager
import hunoia.luno.alert.FloatBallAlertPaletteView
import hunoia.luno.alert.FloatBallAlertPresetLibrary
import hunoia.luno.alert.FloatBallButtonAlert
import hunoia.luno.alert.FloatBallLockAlert
import hunoia.luno.alert.FloatBallNotificationCapsule
import hunoia.luno.appcontrol.AppControl
import hunoia.luno.clipboard.ClipboardRoute
import hunoia.luno.core.domain.RecentApp
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.design.navigation.AppPicker
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.PendingAppPicker
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.floatball.FloatBallEdit
import hunoia.luno.gesture.settings.GestureButtonSettings
import hunoia.luno.gesture.settings.SubGestureEditor
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditor
import hunoia.luno.gesture.settings.visibility.ButtonVisibility
import hunoia.luno.gridpanel.settings.ActionPanelList
import hunoia.luno.link.RecognitionRulesRoute
import hunoia.luno.quickaccess.SearchEngineSettings
import hunoia.luno.records.HabitDetail
import hunoia.luno.records.HabitEdit
import hunoia.luno.records.HabitList
import hunoia.luno.records.NoteEdit
import hunoia.luno.records.NotesArchive
import hunoia.luno.records.TodoSettings
import hunoia.luno.records.TrendBatchRecord
import hunoia.luno.records.TrendCompare
import hunoia.luno.records.TrendDetail
import hunoia.luno.records.TrendEdit
import hunoia.luno.settings.AccessibilityManager
import hunoia.luno.settings.AppIconPackSettings
import hunoia.luno.settings.LogSettings
import hunoia.luno.settings.MiniWindowSettings
import hunoia.luno.settings.ModelSettings
import hunoia.luno.settings.NotificationSettings
import hunoia.luno.settings.PersistentNotificationSettings
import hunoia.luno.settings.PointerSettings
import hunoia.luno.settings.PrivilegedPermissions
import hunoia.luno.settings.RecentsGestureSettings
import hunoia.luno.settings.ScreenPickSettings
import hunoia.luno.settings.StatusBarIconSettings
import hunoia.luno.ui.component.sheet.APP_PICKER_RESULT_USER_ID
import hunoia.luno.ui.home.HomeScreen
import hunoia.luno.ui.navigation.AppearanceSettings
import hunoia.luno.ui.navigation.AutoBackupSettings
import hunoia.luno.ui.navigation.HomeDockSettings
import hunoia.luno.ui.navigation.HomeFeatureSettings
import hunoia.luno.ui.navigation.LauncherIconSettings
import hunoia.luno.ui.navigation.OverscrollPageSettings
import hunoia.luno.ui.settings.action.AppearanceSettingsScreen
import hunoia.luno.ui.settings.action.HomeDockSettingsScreen
import hunoia.luno.ui.settings.action.HomeFeatureSettingsScreen
import hunoia.luno.ui.settings.action.LauncherIconSettingsScreen
import hunoia.luno.ui.settings.action.OverscrollPageSettingsScreen
import hunoia.luno.ui.settings.action.RecentAppsBlocklistScreen
import hunoia.luno.ui.settings.backup.AutoBackupSettingsScreen

/**
 * `:app` 自己拥有的页面：主页、应用选择器，以及尚未下沉到模块的设置页。
 *
 * 组装根也是贡献者：`LunoPlugins` 把生成的插件与这里一起聚合，`SideGestureApp`
 * 只剩 NavHost 外壳 + 一处 `LunoPlugins.nav(...)`。设置页迁到 `:feature:*` 后，
 * 对应块直接从本文件删除即可，`SideGestureApp` 不需要再改。
 */
object AppNavGraph : FeatureContributor, NavContributor {

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<Home> {
            val guardedNavigate = rememberGuardedNavigate(navController)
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
                onNavToRecognition = { guardedNavigate(RecognitionRulesRoute) },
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
                    guardedNavigate(ClipboardRoute)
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
                    guardedNavigate(hunoia.luno.records.LedgerCategories)
                },
                onNavToLedgerAccountDetail = { accountId ->
                    guardedNavigate(hunoia.luno.records.LedgerAccountDetail(accountId))
                },
                onNavToLedgerStats = { month ->
                    guardedNavigate(hunoia.luno.records.LedgerStats(month.toString()))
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
        myComposable<AutoBackupSettings> {
            AutoBackupSettingsScreen(onBack = { navController.popBackStack() })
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
                    title = request.title ?: stringResource(R.string.app_picker_select_title),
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
                    // 选择器回传的是「应用」而非「实例」：多数多选消费方（冻结名单 /
                    // 触钮显隐）都按裸包名匹配，不能把 `pkg#userId` 当成包名存下去；
                    // 最近应用黑名单反过来要区分分身，由请求方声明。
                    selectionKey = if (request.distinguishUsers) {
                        { RecentApp.blockKey(it.packageName, it.userId) }
                    } else {
                        { it.packageName }
                    },
                )
            }
        }
        myComposable<AppearanceSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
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
        myComposable<LauncherIconSettings> {
            LauncherIconSettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
