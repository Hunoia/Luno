package hunoia.luno.alert

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.domain.barePackageName
import hunoia.luno.core.extension.FeatureContributor
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.openAppPicker
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.domain.tune.applyPaletteTheme
import hunoia.luno.floatball.R
import hunoia.luno.floatball.settings.NotificationCapsuleSettingsScreen
import hunoia.luno.floatball.settings.alert.ActionAlertSettingsScreen
import hunoia.luno.floatball.settings.alert.AlertLayerAddScreen
import hunoia.luno.floatball.settings.alert.AlertLayerEditorScreen
import hunoia.luno.floatball.settings.alert.AlertPaletteEditScreen
import hunoia.luno.floatball.settings.alert.AlertPaletteManagerScreen
import hunoia.luno.floatball.settings.alert.AlertPaletteViewScreen
import hunoia.luno.floatball.settings.alert.AlertPresetEditorScreen
import hunoia.luno.floatball.settings.alert.AlertPresetLibraryScreen
import hunoia.luno.floatball.settings.alert.AlertSettingsScreen
import hunoia.luno.floatball.settings.alert.LockScreenAlertSettingsScreen
import hunoia.luno.floatball.settings.alert.TouchButtonAlertSettingsScreen
import hunoia.luno.ui.component.sheet.AppPickerRequest
import kotlinx.coroutines.launch

/**
 * 到达提示 / 动效插件：页面入口 + 导航片段。
 *
 * 两个应用黑名单（通知胶囊 / 动效）不再是独立路由：它们就是应用多选器，
 * 走 `:ui:design` 的 `openAppPicker`，结果在各自的点击回调里落盘。
 */
object AlertFeature : FeatureContributor, PageContributor, NavContributor {

    override val pages = listOf(
        PageEntry(
            id = "alert.notificationCapsule",
            label = "通知胶囊",
            iconId = "notifications_none",
            target = PageTarget.Route(FloatBallNotificationCapsule),
        ),
        PageEntry(
            id = "alert.settings",
            label = "到达提示",
            iconId = "animation",
            target = PageTarget.Route(FloatBallAlert),
        ),
        PageEntry(
            id = "alert.presetLibrary",
            label = "动效预设库",
            iconId = "auto_awesome",
            target = PageTarget.Route(FloatBallAlertPresetLibrary),
        ),
        PageEntry(
            id = "alert.paletteManager",
            label = "动效调色板",
            iconId = "palette",
            target = PageTarget.Route(FloatBallAlertPaletteManager),
        ),
        PageEntry(
            id = "alert.actionAlert",
            label = "动作动效",
            iconId = "animation",
            target = PageTarget.Route(FloatBallActionAlert),
        ),
        PageEntry(
            id = "alert.lockAlert",
            label = "锁屏动画",
            iconId = "lock",
            target = PageTarget.Route(FloatBallLockAlert),
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<FloatBallNotificationCapsule> {
            val scope = rememberCoroutineScope()
            val guardedNavigate = rememberGuardedNavigate(navController)
            val notificationBlocklistTitle = stringResource(hunoia.luno.design.R.string.notification_blocklist)
            val alertBlocklistTitle = stringResource(R.string.float_ball_capsule_alert_blocklist)
            NotificationCapsuleSettingsScreen(
                onBack = { navController.popBackStack() },
                onNavToNotificationBlocklist = {
                    val current = TuneConfig.latestAction().floatBall.notificationCapsule.blocklist
                    navController.openAppPicker(
                        AppPickerRequest(
                            title = notificationBlocklistTitle,
                            selectedPackageNames = current.map(::barePackageName).distinct(),
                            selectedUserId = null,
                            confirmOnSelect = false,
                            onDismiss = {},
                            onConfirm = { ordered ->
                                scope.launch {
                                    TuneConfig.updateAction {
                                        it.copy(
                                            floatBall = it.floatBall.copy(
                                                notificationCapsule = it.floatBall.notificationCapsule.copy(
                                                    blocklist = ordered,
                                                ),
                                            ),
                                        )
                                    }
                                }
                            },
                            onSelect = null,
                        ),
                    )
                },
                onNavToAlert = { guardedNavigate(FloatBallAlert) },
                onNavToAlertBlocklist = { navController.openAlertBlocklist(scope, alertBlocklistTitle) },
            )
        }
        myComposable<FloatBallActionAlert> {
            ActionAlertSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<FloatBallLockAlert> {
            LockScreenAlertSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<FloatBallButtonAlert> { entry ->
            val route = entry.toRoute<FloatBallButtonAlert>()
            val guardedNavigate = rememberGuardedNavigate(navController)
            TouchButtonAlertSettingsScreen(
                onBack = { navController.popBackStack() },
                focusButtonId = route.buttonId,
                onInspectPalette = { paletteId ->
                    guardedNavigate(FloatBallAlertPaletteView(paletteId))
                },
            )
        }
        myComposable<FloatBallAlert> {
            val scope = rememberCoroutineScope()
            val alertBlocklistTitle = stringResource(R.string.float_ball_capsule_alert_blocklist)
            AlertSettingsScreen(
                onBack = { navController.popBackStack() },
                onNavToAlertBlocklist = { navController.openAlertBlocklist(scope, alertBlocklistTitle) },
            )
        }
        myComposable<FloatBallAlertPresetLibrary> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            AlertPresetLibraryScreen(
                onBack = { navController.popBackStack() },
                onEditPreset = { presetId ->
                    guardedNavigate(FloatBallAlertPresetEditor(presetId))
                },
            )
        }
        myComposable<FloatBallAlertPresetEditor> { entry ->
            val route = entry.toRoute<FloatBallAlertPresetEditor>()
            val guardedNavigate = rememberGuardedNavigate(navController)
            AlertPresetEditorScreen(
                presetId = route.presetId,
                onBack = { navController.popBackStack() },
                onEditLayer = { layerId ->
                    guardedNavigate(FloatBallAlertLayerEditor(route.presetId, layerId))
                },
                onAddLayer = { guardedNavigate(FloatBallAlertLayerAdd(route.presetId)) },
                onGone = { navController.popBackStack() },
                onInspectPalette = { paletteId ->
                    guardedNavigate(FloatBallAlertPaletteView(paletteId))
                },
            )
        }
        myComposable<FloatBallAlertLayerAdd> { entry ->
            val route = entry.toRoute<FloatBallAlertLayerAdd>()
            val guardedNavigate = rememberGuardedNavigate(navController)
            AlertLayerAddScreen(
                presetId = route.presetId,
                onBack = { navController.popBackStack() },
                onAdded = { layerId ->
                    // 添加页只做一次选择：从返回栈移掉，层编辑器的返回直接回预设编辑器。
                    navController.popBackStack()
                    guardedNavigate(FloatBallAlertLayerEditor(route.presetId, layerId))
                },
                onGone = { navController.popBackStack() },
            )
        }
        myComposable<FloatBallAlertLayerEditor> { entry ->
            val route = entry.toRoute<FloatBallAlertLayerEditor>()
            val guardedNavigate = rememberGuardedNavigate(navController)
            AlertLayerEditorScreen(
                presetId = route.presetId,
                layerId = route.layerId,
                onBack = { navController.popBackStack() },
                onGone = { navController.popBackStack() },
                onInspectPalette = { paletteId ->
                    guardedNavigate(FloatBallAlertPaletteView(paletteId))
                },
            )
        }
        myComposable<FloatBallAlertPaletteManager> {
            val scope = rememberCoroutineScope()
            val guardedNavigate = rememberGuardedNavigate(navController)
            AlertPaletteManagerScreen(
                onBack = { navController.popBackStack() },
                onViewPalette = { paletteId ->
                    guardedNavigate(FloatBallAlertPaletteView(paletteId))
                },
                onEditPalette = { paletteId ->
                    guardedNavigate(FloatBallAlertPaletteEdit(paletteId))
                },
                onSetTheme = { paletteId -> scope.launch { applyPaletteTheme(paletteId) } },
            )
        }
        myComposable<FloatBallAlertPaletteView> { entry ->
            val route = entry.toRoute<FloatBallAlertPaletteView>()
            val scope = rememberCoroutineScope()
            val guardedNavigate = rememberGuardedNavigate(navController)
            AlertPaletteViewScreen(
                paletteId = route.paletteId,
                onBack = { navController.popBackStack() },
                onEdit = { paletteId -> guardedNavigate(FloatBallAlertPaletteEdit(paletteId)) },
                onSetTheme = { paletteId -> scope.launch { applyPaletteTheme(paletteId) } },
            )
        }
        myComposable<FloatBallAlertPaletteEdit> { entry ->
            val route = entry.toRoute<FloatBallAlertPaletteEdit>()
            AlertPaletteEditScreen(
                paletteId = route.paletteId,
                onBack = { navController.popBackStack() },
            )
        }
    }

    /** 动效黑名单：按裸包名匹配（`AlertPolicy`），历史 `pkg#uid` 归一后展示。 */
    private fun NavHostController.openAlertBlocklist(
        scope: kotlinx.coroutines.CoroutineScope,
        title: String,
    ) {
        val current = TuneConfig.latestAction().floatBall.notificationCapsule.alert.appBlocklist
        openAppPicker(
            AppPickerRequest(
                title = title,
                selectedPackageNames = current.map(::barePackageName).distinct(),
                selectedUserId = null,
                confirmOnSelect = false,
                onDismiss = {},
                onConfirm = { ordered ->
                    scope.launch {
                        TuneConfig.updateAction {
                            val alert = it.floatBall.notificationCapsule.alert
                            it.copy(
                                floatBall = it.floatBall.copy(
                                    notificationCapsule = it.floatBall.notificationCapsule.copy(
                                        alert = alert.copy(appBlocklist = ordered),
                                    ),
                                ),
                            )
                        }
                        TuneConfig.syncActionSnapshot()
                    }
                },
                onSelect = null,
            ),
        )
    }
}
