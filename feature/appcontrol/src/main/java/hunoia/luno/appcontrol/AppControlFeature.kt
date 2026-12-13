package hunoia.luno.appcontrol

import androidx.annotation.Keep
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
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
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.serialization.Serializable

/** 应用冻结管理页。 */
@Keep
@Serializable
data object AppControl

/** 应用冻结插件：页面入口 + 导航片段 + 设置行 + 首页卡。 */
object AppControlFeature :
    FeatureContributor,
    PageContributor,
    NavContributor,
    SettingsContributor,
    HomeContributor {

    override val pages = listOf(
        PageEntry(
            id = "appcontrol.list",
            label = "应用冻结",
            iconId = "ac_unit",
            target = PageTarget.Route(AppControl),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "appcontrol.list",
            group = SettingsGroup.FEATURES,
            order = 20,
            labelRes = R.string.app_control_settings_entry,
            iconId = LunoIcons.AcUnit.id,
            pageId = "appcontrol.list",
            duplicateOfCard = "appcontrol",
        ),
    )

    override val cards = listOf(
        HomeCard(
            id = "appcontrol",
            titleRes = R.string.app_control_settings_entry,
            subtitleRes = R.string.home_feature_appfreeze_hint,
            iconId = LunoIcons.AcUnit.id,
            pageId = "appcontrol.list",
            previewKey = "freezeBadge",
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
