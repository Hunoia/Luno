package hunoia.luno.appcontrol

import androidx.annotation.Keep
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import kotlinx.serialization.Serializable

/** 应用冻结管理页。 */
@Keep
@Serializable
data object AppControl

/** 应用冻结插件：页面入口 + 导航片段。 */
object AppControlFeature : FeatureContributor, PageContributor, NavContributor {

    override val pages = listOf(
        PageEntry(
            id = "appcontrol.list",
            label = "应用冻结",
            iconId = "ac_unit",
            target = PageTarget.Route(AppControl),
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<AppControl> {
            AppControlScreen(
                onBack = { navController.popBackStack() },
                appPicker = { request -> NavigatingAppPicker(request) },
            )
        }
    }
}
