package hunoia.luno.settings.action

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.settings.R
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch

/**
 * 动作小设置聚合页：最近应用 + 手势工具（后续动作小设置并入）。
 *
 * 最近应用（黑名单 / 灵敏度 / 图标大小）与手势工具（音量 / 临时隐藏）共一页；
 * 布局（竖向/横向）不在这里：不同触钮可以绑不同方向，已拆成选择页里的两条动作。
 */
@Composable
fun RecentsGestureSettingsScreen(
    onBack: () -> Unit,
    onNavToBlocklist: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val actionSettings by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val tools = actionSettings.gestureTools

    fun update(transform: (hunoia.luno.config.model.data.GestureToolsSettings) -> hunoia.luno.config.model.data.GestureToolsSettings) {
        scope.launch { TuneConfig.updateAction { it.copy(gestureTools = transform(it.gestureTools)) } }
    }

    LunoPage(
        title = stringResource(R.string.recents_gesture_settings_title),
        onBack = onBack,
    ) {
        column {
            section(title = stringResource(R.string.recents_settings_motion_group)) {
                row(
                    icon = LunoIcons.FormatListBulleted,
                    title = stringResource(hunoia.luno.design.R.string.recent_apps_blocklist),
                    subtitle = pluralStringResource(
                        R.plurals.recents_settings_blocklist_count,
                        actionSettings.recentAppsBlocklist.size,
                        actionSettings.recentAppsBlocklist.size,
                    ),
                    onClick = onNavToBlocklist,
                )
                sliderRow(
                    value = tools.recentsSensitivityPercent.toFloat(),
                    onValueChange = { value ->
                        update { it.copy(recentsSensitivityPercent = value.toInt()) }
                    },
                    text = stringResource(R.string.recents_settings_sensitivity),
                    valueDisplay = { "${it.toInt() / 100.0}x" },
                    valueRange = 50f..300f,
                )
                sliderRow(
                    value = tools.recentsIconSizeDp.toFloat(),
                    onValueChange = { value ->
                        update { it.copy(recentsIconSizeDp = value.toInt()) }
                    },
                    text = stringResource(R.string.recents_settings_icon_size),
                    valueDisplay = { "${it.toInt()}dp" },
                    valueRange = 48f..108f,
                )
            }
            section(title = stringResource(R.string.gesture_tools_volume_group)) {
                sliderRow(
                    value = tools.volumeScrubStepThresholdDp.toFloat(),
                    onValueChange = { value ->
                        update { it.copy(volumeScrubStepThresholdDp = value.toInt()) }
                    },
                    text = stringResource(R.string.gesture_tools_volume_scrub_sensitivity),
                    valueDisplay = { "${it.toInt()}dp" },
                    valueRange = 4f..64f,
                )
            }
            section(title = stringResource(R.string.gesture_tools_trigger_hide_group)) {
                sliderRow(
                    value = tools.triggerButtonHideMs.toFloat(),
                    onValueChange = { value ->
                        update { it.copy(triggerButtonHideMs = value.toLong()) }
                    },
                    text = stringResource(R.string.gesture_tools_trigger_hide_duration),
                    valueDisplay = { "${it.toInt()}ms" },
                    valueRange = 500f..30000f,
                )
            }
        }
    }
}
