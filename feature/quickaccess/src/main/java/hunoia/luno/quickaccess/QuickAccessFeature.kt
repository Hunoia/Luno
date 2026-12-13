package hunoia.luno.quickaccess

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.domain.RecentApp
import hunoia.luno.core.extension.FeatureEntry
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.HomeCard
import hunoia.luno.core.extension.HomeContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.core.extension.SettingsContributor
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.design.navigation.AppPicker
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.PendingAppPicker
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.quickaccess.R
import hunoia.luno.quickaccess.component.RecentAppsBlocklistScreen
import hunoia.luno.quickaccess.settings.SearchEngineEditScreen
import hunoia.luno.quickaccess.settings.SearchEngineSettingsScreen
import hunoia.luno.quickaccess.settings.SearchSourceSettingsScreen
import hunoia.luno.ui.component.sheet.APP_PICKER_RESULT_USER_ID
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import hunoia.luno.ui.icon.LunoIcons

/** 搜索（快速访问）功能插件：页面入口 + 导航片段 + 设置行 + 首页卡。 */
object QuickAccessFeature : PageContributor, NavContributor, SettingsContributor, HomeContributor {

    override val entry = FeatureEntry(
        id = "quickaccess",
        label = "搜索",
        iconId = "search",
        process = FeatureProcess.MAIN,
    )

    override val pages = listOf(
        PageEntry(
            id = "search.engines",
            label = "搜索引擎",
            iconId = "search",
            target = PageTarget.Route(SearchEngineSettings),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "search.engines",
            group = SettingsGroup.FEATURES,
            order = 90,
            labelRes = R.string.search_engine_settings,
            iconId = LunoIcons.Search.id,
            pageId = "search.engines",
            duplicateOfCard = "search.engine",
        ),
    )

    override val cards = listOf(
        HomeCard(
            id = "search.engine",
            titleRes = R.string.home_feature_search,
            subtitleRes = R.string.home_feature_search_hint,
            iconId = LunoIcons.Search.id,
            pageId = "search.engines",
            previewKey = "searchPill",
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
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
        myComposable<SearchEngineSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            SearchEngineSettingsScreen(
                onBack = { navController.popBackStack() },
                onNavToSources = { guardedNavigate(SearchSourceSettings) },
                onNavToEdit = { engineId -> guardedNavigate(SearchEngineEdit(engineId)) },
            )
        }
        myComposable<SearchSourceSettings> {
            SearchSourceSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<SearchEngineEdit> {
            SearchEngineEditScreen(
                engineId = it.toRoute<SearchEngineEdit>().engineId,
                onBack = { navController.popBackStack() },
                appPicker = { request -> NavigatingAppPicker(request) },
            )
        }
    }
}
