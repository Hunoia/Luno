package hunoia.luno.actions

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.actions.library.ActionLibraryEditScreen
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.actions.shortcut.DynamicShortcutsScreen
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.core.extension.SettingsContributor
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import hunoia.luno.ui.icon.LunoIcons

/**
 * 动作库插件：动作库条目编辑页 + 动态快捷方式导入页。
 *
 * 动作**定义**仍由各模块的 `ActionContributor` 提供；本对象只负责动作库自己的页面
 * 与它们对外暴露的入口（页面 id / 设置行）。
 */
object ActionsFeature : FeatureContributor, PageContributor, NavContributor, SettingsContributor {

    override val pages = listOf(
        PageEntry(
            id = "actions.shortcuts",
            label = "动态快捷方式",
            iconId = "app_shortcut",
            target = PageTarget.Route(DynamicShortcutSettings),
        ),
        PageEntry(
            id = "actions.select",
            label = "动作深链",
            iconId = "link",
            // 只选动作并复制其 Deep Link（「数据」组里的入口），不写任何配置。
            target = PageTarget.Route(ActionSelect(copyDeepLink = true)),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "actions.shortcuts",
            group = SettingsGroup.ACTIONS,
            order = 70,
            labelRes = R.string.dynamic_shortcuts_title,
            iconId = LunoIcons.AppShortcut.id,
            pageId = "actions.shortcuts",
        ),
    )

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
