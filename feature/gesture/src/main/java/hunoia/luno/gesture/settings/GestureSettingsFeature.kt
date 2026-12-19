package hunoia.luno.gesture.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.actions.select.ActionSelect
import hunoia.luno.alert.FloatBallButtonAlert
import hunoia.luno.core.domain.barePackageName
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.core.extension.SettingsContributor
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.openAppPicker
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.gesture.settings.button.GestureButtonSettingsScreen
import hunoia.luno.gesture.settings.global.GlobalGestureTriggerEditor
import hunoia.luno.gesture.settings.global.GlobalGestureTriggerEditorScreen
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditor
import hunoia.luno.gesture.settings.global.GlobalGestureZoneEditorScreen
import hunoia.luno.gesture.settings.subgesture.SubGestureSettingsScreen
import hunoia.luno.gesture.settings.visibility.ButtonVisibility
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityEdit
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityEditScreen
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityScreen
import hunoia.luno.ui.component.sheet.AppPickerRequest
import hunoia.luno.ui.component.sheet.NavigatingAppPicker
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch

/**
 * 手势 / 触钮设置插件：页面入口 + 导航片段 + 设置行。
 *
 * 这是设置类模块的样板：页面、路由、导航片段、设置入口全在本模块，
 * `:app` 只保留 NavHost 外壳，`:feature:home` 只聚合渲染。
 */
object GestureSettingsFeature :
    FeatureContributor,
    PageContributor,
    NavContributor,
    SettingsContributor {

    override val pages = listOf(
        PageEntry(
            id = "gesture.buttons",
            label = "触钮",
            iconId = "touch_app",
            target = PageTarget.Route(ButtonVisibility),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "gesture.buttons",
            group = SettingsGroup.ACTIONS,
            order = 60,
            labelRes = hunoia.luno.gesture.R.string.button_visibility,
            iconId = LunoIcons.Visibility.id,
            pageId = "gesture.buttons",
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<GestureButtonSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            GestureButtonSettingsScreen(
                onBack = { navController.navigateUp() },
                onNavToButtonAlert = { buttonId ->
                    guardedNavigate(FloatBallButtonAlert(buttonId))
                },
                onNavToActionSelect = { target ->
                    guardedNavigate(
                        ActionSelect(
                            gestureButtonId = target.gestureButtonId,
                            slot = target.slot,
                            directionLabel = target.directionLabel,
                            triggerType = target.triggerType,
                            subGestureId = target.subGestureId,
                            globalGestureTriggerId = target.globalGestureTriggerId,
                        ),
                    )
                },
            )
        }
        myComposable<GlobalGestureZoneEditor> { entry ->
            val route = entry.toRoute<GlobalGestureZoneEditor>()
            val guardedNavigate = rememberGuardedNavigate(navController)
            GlobalGestureZoneEditorScreen(
                zoneId = route.zoneId,
                onBack = { navController.navigateUp() },
                onNavToTriggerEditor = { triggerId ->
                    guardedNavigate(GlobalGestureTriggerEditor(route.zoneId, triggerId))
                },
            )
        }
        myComposable<GlobalGestureTriggerEditor> { entry ->
            val route = entry.toRoute<GlobalGestureTriggerEditor>()
            val guardedNavigate = rememberGuardedNavigate(navController)
            GlobalGestureTriggerEditorScreen(
                zoneId = route.zoneId,
                triggerId = route.triggerId,
                onBack = { navController.navigateUp() },
                onNavToActionSelect = { target ->
                    guardedNavigate(
                        ActionSelect(
                            gestureButtonId = target.gestureButtonId,
                            slot = target.slot,
                            directionLabel = target.directionLabel,
                            triggerType = target.triggerType,
                            subGestureId = target.subGestureId,
                            globalGestureTriggerId = target.globalGestureTriggerId,
                        ),
                    )
                },
            )
        }
        myComposable<SubGestureEditor> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            SubGestureSettingsScreen(
                onBack = { navController.navigateUp() },
                onNavToActionSelect = { target ->
                    guardedNavigate(
                        ActionSelect(
                            gestureButtonId = target.gestureButtonId,
                            slot = target.slot,
                            directionLabel = target.directionLabel,
                            triggerType = target.triggerType,
                            subGestureId = target.subGestureId,
                            globalGestureTriggerId = target.globalGestureTriggerId,
                        ),
                    )
                },
            )
        }
        myComposable<ButtonVisibility> {
            val scope = rememberCoroutineScope()
            val guardedNavigate = rememberGuardedNavigate(navController)
            val title = stringResource(hunoia.luno.design.R.string.recent_apps_blocklist)
            ButtonVisibilityScreen(
                onBack = { navController.popBackStack() },
                onEdit = { profileId -> guardedNavigate(ButtonVisibilityEdit(profileId)) },
                onNavToRecentAppsBlocklist = {
                    val current = TuneConfig.latestAction().recentAppsBlocklist
                    navController.openAppPicker(
                        AppPickerRequest(
                            title = title,
                            selectedPackageNames = current.map(::barePackageName).distinct(),
                            selectedUserId = null,
                            confirmOnSelect = false,
                            distinguishUsers = true,
                            onDismiss = {},
                            onConfirm = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction { it.copy(recentAppsBlocklist = ordered) }
                                }
                            },
                            onSelect = null,
                        ),
                    )
                },
            )
        }
        myComposable<ButtonVisibilityEdit> { entry ->
            val facades = LocalFacades.current
            val context = LocalContext.current
            val guardedNavigate = rememberGuardedNavigate(navController)
            ButtonVisibilityEditScreen(
                profileId = entry.toRoute<ButtonVisibilityEdit>().profileId,
                onBack = { navController.popBackStack() },
                appPicker = { request -> NavigatingAppPicker(request) },
                onPickTriggerAction = { token, resultKey ->
                    guardedNavigate(
                        ActionSelect(
                            pickActionToken = token,
                            pickActionResultKey = resultKey,
                        ),
                    )
                },
                onPickCapsuleAction = { token, resultKey ->
                    guardedNavigate(
                        ActionSelect(
                            pickActionToken = token,
                            pickActionResultKey = resultKey,
                        ),
                    )
                },
                onSaved = { hasCapsule ->
                    // 结果胶囊的宿主是浮球服务：只配了场景胶囊、球/通知胶囊都没开时也要拉起。
                    if (hasCapsule) facades.system.refreshFloatBall(context)
                },
            )
        }
    }
}
