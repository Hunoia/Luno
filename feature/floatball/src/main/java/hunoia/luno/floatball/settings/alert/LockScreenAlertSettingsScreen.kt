package hunoia.luno.floatball.settings.alert

import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import hunoia.luno.config.model.AlertLimits
import hunoia.luno.config.model.MomentAlertSettings
import hunoia.luno.config.model.toAlertPreset
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.facade.LocalFacades
import kotlinx.coroutines.launch

/**
 * 锁屏动画：执行「锁屏」动作前先播一份自包含的全屏覆盖（Cover），压到全黑再真正锁屏。
 *
 * 形态 / 幅度 / 曲线 / 时序 / 颜色 / 强度 / 速度都在本页编辑，不再引用预设库；
 * 旧配置的 `presetId` / `randomize` 会被识别并重置为关闭。
 * 未开 / 播不出时立即锁屏，不阻塞。
 */
@Composable
fun LockScreenAlertSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val facades = LocalFacades.current
    var alert by remember { mutableStateOf(TuneConfig.latestAction().floatBall.lockAlert) }
    var library by remember {
        mutableStateOf(TuneConfig.latestAction().floatBall.notificationCapsule.alertLibrary)
    }
    val themePrimary = MaterialTheme.colorScheme.primary.toArgb()

    fun toast(text: String) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    LifecycleResumeEffect(Unit) {
        val ball = TuneConfig.latestAction().floatBall
        val lock = ball.lockAlert
        library = ball.notificationCapsule.alertLibrary
        // 旧配置的锁屏预设 / 随机绑定不迁移：丢弃并关掉开关，避免凭空播一份默认圆盘。
        if (lock.hasLegacyBinding) {
            alert = lock.withoutLegacy()
            scope.launch {
                TuneConfig.updateAction { current ->
                    current.copy(
                        floatBall = current.floatBall.copy(
                            lockAlert = current.floatBall.lockAlert.withoutLegacy(),
                        ),
                    )
                }
                TuneConfig.syncActionSnapshot()
            }
            toast(resources.getString(R.string.lock_alert_legacy_reset))
        } else {
            alert = lock
        }
        onPauseOrDispose { }
    }

    fun update(transform: (MomentAlertSettings) -> MomentAlertSettings) {
        alert = transform(alert)
        scope.launch {
            TuneConfig.updateAction { current ->
                current.copy(
                    floatBall = current.floatBall.copy(
                        lockAlert = transform(current.floatBall.lockAlert),
                    ),
                )
            }
        }
    }

    fun preview() {
        if (!alert.playable) {
            toast(resources.getString(R.string.lock_alert_preview_disabled))
            return
        }
        // 试播走服务侧舞台，兜底颜色是「到达提示颜色」；锁屏页默认跟随主题，需要显式带进去。
        val paletteMissing = alert.color.paletteId?.let { id ->
            library.palettes.none { it.id == id }
        } == true
        val previewColor = if (paletteMissing) alert.color.copy(paletteId = null) else alert.color
        val preset = alert.copy(color = previewColor).toAlertPreset(fallbackColor = themePrimary)
        facades.system.previewFloatBallAlertPreset(
            context,
            preset,
            intensityPercent = alert.intensityPercent,
            speedPercent = alert.speedPercent,
        )
    }

    LunoPage(
        title = stringResource(R.string.lock_alert_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = ::preview,
                    icon = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.lock_alert_preview),
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "basic") {
                    group(
                        title = stringResource(R.string.lock_alert_basic_group),
                        subtitle = stringResource(R.string.lock_alert_basic_hint),
                    ) {
                        switchRow(
                            title = stringResource(R.string.lock_alert_enabled),
                            subtitle = stringResource(R.string.lock_alert_enabled_subtitle),
                            checked = alert.enabled,
                            onCheckedChange = { checked -> update { it.copy(enabled = checked) } },
                        )
                        item { shape ->
                            AlertKnobSlider(
                                label = stringResource(R.string.lock_alert_intensity),
                                value = alert.intensityPercent,
                                range = LockIntensityRange,
                                display = { "${it.toInt()}%" },
                                shape = shape,
                                onCommit = { value -> update { it.copy(intensityPercent = value) } },
                            )
                        }
                        item { shape ->
                            AlertKnobSlider(
                                label = stringResource(R.string.lock_alert_speed),
                                value = alert.speedPercent,
                                range = LockSpeedRange,
                                display = { "${it.toInt()}%" },
                                shape = shape,
                                onCommit = { value -> update { it.copy(speedPercent = value) } },
                            )
                        }
                    }
                }
                item(key = "timing") {
                    group(
                        title = stringResource(R.string.float_ball_layer_group_timing),
                        subtitle = stringResource(R.string.lock_alert_timing_hint),
                    ) {
                        item { shape ->
                            LayerIntSlider(
                                label = stringResource(R.string.float_ball_layer_base_millis),
                                value = alert.baseMillis,
                                range = MomentAlertSettings.BaseMillisMin..MomentAlertSettings.BaseMillisMax,
                                suffix = " ms",
                                shape = shape,
                                onCommit = { value -> update { it.copy(baseMillis = value) } },
                            )
                        }
                        item { shape ->
                            LayerIntSlider(
                                label = stringResource(R.string.float_ball_layer_cycles),
                                value = alert.cycles,
                                range = MomentAlertSettings.CyclesMin..MomentAlertSettings.CyclesMax,
                                shape = shape,
                                onCommit = { value -> update { it.copy(cycles = value) } },
                            )
                        }
                    }
                }
                item(key = "cover") {
                    CoverParamsGroup(
                        params = alert.cover,
                        onUpdate = { cover -> update { it.copy(cover = cover) } },
                    )
                }
                item(key = "appearance") {
                    group(title = stringResource(R.string.lock_alert_appearance_group)) {
                        item { shape ->
                            AlertPaletteRow(
                                title = stringResource(R.string.float_ball_layer_color),
                                library = library,
                                selectedId = alert.color.paletteId,
                                followLabel = stringResource(R.string.lock_alert_color_follow),
                                shape = shape,
                                onSelect = { id ->
                                    update { it.copy(color = it.color.copy(paletteId = id)) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val LockIntensityRange =
    AlertLimits.IntensityMin..AlertLimits.IntensityMax
private val LockSpeedRange =
    AlertLimits.SpeedMin..AlertLimits.SpeedMax
