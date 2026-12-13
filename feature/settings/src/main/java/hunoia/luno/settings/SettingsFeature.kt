package hunoia.luno.settings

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
import hunoia.luno.link.RecognitionRulesRoute
import hunoia.luno.settings.accessibility.AccessibilityManagerScreen
import hunoia.luno.settings.action.AppIconPackSettingsScreen
import hunoia.luno.settings.action.LogSettingsScreen
import hunoia.luno.settings.action.MiniWindowAdjustScreen
import hunoia.luno.settings.action.MiniWindowSettingsScreen
import hunoia.luno.settings.action.PointerAdjustScreen
import hunoia.luno.settings.action.PointerSettingsScreen
import hunoia.luno.settings.action.RecentsGestureSettingsScreen
import hunoia.luno.settings.action.ScreenPickSettingsScreen
import hunoia.luno.settings.backup.AutoBackupSettingsScreen
import hunoia.luno.settings.model.ModelSettingsScreen
import hunoia.luno.settings.notification.NotificationPresetEditorScreen
import hunoia.luno.settings.notification.NotificationSettingsScreen
import hunoia.luno.settings.notification.PersistentNotificationSettingsScreen
import hunoia.luno.settings.permission.PrivilegedPermissionsScreen
import hunoia.luno.settings.statusbar.StatusBarIconSettingsScreen
import hunoia.luno.ui.component.sheet.AppPickerRequest
import kotlinx.coroutines.launch

/**
 * 通用设置插件：通知 / 权限 / 状态栏 / 小窗 / 指针 / 图标包 / 模型 / 日志。
 *
 * 外观、首页编排、备份与桌面图标仍由 `:app` 的 `AppNavGraph` 声明：它们依赖
 * `ui.home` 映射、自动备份子系统与启动 Activity，尚未具备独立模块的条件。
 */
object SettingsFeature : FeatureContributor, PageContributor, NavContributor {

    override val pages = listOf(
        PageEntry("settings.notifications", "通知", "notifications", PageTarget.Route(NotificationSettings)),
        PageEntry("settings.permissions", "授权总览", "verified_user", PageTarget.Route(PrivilegedPermissions)),
        PageEntry("settings.accessibility", "无障碍", "accessibility_new", PageTarget.Route(AccessibilityManager)),
        PageEntry("settings.statusBar", "状态栏图标", "tune", PageTarget.Route(StatusBarIconSettings)),
        PageEntry("settings.logs", "运行日志", "article", PageTarget.Route(LogSettings)),
        PageEntry("settings.models", "模型管理", "download", PageTarget.Route(ModelSettings)),
        PageEntry("settings.iconPack", "应用图标包", "apps", PageTarget.Route(AppIconPackSettings)),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<ScreenPickSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            ScreenPickSettingsScreen(
                onBack = { navController.popBackStack() },
                onNavToRecognition = { guardedNavigate(RecognitionRulesRoute) },
            )
        }
        myComposable<ModelSettings> {
            ModelSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<AutoBackupSettings> {
            AutoBackupSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<LogSettings> {
            LogSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<RecentsGestureSettings> {
            val scope = rememberCoroutineScope()
            val blocklistTitle = stringResource(hunoia.luno.design.R.string.recent_apps_blocklist)
            RecentsGestureSettingsScreen(
                onBack = { navController.popBackStack() },
                onNavToBlocklist = {
                    val current = TuneConfig.latestAction().recentAppsBlocklist
                    navController.openAppPicker(
                        AppPickerRequest(
                            title = blocklistTitle,
                            selectedPackageNames = current.map(::barePackageName).distinct(),
                            selectedUserId = null,
                            confirmOnSelect = false,
                            // 只有这里要区分主应用 / 分身：历史按 `pkg#userId` 存，消费方
                            // `PreviousAppTracker` 也按 blockKey 匹配。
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
        myComposable<PrivilegedPermissions> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            PrivilegedPermissionsScreen(
                onBack = { navController.popBackStack() },
                onNavToAccessibilityManager = {
                    guardedNavigate(AccessibilityManager)
                },
            )
        }
        myComposable<AccessibilityManager> {
            AccessibilityManagerScreen(onBack = { navController.popBackStack() })
        }
        myComposable<PersistentNotificationSettings> {
            PersistentNotificationSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<NotificationSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            NotificationSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenPreset = { id -> guardedNavigate(NotificationPresetEditor(id)) },
            )
        }
        myComposable<NotificationPresetEditor> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            NotificationPresetEditorScreen(
                presetId = it.toRoute<NotificationPresetEditor>().id,
                onBack = { navController.popBackStack() },
                onOpenPreset = { id -> guardedNavigate(NotificationPresetEditor(id)) },
            )
        }
        myComposable<StatusBarIconSettings> {
            StatusBarIconSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<MiniWindowSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            MiniWindowSettingsScreen(
                onBack = { navController.popBackStack() },
                onAdjustBounds = { guardedNavigate(MiniWindowAdjust) },
            )
        }
        myComposable<MiniWindowAdjust> {
            MiniWindowAdjustScreen(onBack = { navController.popBackStack() })
        }
        myComposable<PointerSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            PointerSettingsScreen(
                onBack = { navController.popBackStack() },
                onAdjustPosition = { follow -> guardedNavigate(PointerAdjust(follow)) },
            )
        }
        myComposable<AppIconPackSettings> {
            AppIconPackSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<PointerAdjust> {
            PointerAdjustScreen(
                follow = it.toRoute<PointerAdjust>().follow,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
