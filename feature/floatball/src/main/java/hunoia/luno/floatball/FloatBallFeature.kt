package hunoia.luno.floatball

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.actions.select.FloatBallSlot
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.floatball.settings.DropZoneAdjustScreen
import hunoia.luno.floatball.settings.FloatBallEditScreen
import hunoia.luno.floatball.settings.ResultCapsuleSettingsScreen

/**
 * 悬浮球功能插件：页面入口 + 导航片段。
 *
 * 不声明 [hunoia.luno.core.extension.FeatureEntry]：悬浮球不是一个一级功能
 * （没有首页卡片、没有独立开关），只是设置页里的一组入口。
 */
object FloatBallFeature : FeatureContributor, PageContributor, NavContributor {

    override val pages = listOf(
        PageEntry(
            id = "floatball.edit",
            label = "悬浮球",
            iconId = "radio_button_unchecked",
            target = PageTarget.Route(FloatBallEdit),
        ),
        PageEntry(
            id = "floatball.resultCapsule",
            label = "结果胶囊",
            iconId = "chat_bubble_outline",
            target = PageTarget.Route(FloatBallResultCapsule),
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<FloatBallEdit> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            FloatBallEditScreen(
                onBack = { navController.popBackStack() },
                onEditTapAction = {
                    guardedNavigate(ActionSelect(floatBallSlot = FloatBallSlot.TAP))
                },
                onEditLongPressAction = {
                    guardedNavigate(ActionSelect(floatBallSlot = FloatBallSlot.LONG_PRESS))
                },
                onEditDropAction = {
                    guardedNavigate(ActionSelect(floatBallSlot = FloatBallSlot.DROP_CENTER))
                },
                onAdjustDropZone = { guardedNavigate(FloatBallDropZoneAdjust) },
            )
        }
        myComposable<FloatBallDropZoneAdjust> {
            DropZoneAdjustScreen(onBack = { navController.popBackStack() })
        }
        myComposable<FloatBallResultCapsule> {
            ResultCapsuleSettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
