package hunoia.luno.ui.settings.action

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.HomeFeature
import hunoia.luno.config.model.HomeTab
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.facade.PrivilegedPermission
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.home.contentDescriptionRes
import hunoia.luno.ui.home.toMainTab
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 设置 tab：功能 / 动作 / 系统 / 外观。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSettingsTab(
    onNavToClipboard: () -> Unit = {},
    onNavToAppControl: () -> Unit = {},
    activeHomeFeatures: Set<HomeFeature> = emptySet(),
    onNavToActionPanels: () -> Unit = {},
    onNavToSearchEngines: () -> Unit = {},
    onNavToFloatBallSettings: () -> Unit = {},
    onNavToNotificationCapsuleSettings: () -> Unit = {},
    onNavToAlertPresetLibrary: () -> Unit = {},
    onNavToAlertPaletteManager: () -> Unit = {},
    onNavToActionAlert: () -> Unit = {},
    onNavToLockAlert: () -> Unit = {},
    onNavToButtonAlert: () -> Unit = {},
    onNavToRecognition: () -> Unit = {},
    onNavToButtonVisibility: () -> Unit = {},
    onNavToMiniWindowSettings: () -> Unit = {},
    onNavToPointerSettings: () -> Unit = {},
    onNavToDynamicShortcuts: () -> Unit = {},
    onNavToRecentsGestureSettings: () -> Unit = {},
    onNavToScreenPickSettings: () -> Unit = {},
    onNavToModelSettings: () -> Unit = {},
    onNavToPrivilegedPermissions: () -> Unit = {},
    onNavToAccessibilityManager: () -> Unit = {},
    onNavToPersistentNotificationSettings: () -> Unit = {},
    onNavToNotificationSettings: () -> Unit = {},
    onNavToStatusBarIconSettings: () -> Unit = {},
    onNavToAppearanceSettings: () -> Unit = {},
    /**
     * 不在底栏、也没有越界路径的一级页：只剩这里一个入口，所以放在「功能」组顶部。
     *
     * 列表跟着编排走：给这页配好越界入口或放回底栏，这行自动消失。
     */
    pagesWithoutEntry: List<HomeTab> = emptyList(),
    /** 打开某个一级页（外壳切 tab）；设置页自己不出现在列表里。 */
    onOpenPage: (HomeTab) -> Unit = {},
) {
    val facades = LocalFacades.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val context = LocalContext.current
    var showFontScale by remember { mutableStateOf(false) }
    var fontScale by remember { mutableFloatStateOf(facades.system.fontScale(context)) }
    var canWriteSystemSettings by remember {
        mutableStateOf(facades.system.canWriteSystemSettings(context))
    }
    var fontScalePermissionPending by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val actionSettings by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val initialSettings by GestureConfig.initial.collectAsStateWithLifecycle(initialValue = GestureConfig.latestInitial())
    val globalGesture by GestureConfig.globalGesture.collectAsStateWithLifecycle(
        initialValue = GestureConfig.latestGlobalGesture(),
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(resumeTick) {
        fontScale = facades.system.fontScale(context)
        canWriteSystemSettings = facades.system.canWriteSystemSettings(context)
        if (fontScalePermissionPending) {
            fontScalePermissionPending = false
            if (canWriteSystemSettings) showFontScale = true
        }
    }

    fun openFontScale() {
        if (canWriteSystemSettings) {
            showFontScale = true
            return
        }
        fontScalePermissionPending = true
        val intent = facades.system.privilegedPermissionIntent(
            context,
            PrivilegedPermission.WRITE_SYSTEM_SETTINGS,
        ) ?: run {
            fontScalePermissionPending = false
            return
        }
        runCatching { context.startActivity(intent) }
            .onFailure { fontScalePermissionPending = false }
    }

    fun commitFontScale(value: Float): Boolean {
        val ok = facades.system.setFontScale(context, value)
        if (ok) {
            fontScale = facades.system.fontScale(context)
        } else {
            showToast(R.string.font_scale_write_failed)
        }
        return ok
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LunoPageList(state = rememberLazyListState()) {
            section(
                key = "features",
                title = stringResource(R.string.action_settings_feature_group),
            ) {
                // 打不开的一级页（不在底栏、没有越界路径）：这里就是它唯一的入口，放在组顶部。
                // 设置页自己不出现在列表里——它住在自己里面，救不了自己。
                pagesWithoutEntry
                    .filterNot { it == HomeTab.Settings }
                    .forEach { tab ->
                        val main = tab.toMainTab()
                        row(
                            icon = main.icon,
                            title = stringResource(main.contentDescriptionRes),
                            subtitle = stringResource(R.string.page_entry_only_hint),
                            onClick = { onOpenPage(tab) },
                        )
                    }
                // 从主页「配置组」搬来：常用工具入口，放在「功能」组顶部。
                // 已在主页功能区展示时隐藏，避免两个入口。
                if (HomeFeature.Clipboard !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.ContentPaste,
                        title = stringResource(R.string.clipboard_settings_entry),
                        onClick = onNavToClipboard,
                    )
                }
                if (HomeFeature.AppFreeze !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.AcUnit,
                        title = stringResource(R.string.app_control_settings_entry),
                        onClick = onNavToAppControl,
                    )
                }
                // 已在主页功能区展示的入口，设置里不再重复；从功能区移除后自动回来。
                if (HomeFeature.Appearance !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.Palette,
                        title = stringResource(R.string.action_settings_appearance_group),
                        subtitle = stringResource(R.string.appearance_settings_entry_hint),
                        onClick = onNavToAppearanceSettings,
                    )
                }
                row(
                    icon = LunoIcons.Adjust,
                    title = stringResource(hunoia.luno.floatball.R.string.float_ball),
                    onClick = onNavToFloatBallSettings,
                )
                row(
                    icon = LunoIcons.Notifications,
                    title = stringResource(hunoia.luno.floatball.R.string.float_ball_notification_group),
                    onClick = onNavToNotificationCapsuleSettings,
                )
                if (HomeFeature.AlertEffect !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.PlayArrow,
                        title = stringResource(hunoia.luno.floatball.R.string.float_ball_preset_library_title),
                        subtitle = stringResource(hunoia.luno.floatball.R.string.float_ball_preset_library_entry_hint),
                        onClick = onNavToAlertPresetLibrary,
                    )
                }
                if (HomeFeature.Palette !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.Palette,
                        title = stringResource(hunoia.luno.floatball.R.string.float_ball_capsule_alert_palette_manage),
                        subtitle = stringResource(hunoia.luno.floatball.R.string.float_ball_preset_palette_entry_hint),
                        onClick = onNavToAlertPaletteManager,
                    )
                }
                row(
                    icon = LunoIcons.RadioButtonChecked,
                    title = stringResource(R.string.action_panel_list_group),
                    subtitle = pluralStringResource(
                        R.plurals.action_panel_count,
                        actionSettings.actionPanels.panels.size +
                            actionSettings.actionGridPanels.panels.size +
                            hunoia.luno.gridpanel.SinglePanelCatalog.widgets().size,
                        actionSettings.actionPanels.panels.size +
                            actionSettings.actionGridPanels.panels.size +
                            hunoia.luno.gridpanel.SinglePanelCatalog.widgets().size,
                    ),
                    onClick = onNavToActionPanels,
                )
                if (HomeFeature.SearchEngine !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.Search,
                        title = stringResource(hunoia.luno.quickaccess.R.string.search_engine_settings),
                        onClick = onNavToSearchEngines,
                    )
                }
                if (HomeFeature.DispatchRules !in activeHomeFeatures) {
                    row(
                        icon = LunoIcons.Link,
                        title = stringResource(hunoia.luno.link.R.string.recognition_title),
                        onClick = onNavToRecognition,
                    )
                }
            }
            section(
                key = "effects",
                title = stringResource(R.string.action_settings_effect_group),
            ) {
                row(
                    icon = LunoIcons.PlayArrow,
                    title = stringResource(hunoia.luno.floatball.R.string.action_alert_title),
                    subtitle = stringResource(hunoia.luno.floatball.R.string.action_settings_action_alert_hint),
                    onClick = onNavToActionAlert,
                )
                row(
                    icon = LunoIcons.NotificationsActive,
                    title = stringResource(hunoia.luno.floatball.R.string.lock_alert_title),
                    subtitle = stringResource(hunoia.luno.floatball.R.string.action_settings_lock_alert_hint),
                    onClick = onNavToLockAlert,
                )
                row(
                    icon = LunoIcons.TouchApp,
                    title = stringResource(hunoia.luno.floatball.R.string.button_alert_title),
                    subtitle = stringResource(hunoia.luno.floatball.R.string.action_settings_button_alert_hint),
                    onClick = onNavToButtonAlert,
                )
            }
            section(
                key = "external_link",
                title = stringResource(R.string.action_settings_external_link_group),
            ) {
                switchRow(
                    title = stringResource(R.string.action_settings_external_link_title),
                    subtitle = stringResource(R.string.action_settings_external_link_hint),
                    checked = advanced.externalActionLink.enabled,
                    onCheckedChange = { checked ->
                        scope.launch { TuneConfig.updateAdvanced { it.copy(externalActionLink = it.externalActionLink.copy(enabled = checked)) } }
                    },
                )
                if (advanced.externalActionLink.enabled) {
                    switchRow(
                        title = stringResource(R.string.action_settings_external_link_inline_title),
                        subtitle = stringResource(R.string.action_settings_external_link_inline_hint),
                        checked = advanced.externalActionLink.inlineEnabled,
                        onCheckedChange = { checked ->
                            scope.launch { TuneConfig.updateAdvanced { it.copy(externalActionLink = it.externalActionLink.copy(inlineEnabled = checked)) } }
                        },
                    )
                }
            }
            section(
                key = "actions",
                title = stringResource(R.string.action_settings_action_group),
            ) {
                val enabledZoneCount = if (initialSettings.gestureEnabled) {
                    globalGesture.zones.count { zone ->
                        zone.enabled && zone.triggers.any { it.enabled && it.hasAnyAction }
                    }
                } else {
                    0
                }
                row(
                    icon = LunoIcons.TouchApp,
                    title = stringResource(R.string.pointer),
                    subtitle = stringResource(R.string.pointer_hint),
                    onClick = onNavToPointerSettings,
                )
                row(
                    icon = LunoIcons.FormatListBulleted,
                    title = stringResource(R.string.recents_gesture_settings_title),
                    onClick = onNavToRecentsGestureSettings,
                )
                row(
                    icon = LunoIcons.DocumentScanner,
                    title = stringResource(R.string.screen_pick_settings_title),
                    subtitle = if (enabledZoneCount > 0) {
                        pluralStringResource(R.plurals.screen_pick_settings_zones_count, enabledZoneCount, enabledZoneCount)
                    } else {
                        stringResource(R.string.screen_pick_settings_disabled)
                    },
                    onClick = onNavToScreenPickSettings,
                )
                row(
                    title = stringResource(R.string.model_settings_title),
                    subtitle = stringResource(R.string.model_settings_entry_hint),
                    onClick = onNavToModelSettings,
                )
                row(
                    icon = LunoIcons.Crop,
                    title = stringResource(R.string.action_settings_mini_window_position),
                    onClick = onNavToMiniWindowSettings,
                )
                row(
                    icon = LunoIcons.Visibility,
                    title = stringResource(hunoia.luno.gesture.R.string.button_visibility),
                    onClick = onNavToButtonVisibility,
                )
                row(
                    icon = LunoIcons.AppShortcut,
                    title = stringResource(hunoia.luno.actions.R.string.dynamic_shortcuts_title),
                    onClick = onNavToDynamicShortcuts,
                )
            }
            section(
                key = "system",
                title = stringResource(R.string.action_settings_system_group),
            ) {
                row(
                    icon = LunoIcons.TextFields,
                    title = stringResource(R.string.font_scale_entry),
                    subtitle = if (canWriteSystemSettings) {
                        stringResource(
                            R.string.font_scale_entry_summary,
                            (fontScale * 100f).roundToInt(),
                        )
                    } else {
                        stringResource(R.string.font_scale_need_permission)
                    },
                    onClick = ::openFontScale,
                )
                row(
                    icon = LunoIcons.NotificationsOff,
                    title = stringResource(R.string.persistent_notification_settings_entry),
                    onClick = onNavToPersistentNotificationSettings,
                )
                row(
                    icon = LunoIcons.VisibilityOff,
                    title = stringResource(R.string.status_bar_icons_entry),
                    onClick = onNavToStatusBarIconSettings,
                )
                row(
                    icon = LunoIcons.Accessibility,
                    title = stringResource(R.string.a11y_settings_entry),
                    subtitle = stringResource(R.string.a11y_settings_entry_hint),
                    onClick = onNavToAccessibilityManager,
                )
                row(
                    icon = LunoIcons.NotificationsActive,
                    title = stringResource(R.string.notification_display_settings_entry),
                    subtitle = stringResource(R.string.notification_display_settings_entry_hint),
                    onClick = onNavToNotificationSettings,
                )
                row(
                    icon = LunoIcons.VerifiedUser,
                    title = stringResource(R.string.perm_page_title),
                    onClick = onNavToPrivilegedPermissions,
                )
            }
        }

        if (showFontScale) {
            LunoSheet(
                onDismissRequest = { showFontScale = false },
                title = stringResource(R.string.font_scale_entry),
            ) {
                FontScaleControls(
                    current = fontScale,
                    onCommit = ::commitFontScale,
                )
            }
        }
    }
}
