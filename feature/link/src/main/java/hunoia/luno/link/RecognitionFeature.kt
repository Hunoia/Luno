package hunoia.luno.link

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.domain.barePackageName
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
import hunoia.luno.design.navigation.openAppPicker
import hunoia.luno.design.navigation.openPage
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.link.R
import hunoia.luno.recognition.RecognitionRuleEditScreen
import hunoia.luno.recognition.RecognitionSettingsScreen
import hunoia.luno.ui.component.sheet.AppPickerRequest
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch

/** 识别器功能插件：规则页入口 + 功能身份 + 导航片段 + 设置行 + 首页卡。 */
object RecognitionFeature : PageContributor, NavContributor, SettingsContributor, HomeContributor {

    override val entry = FeatureEntry(
        id = "recognition",
        label = "识别",
        iconId = "document_scanner",
        process = FeatureProcess.BOTH,
    )

    override val pages = listOf(
        PageEntry(
            id = "recognition.rules",
            label = "识别规则",
            iconId = "document_scanner",
            target = PageTarget.Route(RecognitionRulesRoute),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "recognition.rules",
            group = SettingsGroup.FEATURES,
            order = 100,
            labelRes = R.string.recognition_title,
            iconId = LunoIcons.Link.id,
            pageId = "recognition.rules",
            duplicateOfCard = "recognition.dispatch",
        ),
    )

    override val cards = listOf(
        HomeCard(
            id = "recognition.dispatch",
            titleRes = R.string.home_feature_dispatch,
            subtitleRes = R.string.home_feature_dispatch_hint,
            iconId = LunoIcons.Link.id,
            pageId = "recognition.rules",
            previewKey = "dispatchFlow",
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<RecognitionRulesRoute> {
            val scope = rememberCoroutineScope()
            val guardedNavigate = rememberGuardedNavigate(navController)
            val sceneListTitle = stringResource(R.string.recognition_scene_list)
            RecognitionSettingsScreen(
                onBack = { navController.popBackStack() },
                onEditRule = { ruleId -> guardedNavigate(RecognitionRuleEdit(ruleId)) },
                onCreateRule = { guardedNavigate(RecognitionRuleEdit("")) },
                onNavToSceneList = {
                    val current = TuneConfig.latestAction().recognition.scenePackages
                    navController.openAppPicker(
                        AppPickerRequest(
                            title = sceneListTitle,
                            // 情景名单按裸包名匹配（SceneScanGate）；历史 `pkg#uid` 归一后展示。
                            selectedPackageNames = current.map(::barePackageName).distinct(),
                            selectedUserId = null,
                            confirmOnSelect = false,
                            onDismiss = {},
                            onConfirm = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction {
                                        it.copy(
                                            recognition = it.recognition.copy(scenePackages = ordered),
                                        )
                                    }
                                }
                            },
                            onSelect = null,
                        ),
                    )
                },
                // 结果胶囊页属于 :feature:floatball；floatball 反过来依赖本模块，
                // 直接 import 会成环，因此按页面 id 打开（见 `NavController.openPage`）。
                onNavToResultCapsuleSettings = { navController.openPage("floatball.resultCapsule") },
            )
        }
        myComposable<RecognitionRuleEdit> { entry ->
            val route = entry.toRoute<RecognitionRuleEdit>()
            val actionPicker = hunoia.luno.facade.LocalFacades.current.actionPicker
            RecognitionRuleEditScreen(
                ruleId = route.ruleId,
                prefillPattern = route.pattern,
                onBack = { navController.popBackStack() },
                appPicker = { request -> NavigatingAppPicker(request) },
                actionPicker = { ctx -> actionPicker.launch(ctx) },
                subscribePickedAction = { token, onPicked ->
                    // 选择页在 :service 的独立 Activity，结果走进程内事件；token 隔离本次挑选。
                    hunoia.luno.core.runtime.Events.SubscribeEvent(
                        hunoia.luno.core.runtime.ActionPickedEvent::class,
                    ) { event ->
                        if (event.token == token) onPicked(event.action)
                    }
                },
            )
        }
    }
}
