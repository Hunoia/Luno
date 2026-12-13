package hunoia.luno.picker

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.runtime.ActionPickedEvent
import hunoia.luno.core.runtime.Events
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable

/**
 * 动作选择器插件：页面实现 + 导航片段。
 *
 * 路由类型在 `:feature:actions`（`ActionSelect`）：所有动作消费方都要打开本页，
 * 而本模块反过来要读它们的数据，路由留在本模块会成环。
 */
object PickerFeature : FeatureContributor, NavContributor {

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<ActionSelect> { entry ->
            val target = entry.toRoute<ActionSelect>()
            // 「只挑一个动作」且指定了回传键：把结果写进调用方 entry 的
            // savedStateHandle（主进程内），由 ConsumePickedAction 回页消费。
            if (target.pickActionToken.isNotBlank() && target.pickActionResultKey.isNotBlank()) {
                Events.SubscribeEvent(ActionPickedEvent::class) { event ->
                    if (event.token == target.pickActionToken) {
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            target.pickActionResultKey,
                            JsonSerializer.encodeToString(event.action),
                        )
                    }
                }
            }
            ActionSelectContent(
                onDismissRequest = { navController.popBackStack() },
                actionSelect = target,
            )
        }
    }
}
