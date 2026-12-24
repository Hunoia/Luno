package hunoia.luno.settings.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.InitialSettings
import hunoia.luno.config.model.PortalReleaseMode
import hunoia.luno.config.model.ScreenPickSettings
import hunoia.luno.config.model.data.GlobalGestureSettings
import hunoia.luno.domain.gesture.GestureConfig
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.settings.R
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.theme.DialogScrollMaxHeight
import kotlinx.coroutines.launch

/**
 * 屏幕识别设置页：识屏结果参数（保存到相册）与 OCR 模型管理。
 *
 * 触发方式（长按后拖、双指、按住即触发等）与阈值已经迁到「识别区」编辑页；
 * 本页只留识屏自身参数与运行环境，避免同一参数在两处维护；识屏扫描归 `:feature:gesture-runtime`、识别规则归 `:feature:link`，本页不改轨道与规则归属。
 * 识屏诊断：一键探测「识别区开关 → Shizuku → 触摸设备」，结果弹窗展示。
 */
@Composable
fun ScreenPickSettingsScreen(
    onBack: () -> Unit,
    /** 分发规则页（规则表 / 情景识别）。 */
    onNavToRecognition: () -> Unit = {},
) {
    val facades = LocalFacades.current
    val scope = rememberCoroutineScope()
    // 识屏取字参数（二维码 / 松手去向）在识别器门面：模型在 :core:domain 的 ScreenPickSettings。
    val screenPick by facades.recognitionSettings.screenPickSettings
        .collectAsStateWithLifecycle(initialValue = GestureConfig.latestInitial().screenPick)
    fun updateScreenPick(transform: (ScreenPickSettings) -> ScreenPickSettings) {
        scope.launch { facades.recognitionSettings.updateScreenPick(transform) }
    }
    val initialSettings by GestureConfig.initial.collectAsStateWithLifecycle(
        initialValue = GestureConfig.latestInitial(),
    )
    val advancedSettings by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    val globalGesture by GestureConfig.globalGesture.collectAsStateWithLifecycle(
        initialValue = GestureConfig.latestGlobalGesture(),
    )
    // ===== 识屏诊断 =====
    // stringResource 只能在组合期取：先全部解析，onClick 协程与弹窗里只用现成字符串。
    // 结果在弹窗里展示：项数多、文案长，行副标题放不下。
    val sDiagRunning = stringResource(R.string.screen_pick_diag_running)
    val sDiagSwitchOk = stringResource(R.string.screen_pick_diag_switch_ok)
    val sDiagSwitchOff = stringResource(R.string.screen_pick_diag_switch_off)
    val sDiagShizukuOk = stringResource(R.string.screen_pick_diag_shizuku_ok)
    val sDiagShizukuFail = stringResource(R.string.screen_pick_diag_shizuku_fail)
    val sDiagDeviceOkPrefix = stringResource(R.string.screen_pick_diag_device_ok, "")
    val sDiagDeviceFail = stringResource(R.string.screen_pick_diag_device_fail)
    val sDiagNote = stringResource(R.string.screen_pick_diag_note)
    var diagRunning by remember { mutableStateOf(false) }
    var showDiagDialog by remember { mutableStateOf(false) }
    var diag by remember { mutableStateOf<ScreenPickDiag?>(null) }
    fun diagLines(d: ScreenPickDiag): List<String> = buildList {
        add(if (d.switchOk) "✓ $sDiagSwitchOk" else "✗ $sDiagSwitchOff")
        add(if (d.shizukuOk) "✓ $sDiagShizukuOk" else "✗ $sDiagShizukuFail")
        add(
            if (d.deviceName != null) {
                "✓ ${sDiagDeviceOkPrefix}${d.deviceName}"
            } else {
                "✗ $sDiagDeviceFail"
            },
        )
        if (d.allOk) add(sDiagNote)
    }

    LunoPage(
        title = stringResource(R.string.screen_pick_settings_title),
        onBack = onBack,
    ) {
        column {
            section(title = stringResource(R.string.screen_pick_settings_image_group)) {
                switchRow(
                    title = stringResource(R.string.screen_pick_save_to_gallery),
                    subtitle = stringResource(R.string.screen_pick_save_to_gallery_hint),
                    checked = advancedSettings.screenPickSaveToGallery,
                    onCheckedChange = { checked ->
                        scope.launch {
                            TuneConfig.updateAdvanced { it.copy(screenPickSaveToGallery = checked) }
                        }
                    },
                )
            }
            section(title = stringResource(R.string.screen_pick_recognition_group)) {
                row(
                    title = stringResource(hunoia.luno.link.R.string.recognition_title),
                    subtitle = stringResource(R.string.screen_pick_recognition_hint),
                    onClick = onNavToRecognition,
                )
            }
            section(
                title = stringResource(hunoia.luno.link.R.string.recognition_screen_pick_group),
                subtitle = stringResource(hunoia.luno.link.R.string.recognition_screen_pick_hint),
            ) {
                switchRow(
                    title = stringResource(hunoia.luno.link.R.string.screen_pick_enable_qr),
                    subtitle = stringResource(hunoia.luno.link.R.string.screen_pick_enable_qr_hint),
                    checked = screenPick.enableQrRecognition,
                    onCheckedChange = { checked ->
                        updateScreenPick { it.copy(enableQrRecognition = checked) }
                    },
                )
                dropdownRow(
                    title = stringResource(hunoia.luno.link.R.string.screen_pick_release_mode),
                    subtitle = stringResource(hunoia.luno.link.R.string.screen_pick_portal_toolbar_hint),
                    options = listOf(
                        stringResource(hunoia.luno.link.R.string.screen_pick_release_cancel),
                        stringResource(hunoia.luno.link.R.string.screen_pick_release_stay),
                    ),
                    selectedIndex = when (screenPick.portalReleaseMode) {
                        PortalReleaseMode.Cancel -> 0
                        PortalReleaseMode.StayInPicker -> 1
                    },
                    onSelect = { index ->
                        updateScreenPick {
                            it.copy(
                                portalReleaseMode = if (index == 0) {
                                    PortalReleaseMode.Cancel
                                } else {
                                    PortalReleaseMode.StayInPicker
                                },
                            )
                        }
                    },
                )
            }
            section(title = stringResource(R.string.screen_pick_diag_group)) {
                row(
                    title = stringResource(R.string.screen_pick_diag_run),
                    subtitle = stringResource(R.string.screen_pick_diag_hint),
                    onClick = {
                        scope.launch {
                            diagRunning = true
                            showDiagDialog = true
                            diag = null
                            diag = runScreenPickDiagChecks(initialSettings, globalGesture, facades.shizuku)
                            diagRunning = false
                        }
                    },
                )
            }
        }
    }

    if (showDiagDialog) {
        AnchoredDialog(onDismiss = { if (!diagRunning) showDiagDialog = false }) { dismiss ->
            Text(
                text = stringResource(R.string.screen_pick_diag_group),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val d = diag
            Text(
                text = when {
                    diagRunning || d == null -> sDiagRunning
                    else -> diagLines(d).joinToString("\n")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = DialogScrollMaxHeight)
                    .verticalScroll(rememberScrollState()),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                PressTextButton(
                    onClick = dismiss,
                    enabled = !diagRunning,
                ) {
                    Text(stringResource(hunoia.luno.design.R.string.close))
                }
            }
        }
    }
}

/** 识屏诊断结果：设置页负责把字段渲染成文案，这里只出事实。 */
private data class ScreenPickDiag(
    val switchOk: Boolean,
    val shizukuOk: Boolean,
    val deviceName: String?,
) {
    val allOk: Boolean get() = switchOk && shizukuOk && deviceName != null
}

/**
 * 全屏长按识屏诊断：逐项检查「开关 → Shizuku → 触摸设备探测」。
 *
 * 只能在设置页进程查静态链路；流式监听跑在无障碍服务进程（结果里提示重启服务）。
 * 设备探测与运行时扫描共用 [hunoia.luno.gesture.touchsource.TouchDeviceScanner]，
 * 避免两份 getevent 口径。
 */
private suspend fun runScreenPickDiagChecks(
    initial: InitialSettings,
    global: GlobalGestureSettings,
    shizuku: hunoia.luno.facade.ShizukuFacade,
): ScreenPickDiag {
    shizuku.updateStatus()
    val shizukuReady = shizuku.currentStatus().isReady
    val zonesReady = global.zones.any { zone ->
        zone.enabled && zone.triggers.any { it.enabled && it.hasAnyAction }
    }
    val switchOk = initial.gestureEnabled && zonesReady
    val device = if (switchOk && shizukuReady) {
        hunoia.luno.gesture.touchsource.TouchDeviceScanner.scan().touchscreen
    } else {
        null
    }
    return ScreenPickDiag(
        switchOk = switchOk,
        shizukuOk = shizukuReady,
        deviceName = device?.name?.ifBlank { device.path },
    )
}
