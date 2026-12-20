package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import hunoia.luno.config.model.alert.CoverFamily
import hunoia.luno.config.model.alert.CoverPreset
import hunoia.luno.config.model.alert.MomentAlertSettings
import hunoia.luno.config.model.alert.blankCoverPreset
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.input.LunoDialogField
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.SegmentedRows
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.row.segmentedRows
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import kotlinx.coroutines.launch
import java.util.UUID
import hunoia.luno.floatball.R as FloatBallR

/**
 * 锁屏动画：执行「锁屏」动作前先播一份自包含的全屏覆盖（Cover），压到全黑再真正锁屏。
 *
 * Cover 有独立预设库：新建 / 复制 / 重命名 / 删除 / 选择都在本页；随机只从已保存预设里抽。
 * 形态只有 5 个渲染族，族内小类靠参数与快速配方调出；没有预设时开关可开但不可播。
 */
@Composable
fun LockScreenAlertSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val facades = LocalFacades.current
    var alert by remember { mutableStateOf(TuneConfig.latestAction().floatBall.lockAlert) }
    var showPresetSheet by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        val ball = TuneConfig.latestAction().floatBall
        alert = ball.lockAlert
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

    fun updatePreset(transform: (CoverPreset) -> CoverPreset) {
        val selected = alert.selectedPreset() ?: return
        update { current ->
            current.copy(
                presets = current.presets.map { preset ->
                    if (preset.id == selected.id) transform(preset) else preset
                },
            )
        }
    }

    fun createPreset() {
        val name = uniquePresetName(
            resources.getString(FloatBallR.string.motion_preset_default_name),
            alert.presets.map { it.name },
        )
        val preset = blankCoverPreset(
            family = CoverFamily.Radial,
            name = name,
            id = newCoverPresetId(),
        )
        update { it.copy(presets = it.presets + preset, presetId = preset.id) }
        showPresetSheet = false
    }

    fun duplicatePreset(source: CoverPreset) {
        val copy = source.copy(
            id = newCoverPresetId(),
            name = uniquePresetName(
                resources.getString(FloatBallR.string.motion_preset_duplicate) + " · " + source.name,
                alert.presets.map { it.name },
            ),
        )
        update { it.copy(presets = it.presets + copy, presetId = copy.id) }
        showPresetSheet = false
    }

    fun deletePreset(target: CoverPreset) {
        update { it.withoutPreset(target.id) }
    }

    fun renamePreset(target: CoverPreset, name: String) {
        update { current ->
            current.copy(
                presets = current.presets.map {
                    if (it.id == target.id) it.copy(name = name.trim()) else it
                },
            )
        }
    }

    fun preview() {
        val preset = alert.selectedPreset()
        when {
            !alert.enabled -> showAlertSettingsToast(context, resources.getString(FloatBallR.string.lock_alert_preview_disabled))
            preset == null -> showAlertSettingsToast(context, resources.getString(FloatBallR.string.lock_alert_preview_none))
            else -> facades.system.previewFloatBallCover(context, preset)
        }
    }

    val selected = alert.selectedPreset()

    LunoPage(
        title = stringResource(FloatBallR.string.lock_alert_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = ::preview,
                    icon = LunoIcons.PlayArrow,
                    contentDescription = stringResource(FloatBallR.string.lock_alert_preview),
                )
            }
        },
        sheets = {
            if (showPresetSheet) {
                CoverPresetSheet(
                    alert = alert,
                    selected = selected,
                    onDismiss = { showPresetSheet = false },
                    onSelect = { id ->
                        update { it.copy(presetId = id) }
                        showPresetSheet = false
                    },
                    onRandom = { enabled -> update { it.copy(randomize = enabled) } },
                    onCreate = ::createPreset,
                    onRename = ::renamePreset,
                    onDuplicate = ::duplicatePreset,
                    onDelete = ::deletePreset,
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "basic") {
                    group(
                        title = stringResource(FloatBallR.string.lock_alert_basic_group),
                        subtitle = stringResource(FloatBallR.string.lock_alert_basic_hint),
                    ) {
                        switchRow(
                            title = stringResource(FloatBallR.string.lock_alert_enabled),
                            subtitle = stringResource(FloatBallR.string.lock_alert_enabled_subtitle),
                            checked = alert.enabled,
                            onCheckedChange = { checked -> update { it.copy(enabled = checked) } },
                        )
                        row(
                            title = stringResource(FloatBallR.string.lock_alert_preset),
                            subtitle = selected?.let {
                                "${it.name} · ${stringResource(it.family.labelRes())}"
                            } ?: stringResource(
                                if (alert.presets.isEmpty()) {
                                    FloatBallR.string.lock_alert_preset_empty
                                } else {
                                    FloatBallR.string.lock_alert_preset_none
                                },
                            ),
                            onClick = { showPresetSheet = true },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.lock_alert_random),
                            subtitle = pluralStringResource(
                                FloatBallR.plurals.lock_alert_random_hint,
                                alert.playablePresets.size,
                                alert.playablePresets.size,
                            ),
                            checked = alert.randomize,
                            enabled = alert.presets.isNotEmpty(),
                            onCheckedChange = { enabled -> update { it.copy(randomize = enabled) } },
                        )
                    }
                }
                if (selected == null) {
                    item(key = "empty") {
                        group(
                            title = stringResource(FloatBallR.string.lock_alert_preset_empty),
                            subtitle = stringResource(FloatBallR.string.lock_alert_preset_empty_hint),
                        ) {
                            row(
                                title = stringResource(FloatBallR.string.motion_preset_new),
                                subtitle = stringResource(FloatBallR.string.lock_alert_preset_empty_hint),
                                onClick = ::createPreset,
                            )
                        }
                    }
                } else {
                    item(key = "shape") {
                        CoverShapeGroup(
                            preset = selected,
                            onUpdate = { updated -> updatePreset { updated } },
                        )
                    }
                    item(key = "timing") {
                        CoverTimingGroup(
                            preset = selected,
                            onUpdate = { updated -> updatePreset { updated } },
                        )
                    }
                    item(key = "appearance") {
                        CoverAppearanceGroup(
                            preset = selected,
                            onUpdate = { updated -> updatePreset { updated } },
                        )
                    }
                }
            }
        }
    }
}

private data class CoverSheetEditor(
    val renameOpen: Boolean = false,
    val deleteOpen: Boolean = false,
    val renameName: String = "",
)

@Composable
private fun CoverPresetSheet(
    alert: MomentAlertSettings,
    selected: CoverPreset?,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onRandom: (Boolean) -> Unit,
    onCreate: () -> Unit,
    onRename: (CoverPreset, String) -> Unit,
    onDuplicate: (CoverPreset) -> Unit,
    onDelete: (CoverPreset) -> Unit,
) {
    var editor by remember(selected?.id) { mutableStateOf(CoverSheetEditor(renameName = selected?.name.orEmpty())) }
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(FloatBallR.string.lock_alert_preset_group),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap),
        ) {
            group(
                title = stringResource(FloatBallR.string.lock_alert_preset_group),
                subtitle = stringResource(FloatBallR.string.lock_alert_preset_hint),
            ) {
                switchRow(
                    title = stringResource(FloatBallR.string.lock_alert_random),
                    subtitle = pluralStringResource(
                        FloatBallR.plurals.lock_alert_random_hint,
                        alert.playablePresets.size,
                        alert.playablePresets.size,
                    ),
                    checked = alert.randomize,
                    enabled = alert.presets.isNotEmpty(),
                    onCheckedChange = onRandom,
                )
                row(
                    title = stringResource(FloatBallR.string.motion_preset_new),
                    onClick = onCreate,
                )
            }
            if (alert.presets.isNotEmpty()) {
                val rows = segmentedRows {
                    alert.presets.forEach { preset ->
                        item { shape ->
                            PresetChoiceRow(
                                title = preset.name,
                                subtitle = stringResource(preset.family.labelRes()),
                                selected = preset.id == alert.presetId,
                                shape = shape,
                                onClick = { onSelect(preset.id) },
                            )
                        }
                    }
                }
                SegmentedRows(rows)
            }
            if (selected != null) {
                group(title = selected.name) {
                    row(
                        title = stringResource(FloatBallR.string.motion_preset_rename),
                        onClick = {
                            editor = CoverSheetEditor(
                                renameOpen = !editor.renameOpen,
                                deleteOpen = false,
                                renameName = selected.name,
                            )
                        },
                    )
                    row(
                        title = stringResource(FloatBallR.string.motion_preset_duplicate),
                        onClick = { onDuplicate(selected) },
                    )
                    row(
                        title = stringResource(FloatBallR.string.motion_preset_delete),
                        onClick = {
                            editor = editor.copy(renameOpen = false, deleteOpen = !editor.deleteOpen)
                        },
                    )
                }
                if (editor.renameOpen) {
                    LunoDialogField(
                        value = editor.renameName,
                        onValueChange = { editor = editor.copy(renameName = it) },
                        label = stringResource(FloatBallR.string.motion_preset_name),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SegmentedGap),
                    ) {
                        PressTextButton(onClick = { editor = editor.copy(renameOpen = false) }) {
                            Text(stringResource(hunoia.luno.design.R.string.cancel))
                        }
                        PressTextButton(
                            onClick = {
                                val name = editor.renameName.trim()
                                if (name.isNotEmpty()) {
                                    onRename(selected, name)
                                    editor = editor.copy(renameOpen = false)
                                }
                            },
                        ) {
                            Text(stringResource(hunoia.luno.design.R.string.save))
                        }
                    }
                }
                if (editor.deleteOpen) {
                    Text(
                        text = stringResource(FloatBallR.string.motion_preset_delete_hint, selected.name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SegmentedGap),
                    ) {
                        PressTextButton(onClick = { editor = editor.copy(deleteOpen = false) }) {
                            Text(stringResource(hunoia.luno.design.R.string.cancel))
                        }
                        PressTextButton(
                            onClick = {
                                onDelete(selected)
                                editor = editor.copy(deleteOpen = false)
                            },
                        ) {
                            Text(
                                text = stringResource(FloatBallR.string.motion_preset_delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
) {
    LunoSettingsRow(
        title = title,
        subtitle = subtitle,
        shape = shape,
        trailing = if (selected) {
            { Icon(LunoIcons.Check.vector, contentDescription = null) }
        } else {
            null
        },
        onClick = onClick,
    )
}

private fun newCoverPresetId(): String = "cover_${UUID.randomUUID()}"
