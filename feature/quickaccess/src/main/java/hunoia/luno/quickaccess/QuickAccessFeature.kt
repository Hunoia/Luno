package hunoia.luno.quickaccess

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.extension.FeatureEntry
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.quickaccess.settings.SearchEngineEditScreen
import hunoia.luno.quickaccess.settings.SearchEngineSettingsScreen
import hunoia.luno.quickaccess.settings.SearchSourceSettingsScreen
import hunoia.luno.ui.component.sheet.NavigatingAppPicker

/** 搜索（快速访问）功能插件：页面入口 + 导航片段。 */
object QuickAccessFeature : PageContributor, NavContributor {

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

    override fun NavGraphBuilder.graph(navController: NavHostController) {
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
