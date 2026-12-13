package hunoia.luno.design.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * 导航贡献：功能模块自己声明 NavGraph 片段。
 *
 * `:app` 的 `NavHost` 只遍历 `LunoPlugins.nav(...)`，不再逐页手写；新增页面只改所属模块。
 * 契约放在 `:ui:design` 是因为它必须引用 Navigation Compose 类型；不继承 `FeatureContributor`，
 * 组件库因此不必依赖插件契约模块（注册仍由 `LunoPlugins` 按 contributor 过滤）。
 */
interface NavContributor {
    fun NavGraphBuilder.graph(navController: NavHostController)
}
