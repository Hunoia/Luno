package hunoia.luno.actions

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.actions.library.ActionLibraryEditScreen
import hunoia.luno.actions.shortcut.DynamicShortcutsScreen
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.ui.component.sheet.NavigatingAppPicker

/**
 * 动作库插件：动作库条目编辑页 + 动态快捷方式导入页。
 *
 * 动作**定义**仍由各模块的 `ActionContributor` 提供；本对象只负责动作库自己的页面。
 */
object ActionsFeature : FeatureContributor, NavContributor {

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<ActionLibraryEdit> { entry ->
            val route = entry.toRoute<ActionLibraryEdit>()
            ActionLibraryEditScreen(
                onBack = { navController.popBackStack() },
                entryId = route.entryId,
                typeId = route.typeId,
                appPicker = { request -> NavigatingAppPicker(request) },
            )
        }
        myComposable<DynamicShortcutSettings> {
            DynamicShortcutsScreen(onBack = { navController.popBackStack() })
        }
    }
}
