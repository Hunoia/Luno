package hunoia.luno.gridpanel

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.gridpanel.settings.ActionPanelEdit
import hunoia.luno.gridpanel.settings.ActionPanelList
import hunoia.luno.gridpanel.settings.GridPanelEdit
import hunoia.luno.gridpanel.settings.SinglePanelEdit
import hunoia.luno.gridpanel.settings.panel.ActionPanelEditScreen
import hunoia.luno.gridpanel.settings.panel.ActionPanelListScreen

/**
 * 面板插件：面板列表 + 动作面板 / 网格面板 / 单功能面板的编辑页。
 *
 * 页面实现、路由、导航片段同属本模块；`:app` 只留 NavHost。
 */
object GridPanelFeature : FeatureContributor, PageContributor, NavContributor {

    override val pages = listOf(
        PageEntry(
            id = "gridpanel.panels",
            label = "面板",
            iconId = "grid_view",
            target = PageTarget.Route(ActionPanelList),
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<ActionPanelList> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            ActionPanelListScreen(
                onBack = { navController.popBackStack() },
                onEditActionPanel = { panelId -> guardedNavigate(ActionPanelEdit(panelId)) },
                onEditSinglePanel = { widgetId -> guardedNavigate(SinglePanelEdit(widgetId)) },
                onEditGridPanel = { panelId -> guardedNavigate(GridPanelEdit(panelId)) },
            )
        }
        myComposable<SinglePanelEdit> {
            hunoia.luno.gridpanel.settings.SinglePanelEditScreen(
                widgetId = it.toRoute<SinglePanelEdit>().widgetId,
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<ActionPanelEdit> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            ActionPanelEditScreen(
                panelId = it.toRoute<ActionPanelEdit>().panelId,
                onBack = { navController.popBackStack() },
                onPickItem = { target -> guardedNavigate(target) },
            )
        }
        myComposable<GridPanelEdit> {
            hunoia.luno.gridpanel.settings.GridPanelEditScreen(
                panelId = it.toRoute<GridPanelEdit>().panelId,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
