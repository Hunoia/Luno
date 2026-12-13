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
import hunoia.luno.core.extension.SettingsContributor
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.core.extension.SettingsSubtitle
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.openAppPicker
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.domain.gesture.GestureConfig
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
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * 通用设置插件：通知 / 权限 / 状态栏 / 小窗 / 指针 / 图标包 / 模型 / 日志 / 自动备份。
 *
 * 设置 tab 的入口行由本模块声明（`SettingsContributor`）：文案、图标、目标页都归自己，
 * `:feature:home` 只按分组聚合渲染，不再逐个手抄回调。
 */
object SettingsFeature :
    FeatureContributor,
    PageContributor,
    NavContributor,
    SettingsContributor {

    override val pages = listOf(
        PageEntry("settings.notifications", "通知", "notifications", PageTarget.Route(NotificationSettings)),
        PageEntry("settings.permissions", "授权总览", "verified_user", PageTarget.Route(PrivilegedPermissions)),
        PageEntry("settings.accessibility", "无障碍", "accessibility_new", PageTarget.Route(AccessibilityManager)),
        PageEntry("settings.statusBar", "状态栏图标", "tune", PageTarget.Route(StatusBarIconSettings)),
        PageEntry("settings.logs", "运行日志", "article", PageTarget.Route(LogSettings)),
        PageEntry("settings.models", "模型管理", "download", PageTarget.Route(ModelSettings)),
        PageEntry("settings.iconPack", "应用图标包", "apps", PageTarget.Route(AppIconPackSettings)),
        PageEntry("settings.autoBackup", "自动备份", "backup", PageTarget.Route(AutoBackupSettings)),
        PageEntry("settings.pointer", "指针", "touch_app", PageTarget.Route(PointerSettings)),
        PageEntry("settings.recentsGesture", "最近任务手势", "format_list_bulleted", PageTarget.Route(RecentsGestureSettings)),
        PageEntry("settings.screenPick", "识屏取词", "document_scanner", PageTarget.Route(ScreenPickSettings)),
        PageEntry("settings.miniWindow", "小窗", "crop", PageTarget.Route(MiniWindowSettings)),
        PageEntry(
            "settings.persistentNotification",
            "常驻通知",
            "notifications_off",
            PageTarget.Route(PersistentNotificationSettings),
        ),
    )

    override val entries = listOf(
        SettingsEntry(
            id = "settings.pointer",
            group = SettingsGroup.ACTIONS,
            order = 10,
            labelRes = R.string.pointer,
            subtitleRes = R.string.pointer_hint,
            iconId = LunoIcons.TouchApp.id,
            pageId = "settings.pointer",
        ),
        SettingsEntry(
            id = "settings.recentsGesture",
            group = SettingsGroup.ACTIONS,
            order = 20,
            labelRes = R.string.recents_gesture_settings_title,
            iconId = LunoIcons.FormatListBulleted.id,
            pageId = "settings.recentsGesture",
        ),
        SettingsEntry(
            id = "settings.screenPick",
            group = SettingsGroup.ACTIONS,
            order = 30,
            labelRes = R.string.screen_pick_settings_title,
            iconId = LunoIcons.DocumentScanner.id,
            pageId = "settings.screenPick",
            // 副标题是已启用的识屏区域数：订阅手势配置实时算，0 个显示「未启用」。
            // `flow { }` 包一层：插件对象在启动期实例化，配置只能等到真正收集时才碰。
            liveSubtitle = flow {
                emitAll(
                    combine(GestureConfig.initial, GestureConfig.globalGesture) { initial, global ->
                        val zones = if (!initial.gestureEnabled) {
                            0
                        } else {
                            global.zones.count { zone ->
                                zone.enabled && zone.triggers.any { it.enabled && it.hasAnyAction }
                            }
                        }
                        if (zones > 0) {
                            SettingsSubtitle.Plural(R.plurals.screen_pick_settings_zones_count, zones)
                        } else {
                            SettingsSubtitle.Text(R.string.screen_pick_settings_disabled)
                        }
                    },
                )
            },
        ),
        SettingsEntry(
            id = "settings.models",
            group = SettingsGroup.ACTIONS,
            order = 40,
            labelRes = R.string.model_settings_title,
            subtitleRes = R.string.model_settings_entry_hint,
            iconId = LunoIcons.FileDownload.id,
            pageId = "settings.models",
        ),
        SettingsEntry(
            id = "settings.miniWindow",
            group = SettingsGroup.ACTIONS,
            order = 50,
            labelRes = R.string.action_settings_mini_window_position,
            iconId = LunoIcons.Crop.id,
            pageId = "settings.miniWindow",
        ),
        SettingsEntry(
            id = "settings.persistentNotification",
            group = SettingsGroup.SYSTEM,
            order = 10,
            labelRes = R.string.persistent_notification_settings_entry,
            iconId = LunoIcons.NotificationsOff.id,
            pageId = "settings.persistentNotification",
        ),
        SettingsEntry(
            id = "settings.statusBar",
            group = SettingsGroup.SYSTEM,
            order = 20,
            labelRes = R.string.status_bar_icons_entry,
            iconId = LunoIcons.VisibilityOff.id,
            pageId = "settings.statusBar",
        ),
        SettingsEntry(
            id = "settings.accessibility",
            group = SettingsGroup.SYSTEM,
            order = 30,
            labelRes = R.string.a11y_settings_entry,
            subtitleRes = R.string.a11y_settings_entry_hint,
            iconId = LunoIcons.Accessibility.id,
            pageId = "settings.accessibility",
        ),
        SettingsEntry(
            id = "settings.notifications",
            group = SettingsGroup.SYSTEM,
            order = 40,
            labelRes = R.string.notification_display_settings_entry,
            subtitleRes = R.string.notification_display_settings_entry_hint,
            iconId = LunoIcons.NotificationsActive.id,
            pageId = "settings.notifications",
        ),
        SettingsEntry(
            id = "settings.permissions",
            group = SettingsGroup.SYSTEM,
            order = 50,
            labelRes = R.string.perm_page_title,
            iconId = LunoIcons.VerifiedUser.id,
            pageId = "settings.permissions",
        ),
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
