package hunoia.luno.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import hunoia.luno.actions.ActionLibraryEdit
import hunoia.luno.alert.FloatBallAlertPaletteView
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.HomeCard
import hunoia.luno.core.extension.HomeContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.core.extension.SettingsContributor
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.openPage
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.gesture.settings.GestureButtonSettings
import hunoia.luno.gesture.settings.SubGestureEditor
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditor
import hunoia.luno.home.settings.AppearanceSettingsScreen
import hunoia.luno.home.settings.HomeDockSettingsScreen
import hunoia.luno.home.settings.HomeFeatureSettingsScreen
import hunoia.luno.home.settings.LauncherIconSettingsScreen
import hunoia.luno.home.settings.OverscrollPageSettingsScreen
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
import hunoia.luno.ui.icon.LunoIcons

/**
 * 主页插件：首页 / 记录 / 动作库 / 设置四个一级 tab，以及外观、底栏编排、
 * 功能卡片编排、越界入口、桌面图标五个设置页。
 *
 * 它是跨 feature 的聚合页：一级 tab 的内容来自记录 / 动作库模块，因此单向依赖它们。
 * 其余功能的入口一律走页面 id（`PageCatalog`）——只有**带参**页（手势编辑、调色板查看）
 * 才直接持有对方 route，这是跨模块导航的两条受控路径之一。
 * 任何 feature 都不得反向依赖本模块。
 */
object HomeFeature :
    FeatureContributor,
    PageContributor,
    NavContributor,
    SettingsContributor,
    HomeContributor {

    override val pages = listOf(
        // 主页是一级 tab：走 Tab 目标回到既有实例，不能 Route 目标再压一层。
        PageEntry("home.main", "主页", "home", PageTarget.Tab("Home")),
        PageEntry("home.appearance", "外观", "palette", PageTarget.Route(AppearanceSettings)),
        PageEntry("home.dock", "底栏编排", "view_week", PageTarget.Route(HomeDockSettings)),
        PageEntry("home.features", "功能卡片", "dashboard", PageTarget.Route(HomeFeatureSettings)),
        PageEntry("home.overscroll", "越界入口", "swap_horiz", PageTarget.Route(OverscrollPageSettings)),
        PageEntry("home.launcherIcon", "桌面图标", "app_shortcut", PageTarget.Route(LauncherIconSettings)),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "home.appearance",
            group = SettingsGroup.FEATURES,
            order = 30,
            labelRes = R.string.action_settings_appearance_group,
            subtitleRes = R.string.appearance_settings_entry_hint,
            iconId = LunoIcons.Palette.id,
            pageId = "home.appearance",
            duplicateOfCard = "home.appearance",
        ),
    )

    override val cards = listOf(
        HomeCard(
            id = "home.appearance",
            titleRes = R.string.home_feature_appearance,
            subtitleRes = R.string.home_feature_appearance_hint,
            iconId = LunoIcons.Brush.id,
            pageId = "home.appearance",
            previewKey = "themeDots",
        ),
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
                    guardedNavigate(LedgerCategories)
                },
                onNavToLedgerAccountDetail = { accountId ->
                    guardedNavigate(LedgerAccountDetail(accountId))
                },
                onNavToLedgerStats = { month ->
                    guardedNavigate(LedgerStats(month.toString()))
                },
                onNavToNoteEdit = { noteId ->
                    guardedNavigate(NoteEdit(noteId ?: ""))
                },
                onNavToNotesArchive = {
                    guardedNavigate(NotesArchive)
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
                // 带参页：调色板查看需要 paletteId，只能持 route。
                onInspectPalette = { paletteId -> guardedNavigate(FloatBallAlertPaletteView(paletteId)) },
                onOpenPage = { pageId -> navController.openPage(pageId) },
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
