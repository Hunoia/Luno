package hunoia.luno.clipboard.ui

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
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
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.ui.icon.LunoIcons

/** 剪贴板功能插件：页面入口 + 功能身份 + 导航片段 + 设置行 + 首页卡。 */
object ClipboardFeature : PageContributor, NavContributor, SettingsContributor, HomeContributor {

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

    override val entries = listOf(
        SettingsEntry(
            id = "clipboard.history",
            group = SettingsGroup.FEATURES,
            order = 10,
            labelRes = hunoia.luno.clipboard.R.string.clipboard_settings_entry,
            iconId = LunoIcons.ContentPaste.id,
            pageId = "clipboard.history",
            duplicateOfCard = "clipboard",
        ),
    )

    override val cards = listOf(
        HomeCard(
            id = "clipboard",
            titleRes = hunoia.luno.clipboard.R.string.clipboard_settings_entry,
            subtitleRes = hunoia.luno.clipboard.R.string.home_feature_clipboard_hint,
            iconId = LunoIcons.ContentPaste.id,
            pageId = "clipboard.history",
            previewKey = "clipboardLines",
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<ClipboardRoute> {
            ClipboardScreen(onBack = { navController.popBackStack() })
        }
    }
}
