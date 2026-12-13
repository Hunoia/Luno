package hunoia.luno.clipboard

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import hunoia.luno.core.extension.FeatureEntry
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable

/** 剪贴板功能插件：页面入口 + 功能身份 + 导航片段。 */
object ClipboardFeature : PageContributor, NavContributor {

    override val entry = FeatureEntry(
        id = "clipboard",
        label = "剪贴板",
        iconId = "content_paste",
        process = FeatureProcess.BOTH,
    )

    override val pages = listOf(
        PageEntry(
            id = "clipboard.history",
            label = "剪贴板",
            iconId = "content_paste",
            target = PageTarget.Route(ClipboardRoute),
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<ClipboardRoute> {
            ClipboardScreen(onBack = { navController.popBackStack() })
        }
    }
}
