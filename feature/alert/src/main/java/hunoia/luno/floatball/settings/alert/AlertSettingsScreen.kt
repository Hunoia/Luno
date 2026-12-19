package hunoia.luno.floatball.settings.alert

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertRandomPresetId
import hunoia.luno.facade.LocalFacades
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import hunoia.luno.floatball.R as FloatBallR

/**
 * 到达提示动效（消费方设置页）：开关 / 单选预设 / 全局强度与速度 / 行为。
 *
 * 预设库与调色板是**总设置与管理**，放在设置根目录；本页不重复它们的入口。
 * 预设选择走底部 sheet（我的预设 + 随机，需要搜索），不在本页展开长列表。
 * 试播为唯一主操作，固定右下 FAB：整页滚动时都能随时点。
 */
@Composable
fun AlertSettingsScreen(
    onBack: () -> Unit,
    onNavToAlertBlocklist: () -> Unit,
) {
    val editor = rememberAlertEditor()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val facades = LocalFacades.current
    var showPresetSheet by remember { mutableStateOf(false) }

    val alert = editor.alert
    val library = editor.library
    val selected = alert.selectedPreset(library)
    val playable = alert.enabled && alert.selectionPlayable(library)

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_alert_settings_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = {
                        if (playable) {
                            facades.system.previewFloatBallAlert(context)
                        } else {
                            val message = when {
                                !alert.enabled -> FloatBallR.string.float_ball_alert_preview_disabled

                                alert.presetId == AlertRandomPresetId ->
                                    FloatBallR.string.float_ball_alert_preset_random_empty

                                else -> FloatBallR.string.float_ball_alert_preview_none
                            }
                            showAlertSettingsToast(context, resources.getString(message))
                        }
                    },
                    icon = LunoIcons.PlayArrow,
                    contentDescription = stringResource(FloatBallR.string.float_ball_capsule_alert_preview_all),
                    contentColor = if (playable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
        sheets = {
            if (showPresetSheet) {
                AlertPresetSelectSheet(
                    library = library,
                    currentId = alert.presetId,
                    onDismiss = { showPresetSheet = false },
                    onSelect = { presetId ->
                        showPresetSheet = false
                        scope.launch { editor.commitAlert { it.copy(presetId = presetId) } }
                    },
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "alert") {
                    group(title = stringResource(FloatBallR.string.float_ball_alert_basic_group)) {
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_alert_enabled),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_alert_enabled_subtitle),
                            checked = alert.enabled,
                            onCheckedChange = { checked ->
                                editor.update { it.copy(enabled = checked) }
                            },
                        )
                        row(
                            title = stringResource(FloatBallR.string.float_ball_alert_preset),
                            subtitle = when {
                                alert.presetId == AlertRandomPresetId ->
                                    stringResource(FloatBallR.string.float_ball_alert_preset_random)

                                selected != null -> selected.displayName()

                                alert.presetId == null ->
                                    stringResource(FloatBallR.string.float_ball_alert_preset_none)

                                else -> stringResource(FloatBallR.string.float_ball_alert_preset_missing)
                            },
                            onClick = { showPresetSheet = true },
                        )
                        item { shape ->
                            AlertKnobSlider(
                                label = stringResource(FloatBallR.string.float_ball_alert_intensity),
                                value = alert.intensityPercent,
                                range = AlertIntensityRange,
                                display = { stringResource(FloatBallR.string.format_percent, it.toInt()) },
                                shape = shape,
                                onCommit = { value ->
                                    editor.update { it.copy(intensityPercent = value) }
                                },
                            )
                        }
                        item { shape ->
                            AlertKnobSlider(
                                label = stringResource(FloatBallR.string.float_ball_alert_speed),
                                value = alert.speedPercent,
                                range = AlertSpeedRange,
                                display = { stringResource(FloatBallR.string.format_percent, it.toInt()) },
                                shape = shape,
                                onCommit = { value ->
                                    editor.update { it.copy(speedPercent = value) }
                                },
                            )
                        }
                    }
                }
                item(key = "behavior") {
                    group(
                        title = stringResource(FloatBallR.string.float_ball_alert_behavior_group),
                        subtitle = stringResource(FloatBallR.string.float_ball_alert_behavior_hint),
                    ) {
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_alert_play_every),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_alert_play_every_subtitle),
                            checked = alert.playOnEveryNotification,
                            onCheckedChange = { checked ->
                                editor.update { it.copy(playOnEveryNotification = checked) }
                            },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_alert_read_text),
                            subtitle = stringResource(FloatBallR.string.float_ball_alert_read_text_subtitle),
                            checked = alert.readNotificationText,
                            onCheckedChange = { checked ->
                                editor.update { it.copy(readNotificationText = checked) }
                            },
                        )
                        row(
                            title = stringResource(FloatBallR.string.float_ball_capsule_alert_blocklist),
                            icon = LunoIcons.Block,
                            subtitle = pluralStringResource(
                                FloatBallR.plurals.float_ball_capsule_alert_blocklist_count,
                                alert.appBlocklist.size,
                                alert.appBlocklist.size,
                            ),
                            onClick = onNavToAlertBlocklist,
                        )
                    }
                }
            }
        }
    }
}

private val AlertIntensityRange =
    AlertLimits.IntensityMin..AlertLimits.IntensityMax
private val AlertSpeedRange =
    AlertLimits.SpeedMin..AlertLimits.SpeedMax
