package hunoia.luno.gesture.settings.visibility

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.VisibilityProfile
import hunoia.luno.config.model.VisibilityScreen
import hunoia.luno.config.model.VisibilityTargetMode
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gesture.settings.visibility.ButtonVisibilityText.summary
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import hunoia.luno.gesture.R as GestureR

/** 触钮显隐场景列表：顺序即优先级，最后命中的场景生效。 */
@Composable
fun ButtonVisibilityScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onNavToRecentAppsBlocklist: () -> Unit = {},
) {
    val initial by GestureConfig.initial.collectAsStateWithLifecycle(initialValue = GestureConfig.latestInitial())
    val actionSettings by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val scope = rememberCoroutineScope()
    val profiles = initial.buttonVisibility.profiles

    fun submit(next: List<VisibilityProfile>) {
        scope.launch {
            GestureConfig.updateInitial { current ->
                current.copy(
                    buttonVisibility = current.buttonVisibility.copy(profiles = next),
                )
            }
        }
    }

    LunoPage(
        title = stringResource(GestureR.string.button_visibility),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { onEdit(NEW_VISIBILITY_PROFILE_ID) },
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(GestureR.string.button_visibility_new),
                )
            }
        },
    ) {
        list(state = rememberLazyListState()) {
            lazy {
                // 系统级显隐：应用列表与 Luno 后台（与下方按场景的触钮/悬浮球显隐区分）。
                item(key = "system_visibility") {
                    group(title = stringResource(GestureR.string.button_visibility_system_group)) {
                        switchRow(
                            icon = LunoIcons.Android,
                            title = stringResource(GestureR.string.apps_show_uiless),
                            subtitle = stringResource(GestureR.string.apps_show_uiless_hint),
                            checked = actionSettings.showUILessSystemComponents,
                            onCheckedChange = { enabled ->
                                scope.launch { TuneConfig.updateAction { it.copy(showUILessSystemComponents = enabled) } }
                            },
                        )
                        switchRow(
                            icon = LunoIcons.Android,
                            title = stringResource(GestureR.string.apps_show_noentry),
                            subtitle = stringResource(GestureR.string.apps_show_noentry_hint),
                            checked = actionSettings.showNoEntrySystemApps,
                            onCheckedChange = { enabled ->
                                scope.launch { TuneConfig.updateAction { it.copy(showNoEntrySystemApps = enabled) } }
                            },
                        )
                        switchRow(
                            icon = LunoIcons.VisibilityOff,
                            title = stringResource(GestureR.string.hide_luno_from_recents),
                            subtitle = stringResource(GestureR.string.hide_luno_from_recents_hint),
                            checked = advanced.hideLunoFromRecents,
                            onCheckedChange = { hidden ->
                                scope.launch { TuneConfig.updateAdvanced { it.copy(hideLunoFromRecents = hidden) } }
                            },
                        )
                    }
                }
                // 黑名单组：无条件从相关列表排除的应用，与上方场景显隐互不替代。
                item(key = "blocklist") {
                    group(title = stringResource(GestureR.string.button_visibility_blocklist_group)) {
                        row(
                            icon = LunoIcons.Block,
                            title = stringResource(GestureR.string.button_visibility_recent_apps_blocklist),
                            subtitle = if (actionSettings.recentAppsBlocklist.isEmpty()) {
                                stringResource(GestureR.string.button_visibility_recent_apps_blocklist_hint)
                            } else {
                                pluralStringResource(
                                    GestureR.plurals.button_visibility_recent_apps_count,
                                    actionSettings.recentAppsBlocklist.size,
                                    actionSettings.recentAppsBlocklist.size,
                                )
                            },
                            onClick = onNavToRecentAppsBlocklist,
                        )
                    }
                }
                item(key = "profiles") {
                    if (profiles.isEmpty()) {
                        EmptyState(
                            message = stringResource(GestureR.string.button_visibility_empty_desc),
                            icon = LunoIcons.Visibility,
                        )
                    } else {
                        group(title = stringResource(GestureR.string.button_visibility_scene_group)) {
                            profiles.forEach { profile ->
                                switchRow(
                                    title = profile.title(),
                                    subtitle = summary(profile),
                                    checked = profile.enabled,
                                    onClick = { onEdit(profile.id) },
                                    onCheckedChange = { enabled ->
                                        submit(
                                            profiles.map { if (it.id == profile.id) it.copy(enabled = enabled) else it },
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisibilityProfile.title(): String = name.ifBlank { summary(this) }

internal object ButtonVisibilityText {

    @Composable
    fun summary(profile: VisibilityProfile): String {
        val apps = when {
            profile.packageNames.isEmpty() -> stringResource(GestureR.string.button_visibility_summary_all_apps)
            else -> pluralStringResource(GestureR.plurals.button_visibility_apps_count, profile.packageNames.size, profile.packageNames.size)
        }
        val screens = when {
            profile.screens.isEmpty() -> stringResource(GestureR.string.button_visibility_summary_all_screens)
            else -> profile.screens.map { it.label() }.joinToString(" / ")
        }
        val action = profile.visible.label()
        val target = ButtonVisibilityText.targetSummary(profile)
        val triggerCount = profile.enterActions.size + profile.exitActions.size
        val trigger = if (triggerCount > 0) {
            " · " + pluralStringResource(GestureR.plurals.button_visibility_trigger_count, triggerCount, triggerCount)
        } else {
            ""
        }
        val capsule = if (profile.capsule != null) {
            " · " + stringResource(GestureR.string.button_visibility_capsule_summary)
        } else {
            ""
        }
        return "$apps · $screens · $action · $target$trigger$capsule"
    }

    /** 作用对象摘要：设置列表与编辑页共用，避免两处拼装分叉。 */
    @Composable
    fun targetSummary(profile: VisibilityProfile): String = when (profile.mode) {
        VisibilityTargetMode.ALL -> stringResource(GestureR.string.button_visibility_target_all)

        VisibilityTargetMode.ONLY -> stringResource(
            GestureR.string.button_visibility_target_only,
        ) + " · " + pluralStringResource(GestureR.plurals.button_visibility_target_count, profile.targetIds.size, profile.targetIds.size)

        VisibilityTargetMode.EXCEPT -> stringResource(
            GestureR.string.button_visibility_target_except,
        ) + " · " + pluralStringResource(GestureR.plurals.button_visibility_target_count, profile.targetIds.size, profile.targetIds.size)
    }

    /** 显隐效果三态文案：null = 不改显隐（纯动作场景）。 */
    @Composable
    fun Boolean?.label(): String = when (this) {
        null -> stringResource(GestureR.string.button_visibility_effect_none)
        true -> stringResource(GestureR.string.button_visibility_summary_show)
        else -> stringResource(GestureR.string.button_visibility_summary_hide)
    }

    @Composable
    fun VisibilityScreen.label(): String = when (this) {
        VisibilityScreen.LOCK_SCREEN -> stringResource(GestureR.string.button_visibility_screen_lock)
        VisibilityScreen.LAUNCHER -> stringResource(GestureR.string.button_visibility_screen_launcher)
        VisibilityScreen.LANDSCAPE -> stringResource(GestureR.string.button_visibility_screen_landscape)
        VisibilityScreen.PORTRAIT -> stringResource(GestureR.string.button_visibility_screen_portrait)
        VisibilityScreen.KEYBOARD_INPUT -> stringResource(GestureR.string.button_visibility_screen_keyboard)
        VisibilityScreen.SCREEN_OFF -> stringResource(GestureR.string.button_visibility_screen_screen_off)
    }
}

const val NEW_VISIBILITY_PROFILE_ID = "new"
