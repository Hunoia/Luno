package hunoia.luno.gridpanel

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.core.extension.SettingsContributor
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.core.extension.SettingsSubtitle
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.settings.ActionPanelEdit
import hunoia.luno.gridpanel.settings.ActionPanelList
import hunoia.luno.gridpanel.settings.GridPanelEdit
import hunoia.luno.gridpanel.settings.SinglePanelEdit
import hunoia.luno.gridpanel.settings.panel.ActionPanelEditScreen
import hunoia.luno.gridpanel.settings.panel.ActionPanelListScreen
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * 面板插件：面板列表 + 动作面板 / 网格面板 / 单功能面板的编辑页。
 *
 * 页面实现、路由、导航片段同属本模块；`:app` 只留 NavHost。
 */
object GridPanelFeature : FeatureContributor, PageContributor, NavContributor, SettingsContributor {

    override val pages = listOf(
        PageEntry(
            id = "gridpanel.panels",
            label = "面板",
            iconId = "grid_view",
            target = PageTarget.Route(ActionPanelList),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "gridpanel.panels",
            group = SettingsGroup.FEATURES,
            order = 80,
            labelRes = R.string.action_panel_list_group,
            iconId = LunoIcons.RadioButtonChecked.id,
            pageId = "gridpanel.panels",
            // 副标题是面板总数（动作面板 + 网格面板 + 单功能面板）：订阅动作配置实时算。
            // `flow { }` 包一层：插件对象在启动期实例化，配置只能等到真正收集时才碰。
            liveSubtitle = flow {
                emitAll(
                    TuneConfig.action.map { settings ->
                        val count = settings.actionPanels.panels.size +
                            settings.actionGridPanels.panels.size +
                            SinglePanelCatalog.widgets().size
                        SettingsSubtitle.Plural(R.plurals.action_panel_count, count)
                    },
                )
            },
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
