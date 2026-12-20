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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import hunoia.luno.config.model.SwipeIndicator
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.AlertRandomPresetId
import hunoia.luno.config.model.alert.TouchButtonAlertSettings
import hunoia.luno.config.model.blankIndicatorPreset
import hunoia.luno.config.model.data.GestureButton
import hunoia.luno.domain.gesture.GestureConfig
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
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import kotlinx.coroutines.launch
import java.util.UUID
import hunoia.luno.floatball.R as FloatBallR

/**
 * 触钮动画：两段互不冲突。
 *
 * - **预设动效**：按下即播、跟手；每个触钮单独绑定（镜像钮共用源钮）。
 * - **滑动指示条**：滑过阈值才出现，是一条被手指拉出来的屏幕边（贴边流体）。
 *   指示条有独立预设库，大小 / 描边 / 颜色 / 手感都在预设里；随机只从已保存预设里抽。
 */
@Composable
fun TouchButtonAlertSettingsScreen(
    onBack: () -> Unit,
    focusButtonId: String? = null,
    onInspectPalette: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val facades = LocalFacades.current
    var alert by remember {
        mutableStateOf(TuneConfig.latestAction().floatBall.buttonAlert)
    }
    var library by remember {
        mutableStateOf<AlertLibrary>(
            TuneConfig.latestAction().floatBall.notificationCapsule.alertLibrary,
        )
    }
    var buttons by remember { mutableStateOf<List<GestureButton>>(GestureConfig.latestButtons()) }
    var indicator by remember { mutableStateOf(TuneConfig.latestGesture().swipeIndicator) }
    var pickButtonId by remember { mutableStateOf<String?>(null) }
    var showIndicatorSheet by remember { mutableStateOf(false) }
    var showColorPicker by rememberSaveable { mutableStateOf(false) }
    var showSecondaryColorPicker by rememberSaveable { mutableStateOf(false) }
    var showStrokeColorPicker by rememberSaveable { mutableStateOf(false) }
    var previewPresetId by rememberSaveable { mutableStateOf<String?>(null) }

    LifecycleResumeEffect(Unit) {
        val action = TuneConfig.latestAction()
        alert = action.floatBall.buttonAlert
        library = action.floatBall.notificationCapsule.alertLibrary
        buttons = GestureConfig.latestButtons()
        indicator = TuneConfig.latestGesture().swipeIndicator
        // 已有绑定但还没选过试播样本时，给 FAB 一个可播的具体预设；随机绑定取一次样本。
        if (previewPresetId == null) {
            previewPresetId = alert.bindings.values.firstOrNull()?.let { id ->
                if (id == AlertRandomPresetId) library.randomPickerPreset()?.id else id
            }
        }
        onPauseOrDispose { }
    }

    fun updateAlert(transform: (TouchButtonAlertSettings) -> TouchButtonAlertSettings) {
        alert = transform(alert)
        scope.launch {
            TuneConfig.updateAction { current ->
                current.copy(
                    floatBall = current.floatBall.copy(
                        buttonAlert = transform(current.floatBall.buttonAlert),
                    ),
                )
            }
        }
    }

    fun updateIndicator(transform: (SwipeIndicator) -> SwipeIndicator) {
        indicator = transform(indicator)
        scope.launch {
            TuneConfig.updateGesture { current ->
                current.copy(swipeIndicator = transform(current.swipeIndicator))
            }
        }
    }

    fun updateIndicatorPreset(transform: (IndicatorPreset) -> IndicatorPreset) {
        val selected = indicator.selectedPreset() ?: return
        updateIndicator { current ->
            current.copy(
                presets = current.presets.map { preset ->
                    if (preset.id == selected.id) transform(preset) else preset
                },
            )
        }
    }

    fun createIndicator() {
        val name = uniquePresetName(
            resources.getString(FloatBallR.string.motion_preset_default_name),
            indicator.presets.map { it.name },
        )
        val preset = blankIndicatorPreset(
            family = IndicatorFamily.Fluid,
            name = name,
            id = newIndicatorPresetId(),
        )
        updateIndicator { it.copy(presets = it.presets + preset, presetId = preset.id) }
        showIndicatorSheet = false
    }

    fun duplicateIndicator(source: IndicatorPreset) {
        val copy = source.copy(
            id = newIndicatorPresetId(),
            name = uniquePresetName(
                resources.getString(FloatBallR.string.motion_preset_duplicate) + " · " + source.name,
                indicator.presets.map { it.name },
            ),
        )
        updateIndicator { it.copy(presets = it.presets + copy, presetId = copy.id) }
        showIndicatorSheet = false
    }

    fun renameIndicatorPreset(target: IndicatorPreset, name: String) {
        updateIndicator { current ->
            current.copy(
                presets = current.presets.map {
                    if (it.id == target.id) it.copy(name = name.trim()) else it
                },
            )
        }
    }

    fun deleteIndicatorPreset(target: IndicatorPreset) {
        updateIndicator { it.withoutPreset(target.id) }
    }

    fun presetName(presetId: String?): String = library.presetSelectionLabel(
        id = presetId,
        context = context,
        noneLabel = resources.getString(FloatBallR.string.button_alert_unbound),
    )

    val orderedButtons = remember(buttons, focusButtonId) {
        if (focusButtonId == null) {
            buttons
        } else {
            buttons.sortedBy { if (it.id == focusButtonId) 0 else 1 }
        }
    }
    val previewPreset: AlertPreset? = (
        previewPresetId?.let { library.presetById(it) }
            ?: alert.bindings.values.firstOrNull()?.let { library.presetById(it) }
        )
    val indicatorPreset = indicator.selectedPreset()

    LunoPage(
        title = stringResource(FloatBallR.string.button_alert_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = {
                        when {
                            !alert.enabled -> showAlertSettingsToast(context, resources.getString(FloatBallR.string.button_alert_preview_disabled))

                            previewPreset == null || !previewPreset.isPlayable() ->
                                showAlertSettingsToast(context, resources.getString(FloatBallR.string.button_alert_preview_none))

                            else -> facades.system.previewFloatBallAlertPreset(
                                context,
                                previewPreset,
                                intensityPercent = alert.intensityPercent,
                                speedPercent = alert.speedPercent,
                            )
                        }
                    },
                    icon = LunoIcons.PlayArrow,
                    contentDescription = stringResource(FloatBallR.string.button_alert_preview),
                )
            }
        },
        sheets = {
            pickButtonId?.let { buttonId ->
                AlertPresetSelectSheet(
                    library = library,
                    currentId = alert.presetFor(buttonId),
                    onDismiss = { pickButtonId = null },
                    onSelect = { presetId ->
                        pickButtonId = null
                        previewPresetId = if (presetId == AlertRandomPresetId) {
                            library.randomPickerPreset()?.id
                        } else {
                            presetId
                        }
                        updateAlert { it.withBinding(buttonId, presetId) }
                    },
                    noneSubtitle = stringResource(FloatBallR.string.button_alert_unbound_hint),
                    randomSubtitle = stringResource(FloatBallR.string.button_alert_random_hint),
                )
            }
            if (showIndicatorSheet) {
                IndicatorPresetSheet(
                    indicator = indicator,
                    selected = indicatorPreset,
                    onDismiss = { showIndicatorSheet = false },
                    onSelect = { id ->
                        updateIndicator { it.copy(presetId = id) }
                        showIndicatorSheet = false
                    },
                    onRandom = { enabled -> updateIndicator { it.copy(randomize = enabled) } },
                    onCreate = ::createIndicator,
                    onRename = ::renameIndicatorPreset,
                    onDuplicate = ::duplicateIndicator,
                    onDelete = ::deleteIndicatorPreset,
                )
            }
            if (showColorPicker && indicatorPreset != null) {
                val scheme = MaterialTheme.colorScheme
                ColorPickerBottomSheet(
                    onDismissRequest = { showColorPicker = false },
                    initialSelection = indicatorPreset.color.toInitialSelection(
                        scheme,
                        primaryFallback = true,
                    ),
                    onColorSelected = { selection ->
                        showColorPicker = false
                        updateIndicatorPreset { it.copy(color = selection.toColorSpec(scheme)) }
                    },
                )
            }
            if (showSecondaryColorPicker && indicatorPreset != null) {
                val scheme = MaterialTheme.colorScheme
                ColorPickerBottomSheet(
                    onDismissRequest = { showSecondaryColorPicker = false },
                    initialSelection = indicatorPreset.secondaryColor.toInitialSelection(
                        scheme,
                        primaryFallback = true,
                    ),
                    onColorSelected = { selection ->
                        showSecondaryColorPicker = false
                        updateIndicatorPreset {
                            it.copy(secondaryColor = selection.toColorSpec(scheme))
                        }
                    },
                )
            }
            if (showStrokeColorPicker && indicatorPreset != null) {
                val scheme = MaterialTheme.colorScheme
                ColorPickerBottomSheet(
                    onDismissRequest = { showStrokeColorPicker = false },
                    initialSelection = indicatorPreset.strokeColor.toInitialSelection(
                        scheme,
                        primaryFallback = true,
                    ),
                    onColorSelected = { selection ->
                        showStrokeColorPicker = false
                        updateIndicatorPreset {
                            it.copy(strokeColor = selection.toColorSpec(scheme))
                        }
                    },
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "effect") {
                    group(
                        title = stringResource(FloatBallR.string.button_alert_effect_group),
                        subtitle = stringResource(FloatBallR.string.button_alert_effect_hint),
                    ) {
                        switchRow(
                            title = stringResource(FloatBallR.string.button_alert_enabled),
                            subtitle = stringResource(FloatBallR.string.button_alert_enabled_subtitle),
                            checked = alert.enabled,
                            onCheckedChange = { checked ->
                                updateAlert { it.copy(enabled = checked) }
                            },
                        )
                        item { shape ->
                            AlertKnobSlider(
                                label = stringResource(FloatBallR.string.button_alert_intensity),
                                value = alert.intensityPercent,
                                range = ButtonIntensityRange,
                                display = { stringResource(FloatBallR.string.format_percent, it.toInt()) },
                                shape = shape,
                                onCommit = { value ->
                                    updateAlert { it.copy(intensityPercent = value) }
                                },
                            )
                        }
                        item { shape ->
                            AlertKnobSlider(
                                label = stringResource(FloatBallR.string.button_alert_speed),
                                value = alert.speedPercent,
                                range = ButtonSpeedRange,
                                display = { stringResource(FloatBallR.string.format_percent, it.toInt()) },
                                shape = shape,
                                onCommit = { value -> updateAlert { it.copy(speedPercent = value) } },
                            )
                        }
                    }
                }
                item(key = "indicator") {
                    group(
                        title = stringResource(FloatBallR.string.button_alert_indicator_group),
                        subtitle = stringResource(FloatBallR.string.button_alert_indicator_group_hint),
                    ) {
                        switchRow(
                            title = stringResource(FloatBallR.string.button_alert_indicator_enabled),
                            subtitle = stringResource(FloatBallR.string.button_alert_indicator_hint),
                            checked = indicator.enabled,
                            onCheckedChange = { checked ->
                                updateIndicator { it.copy(enabled = checked) }
                            },
                        )
                        row(
                            title = stringResource(FloatBallR.string.swipe_indicator_preset),
                            subtitle = indicatorPreset?.let {
                                "${it.name} · ${stringResource(it.family.labelRes())}"
                            } ?: stringResource(
                                if (indicator.presets.isEmpty()) {
                                    FloatBallR.string.swipe_indicator_preset_empty
                                } else {
                                    FloatBallR.string.swipe_indicator_preset_none
                                },
                            ),
                            onClick = { showIndicatorSheet = true },
                        )
                        switchRow(
                            title = stringResource(FloatBallR.string.swipe_indicator_random),
                            subtitle = pluralStringResource(
                                FloatBallR.plurals.swipe_indicator_random_hint,
                                indicator.playablePresets.size,
                                indicator.playablePresets.size,
                            ),
                            checked = indicator.randomize,
                            enabled = indicator.presets.isNotEmpty(),
                            onCheckedChange = { enabled ->
                                updateIndicator { it.copy(randomize = enabled) }
                            },
                        )
                    }
                }
                if (indicatorPreset == null) {
                    item(key = "indicator-empty") {
                        group(
                            title = stringResource(FloatBallR.string.swipe_indicator_preset_empty),
                            subtitle = stringResource(FloatBallR.string.swipe_indicator_preset_empty_hint),
                        ) {
                            row(
                                title = stringResource(FloatBallR.string.motion_preset_new),
                                onClick = ::createIndicator,
                            )
                        }
                    }
                } else {
                    item(key = "indicator-style") {
                        IndicatorStyleGroup(
                            preset = indicatorPreset,
                            onUpdate = { updated -> updateIndicatorPreset { updated } },
                        )
                    }
                    item(key = "indicator-appearance") {
                        IndicatorAppearanceGroup(
                            preset = indicatorPreset,
                            library = library,
                            onUpdate = { updated -> updateIndicatorPreset { updated } },
                            onPickColor = { showColorPicker = true },
                            onPickSecondaryColor = { showSecondaryColorPicker = true },
                            onPickStrokeColor = { showStrokeColorPicker = true },
                            onInspectPalette = onInspectPalette,
                        )
                    }
                    item(key = "indicator-handfeel") {
                        IndicatorHandfeelGroup(
                            preset = indicatorPreset,
                            onUpdate = { updated -> updateIndicatorPreset { updated } },
                        )
                    }
                }
                item(key = "bindings") {
                    group(
                        title = stringResource(FloatBallR.string.button_alert_bindings_group),
                        subtitle = stringResource(FloatBallR.string.button_alert_bindings_hint),
                        badgeText = "${buttons.count { alert.presetFor(it.id) != null }}",
                    ) {
                        if (orderedButtons.isEmpty()) {
                            row(
                                title = stringResource(FloatBallR.string.button_alert_no_buttons),
                                subtitle = stringResource(FloatBallR.string.button_alert_no_buttons_hint),
                            )
                        } else {
                            orderedButtons.forEach { button ->
                                row(
                                    title = button.displayTitle(),
                                    subtitle = presetName(alert.presetFor(button.id)),
                                    icon = LunoIcons.PlayArrow,
                                    onClick = { pickButtonId = button.id },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class PresetSheetEditor(
    val renameOpen: Boolean = false,
    val deleteOpen: Boolean = false,
    val renameName: String = "",
)

@Composable
private fun IndicatorPresetSheet(
    indicator: SwipeIndicator,
    selected: IndicatorPreset?,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onRandom: (Boolean) -> Unit,
    onCreate: () -> Unit,
    onRename: (IndicatorPreset, String) -> Unit,
    onDuplicate: (IndicatorPreset) -> Unit,
    onDelete: (IndicatorPreset) -> Unit,
) {
    var editor by remember(selected?.id) { mutableStateOf(PresetSheetEditor(renameName = selected?.name.orEmpty())) }
    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(FloatBallR.string.swipe_indicator_preset_group),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap),
        ) {
            group(
                title = stringResource(FloatBallR.string.swipe_indicator_preset_group),
                subtitle = stringResource(FloatBallR.string.swipe_indicator_preset_hint),
            ) {
                switchRow(
                    title = stringResource(FloatBallR.string.swipe_indicator_random),
                    subtitle = pluralStringResource(
                        FloatBallR.plurals.swipe_indicator_random_hint,
                        indicator.playablePresets.size,
                        indicator.playablePresets.size,
                    ),
                    checked = indicator.randomize,
                    enabled = indicator.presets.isNotEmpty(),
                    onCheckedChange = onRandom,
                )
                row(
                    title = stringResource(FloatBallR.string.motion_preset_new),
                    onClick = onCreate,
                )
            }
            if (indicator.presets.isNotEmpty()) {
                val rows = segmentedRows {
                    indicator.presets.forEach { preset ->
                        item { shape ->
                            IndicatorPresetRow(
                                title = preset.name,
                                subtitle = stringResource(preset.family.labelRes()),
                                selected = preset.id == indicator.presetId,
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
                            editor = PresetSheetEditor(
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
private fun IndicatorPresetRow(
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

@Composable
private fun GestureButton.displayTitle(): String = name.ifBlank { stringResource(FloatBallR.string.button_alert_default_button_name) }

private fun newIndicatorPresetId(): String = "indicator_${UUID.randomUUID()}"

private val ButtonIntensityRange =
    AlertLimits.IntensityMin..AlertLimits.IntensityMax
private val ButtonSpeedRange =
    AlertLimits.SpeedMin..AlertLimits.SpeedMax
