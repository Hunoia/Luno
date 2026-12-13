package hunoia.luno.floatball.settings.alert

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.alert.AlertLayer
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPlaybackPolicy
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoExpandChevron
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.LunoSwitchRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.SegmentedGap
import kotlinx.coroutines.launch
import hunoia.luno.floatball.R as FloatBallR

/**
 * 预设编辑器：名称 + 组合调色板 + 层（可展开行）。
 *
 * 展开层只做结构（启用 / 编辑参数）；上移下移、复制、删除这一层在层编辑页顶栏，
 * 删除预设在本页顶栏。改动即时落盘；试播是右下 FAB（整份）。
 */
@Composable
fun AlertPresetEditorScreen(
    presetId: String,
    onBack: () -> Unit,
    onEditLayer: (layerId: String) -> Unit,
    onAddLayer: () -> Unit,
    onGone: () -> Unit,
    onInspectPalette: (String) -> Unit = {},
) {
    val editor = rememberAlertEditor()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val facades = LocalFacades.current
    var leaving by remember { mutableStateOf(false) }
    val menuState = rememberLunoMenuState()
    var confirmDelete by remember { mutableStateOf(false) }
    var expandedLayerId by remember { mutableStateOf<String?>(null) }
    var nameDraft by remember(presetId) {
        mutableStateOf(editor.library.presetById(presetId)?.name.orEmpty())
    }

    val current = editor.library.presetById(presetId)
    LaunchedEffect(presetId, current, leaving) {
        if (current == null && !leaving) onGone()
    }
    if (current == null) return

    fun update(transform: (AlertPreset) -> AlertPreset) {
        scope.launch {
            editor.commitLibrary { lib ->
                lib.copy(
                    presets = lib.presets.map {
                        if (it.id == current.id) transform(it) else it
                    },
                )
            }
        }
    }

    fun commitNameThen(next: () -> Unit) {
        val trimmed = nameDraft.trim()
        if (trimmed.isEmpty() || trimmed == current.name) {
            next()
            return
        }
        scope.launch {
            editor.commitLibrary { lib ->
                lib.copy(
                    presets = lib.presets.map {
                        if (it.id == current.id) it.copy(name = trimmed) else it
                    },
                )
            }
            next()
        }
    }

    fun leave() {
        if (leaving) return
        val trimmed = nameDraft.trim()
        leaving = true
        if (trimmed.isEmpty() || trimmed == current.name) {
            onBack()
            return
        }
        scope.launch {
            editor.commitLibrary { lib ->
                lib.copy(
                    presets = lib.presets.map {
                        if (it.id == current.id) it.copy(name = trimmed) else it
                    },
                )
            }
            onBack()
        }
    }

    fun toggleLayer(layer: AlertLayer, enabled: Boolean) {
        if (enabled) {
            val blocked = current.addBlockedBy(layer.family, addingStored = false)
            if (blocked != null) {
                showToast(
                    resources.getString(
                        FloatBallR.string.float_ball_preset_toggle_blocked,
                        resources.getString(blocked.reasonRes()),
                    ),
                )
                return
            }
        }
        update { it.withReplacedLayer(layer.copy(enabled = enabled)) }
    }

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_preset_editor_title),
        onBack = { leave() },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = {
                        if (current.isPlayable()) {
                            facades.system.previewFloatBallAlertPreset(context, current)
                        } else {
                            showToast(resources.getString(FloatBallR.string.float_ball_preset_empty_preview))
                        }
                    },
                    icon = LunoIcons.PlayArrow,
                    contentDescription = stringResource(FloatBallR.string.float_ball_preset_preview),
                )
            }
        },
        actions = {
            LunoMenuButton(state = menuState) {
                Icon(
                    imageVector = LunoIcons.MoreVert.vector,
                    contentDescription = stringResource(FloatBallR.string.float_ball_alert_more),
                )
            }
            LunoDropdownMenu(state = menuState) {
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_preset_delete),
                    leadingIcon = { Icon(LunoIcons.Delete.vector, contentDescription = null) },
                    isError = true,
                    onClick = {
                        confirmDelete = true
                    },
                )
            }
        },
        dialogs = {
            if (confirmDelete) {
                ConfirmDialog(
                    title = stringResource(FloatBallR.string.float_ball_preset_delete_confirm_title),
                    text = stringResource(
                        FloatBallR.string.float_ball_preset_delete_confirm_text,
                        current.displayNameString(context),
                    ),
                    destructive = true,
                    onDismissRequest = { confirmDelete = false },
                    onConfirm = {
                        confirmDelete = false
                        leaving = true
                        scope.launch {
                            editor.commitLibrary { lib ->
                                lib.copy(presets = lib.presets.filterNot { it.id == current.id })
                            }
                            if (editor.alert.presetId == current.id) {
                                editor.commitAlert { it.copy(presetId = null) }
                            }
                            // 动作 / 触钮绑定一并清掉：删了预设还留悬空引用只会静默不播。
                            val ball = TuneConfig.latestAction().floatBall
                            val referenced = current.id in ball.actionAlert.bindings.values ||
                                current.id in ball.buttonAlert.bindings.values
                            if (referenced) {
                                TuneConfig.updateAction { config ->
                                    val floatBall = config.floatBall
                                    config.copy(
                                        floatBall = floatBall.copy(
                                            actionAlert = floatBall.actionAlert
                                                .withoutPreset(current.id),
                                            buttonAlert = floatBall.buttonAlert
                                                .withoutPreset(current.id),
                                        ),
                                    )
                                }
                                TuneConfig.syncActionSnapshot()
                            }
                            onBack()
                        }
                    },
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "name") {
                    group {
                        inputRow(
                            label = stringResource(FloatBallR.string.float_ball_preset_name),
                            value = nameDraft,
                            onValueChange = { nameDraft = it.take(24) },
                            placeholder = stringResource(
                                FloatBallR.string.float_ball_preset_default_name,
                            ),
                        )
                    }
                }
                item(key = "palette") {
                    group(
                        subtitle = stringResource(FloatBallR.string.float_ball_preset_palette_hint),
                    ) {
                        item { shape ->
                            AlertPaletteRow(
                                title = stringResource(FloatBallR.string.float_ball_preset_palette),
                                library = editor.library,
                                selectedId = current.paletteId,
                                followLabel = stringResource(
                                    FloatBallR.string.float_ball_preset_palette_follow,
                                ),
                                shape = shape,
                                onSelect = { id -> update { it.copy(paletteId = id) } },
                                onInspect = onInspectPalette,
                            )
                        }
                    }
                }
                item(key = "policy") {
                    group(
                        subtitle = stringResource(FloatBallR.string.float_ball_preset_policy_hint),
                    ) {
                        item { shape ->
                            LayerDropdownRow(
                                title = stringResource(FloatBallR.string.float_ball_preset_policy),
                                options = AlertPlaybackPolicy.entries,
                                selected = current.playbackPolicy,
                                shape = shape,
                                optionLabel = { stringResource(it.labelRes()) },
                                onSelect = { policy ->
                                    update { it.copy(playbackPolicy = policy) }
                                },
                            )
                        }
                    }
                }
                item(key = "layers") {
                    group(
                        title = stringResource(FloatBallR.string.float_ball_preset_layers_title),
                        subtitle = stringResource(
                            FloatBallR.string.float_ball_preset_layers_hint,
                            current.enabledLayerCount,
                            MaxEnabledLayers,
                        ),
                        badgeText = "${current.enabledLayerCount} / $MaxEnabledLayers",
                    ) {
                        item { _ ->
                            Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
                                if (current.layers.isEmpty()) {
                                    LunoSettingsRow(
                                        title = stringResource(FloatBallR.string.float_ball_preset_no_layer),
                                        subtitle = stringResource(FloatBallR.string.float_ball_preset_no_layer_hint),
                                        shape = LargeShape,
                                    )
                                }
                                current.layers.forEachIndexed { index, layer ->
                                    val expanded = expandedLayerId == layer.id
                                    LunoSettingsRow(
                                        title = "#${index + 1}  ${layer.displayName()}",
                                        subtitle = buildString {
                                            append(resources.getString(layer.family.labelRes()))
                                            if (!layer.enabled) {
                                                append("  ")
                                                append(resources.getString(FloatBallR.string.float_ball_preset_layer_off))
                                            }
                                        },
                                        shape = LargeShape,
                                        trailing = {
                                            LunoExpandChevron(expanded = expanded)
                                        },
                                        onClick = {
                                            expandedLayerId = if (expanded) null else layer.id
                                        },
                                    )
                                    AnimatedVisibility(visible = expanded) {
                                        Column(verticalArrangement = Arrangement.spacedBy(SegmentedGap)) {
                                            LunoSwitchRow(
                                                title = stringResource(FloatBallR.string.float_ball_layer_enabled),
                                                subtitle = stringResource(
                                                    FloatBallR.string.float_ball_layer_enabled_subtitle,
                                                ),
                                                checked = layer.enabled,
                                                shape = LargeShape,
                                                onCheckedChange = { checked ->
                                                    toggleLayer(layer, checked)
                                                },
                                            )
                                            LunoSettingsRow(
                                                title = stringResource(FloatBallR.string.float_ball_layer_edit_params),
                                                subtitle = stringResource(
                                                    FloatBallR.string.float_ball_layer_edit_params_hint,
                                                ),
                                                shape = LargeShape,
                                                onClick = {
                                                    commitNameThen { onEditLayer(layer.id) }
                                                },
                                            )
                                        }
                                    }
                                }
                                val full = current.layers.size >= AlertLimits.MaxStoredLayers
                                LunoSettingsRow(
                                    title = stringResource(FloatBallR.string.float_ball_preset_add_layer),
                                    subtitle = if (full) {
                                        stringResource(FloatBallR.string.float_ball_preset_add_full)
                                    } else {
                                        stringResource(FloatBallR.string.float_ball_preset_add_layer_hint)
                                    },
                                    icon = LunoIcons.Add,
                                    shape = LargeShape,
                                    enabled = !full,
                                    onClick = {
                                        if (!full) commitNameThen { onAddLayer() }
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
