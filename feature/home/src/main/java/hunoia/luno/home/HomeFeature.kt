package hunoia.luno.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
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
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.floatball.FloatBallEdit
import hunoia.luno.gesture.settings.GestureButtonSettings
import hunoia.luno.gesture.settings.SubGestureEditor
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditor
import hunoia.luno.gesture.settings.visibility.ButtonVisibility
import hunoia.luno.gridpanel.settings.ActionPanelList
import hunoia.luno.home.settings.AppearanceSettingsScreen
import hunoia.luno.home.settings.HomeDockSettingsScreen
import hunoia.luno.home.settings.HomeFeatureSettingsScreen
import hunoia.luno.home.settings.LauncherIconSettingsScreen
import hunoia.luno.home.settings.OverscrollPageSettingsScreen
import hunoia.luno.link.RecognitionRulesRoute
import hunoia.luno.quickaccess.SearchEngineSettings
import hunoia.luno.records.HabitDetail
import hunoia.luno.records.HabitEdit
import hunoia.luno.records.HabitList
import hunoia.luno.records.LedgerAccountDetail
import hunoia.luno.records.LedgerCategories
import hunoia.luno.records.LedgerStats
import hunoia.luno.records.NoteEdit
import hunoia.luno.records.NotesArchive
import hunoia.luno.records.TodoSettings
import hunoia.luno.records.TrendBatchRecord
import hunoia.luno.records.TrendCompare
import hunoia.luno.records.TrendDetail
import hunoia.luno.records.TrendEdit
import hunoia.luno.settings.AccessibilityManager
import hunoia.luno.settings.AppIconPackSettings
import hunoia.luno.settings.AutoBackupSettings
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

/**
 * 主页插件：首页 / 记录 / 动作库 / 设置四个一级 tab，以及外观、底栏编排、
 * 功能卡片编排、越界入口四个设置页。
 *
 * 它是跨 feature 的聚合页：每张卡片、每个入口都指向某个功能模块，因此单向依赖各
 * feature；任何 feature 都不得反向依赖本模块。
 */
object HomeFeature : FeatureContributor, PageContributor, NavContributor {

    override val pages = listOf(
        // 主页是一级 tab：走 Tab 目标回到既有实例，不能 Route 目标再压一层。
        PageEntry("home.main", "主页", "home", PageTarget.Tab("Home")),
        PageEntry("home.appearance", "外观", "palette", PageTarget.Route(AppearanceSettings)),
        PageEntry("home.dock", "底栏编排", "view_week", PageTarget.Route(HomeDockSettings)),
        PageEntry("home.features", "功能卡片", "dashboard", PageTarget.Route(HomeFeatureSettings)),
        PageEntry("home.overscroll", "越界入口", "swap_horiz", PageTarget.Route(OverscrollPageSettings)),
    )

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
        myComposable<LauncherIconSettings> {
            LauncherIconSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<OverscrollPageSettings> {
            OverscrollPageSettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
