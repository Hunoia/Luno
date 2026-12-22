package hunoia.luno.floatball.settings.alert

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import hunoia.luno.config.model.alert.AlertFamily
import hunoia.luno.config.model.alert.AlertLayer
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertParticleShape
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.AlertRenderBackend
import hunoia.luno.config.model.alert.BandPath
import hunoia.luno.config.model.alert.CapsuleParams
import hunoia.luno.config.model.alert.CapsuleShape
import hunoia.luno.config.model.alert.EdgeParams
import hunoia.luno.config.model.alert.EdgeShape
import hunoia.luno.config.model.alert.ParticleMotionMode
import hunoia.luno.config.model.alert.RevealDirection
import hunoia.luno.config.model.alert.RevealPattern
import hunoia.luno.config.model.alert.RingParams
import hunoia.luno.config.model.alert.RingStyle
import hunoia.luno.config.model.alert.WashParams
import hunoia.luno.config.model.alert.WashShape
import hunoia.luno.facade.LocalFacades
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.row.LunoSwitchRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import hunoia.luno.floatball.R as FloatBallR

/**
 * 单层编辑器：外观 / 运动 / 时序 / 高级，**全部字段都暴露**。
 *
 * 改动立即落盘；「试播这一层」走服务侧同一条渲染路径，不写配置。
 * 结构操作（上移 / 下移 / 复制 / 删除）也在这里，顺序 = 绘制顺序。
 */
/**
 * 单层编辑器：基础 / 时序 / 形态参数 / 高级，**全部字段可及**。
 *
 * v5.1 起所有分组固定全展开（不可收起），从上到下就是基础 / 参数 / 时序 / 高级；参数改动立即落盘。
 * 试播走右下 FAB（只播这一层）；上移 / 下移 / 复制 / 删除在本页顶栏。
 */
@Composable
fun AlertLayerEditorScreen(
    presetId: String,
    layerId: String,
    onBack: () -> Unit,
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
    var nameDraft by remember(layerId) { mutableStateOf("") }
    val currentPreset = editor.library.presetById(presetId)
    val layer = currentPreset?.layers?.firstOrNull { it.id == layerId }

    LaunchedEffect(presetId, layerId, currentPreset, leaving) {
        if ((currentPreset == null || layer == null) && !leaving) onGone()
    }
    if (currentPreset == null || layer == null) return
    LaunchedEffect(layer.id) { nameDraft = layer.name }

    fun updatePreset(transform: (AlertPreset) -> AlertPreset) {
        scope.launch {
            editor.commitLibrary { lib ->
                lib.copy(
                    presets = lib.presets.map {
                        if (it.id == currentPreset.id) transform(it) else it
                    },
                )
            }
        }
    }

    fun update(transform: (AlertLayer) -> AlertLayer) {
        updatePreset { it.withReplacedLayer(transform(layer)) }
    }

    val pushLayer: (AlertLayer) -> Unit = { updated -> update { updated } }

    fun leave() {
        if (leaving) return
        val trimmed = nameDraft.trim()
        leaving = true
        if (trimmed == layer.name) {
            onBack()
            return
        }
        scope.launch {
            editor.commitLibrary { lib ->
                lib.copy(
                    presets = lib.presets.map {
                        if (it.id == currentPreset.id) {
                            it.withReplacedLayer(layer.copy(name = trimmed))
                        } else {
                            it
                        }
                    },
                )
            }
            onBack()
        }
    }

    fun previewLayer() {
        facades.system.previewFloatBallAlertPreset(
            context,
            currentPreset.withReplacedLayer(layer),
            layer.id,
        )
    }

    val playable = layer.enabled

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_layer_title),
        onBack = { leave() },
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = {
                        if (playable) {
                            previewLayer()
                        } else {
                            showAlertSettingsToast(context, resources.getString(FloatBallR.string.float_ball_layer_preview_disabled))
                        }
                    },
                    icon = LunoIcons.PlayArrow,
                    contentDescription = stringResource(FloatBallR.string.float_ball_layer_preview),
                    contentColor = if (playable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
                    text = stringResource(FloatBallR.string.float_ball_layer_move_up),
                    leadingIcon = { Icon(LunoIcons.ArrowUpward.vector, contentDescription = null) },
                    enabled = currentPreset.layers.indexOfFirst { it.id == layer.id } > 0,
                    onClick = {
                        updatePreset { it.withMovedLayer(layer.id, -1) }
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_layer_move_down),
                    leadingIcon = { Icon(LunoIcons.ArrowDownward.vector, contentDescription = null) },
                    enabled = currentPreset.layers.indexOfFirst { it.id == layer.id } <
                        currentPreset.layers.lastIndex,
                    onClick = {
                        updatePreset { it.withMovedLayer(layer.id, 1) }
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_layer_duplicate),
                    leadingIcon = { Icon(LunoIcons.ContentCopy.vector, contentDescription = null) },
                    enabled = currentPreset.addBlockedBy(layer.family, addingStored = true) == null,
                    onClick = {
                        val blocked = currentPreset.addBlockedBy(layer.family, addingStored = true)
                        if (blocked != null) {
                            showAlertSettingsToast(
                                context,
                                resources.getString(
                                    FloatBallR.string.float_ball_preset_toggle_blocked,
                                    resources.getString(blocked.reasonRes()),
                                ),
                            )
                            return@LunoDropdownMenuItem
                        }
                        updatePreset { it.withAddedLayer(layer.duplicated()) }
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_layer_delete),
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
                    title = stringResource(FloatBallR.string.float_ball_layer_delete_confirm_title),
                    text = stringResource(FloatBallR.string.float_ball_layer_delete_confirm_text),
                    destructive = true,
                    onDismissRequest = { confirmDelete = false },
                    onConfirm = {
                        confirmDelete = false
                        leaving = true
                        scope.launch {
                            val next = currentPreset.withoutLayer(layer.id)
                            editor.commitLibrary { lib ->
                                lib.copy(
                                    presets = lib.presets.map {
                                        if (it.id == next.id) next else it
                                    },
                                )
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
                item(key = "base") {
                    group(
                        title = stringResource(FloatBallR.string.float_ball_layer_group_base),
                        subtitle = stringResource(FloatBallR.string.float_ball_layer_group_base_hint),
                    ) {
                        item { shape ->
                            LunoSwitchRow(
                                title = stringResource(FloatBallR.string.float_ball_layer_enabled),
                                subtitle = stringResource(FloatBallR.string.float_ball_layer_enabled_subtitle),
                                checked = layer.enabled,
                                shape = shape,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        val blocked = currentPreset.addBlockedBy(
                                            layer.family,
                                            addingStored = false,
                                        )
                                        if (blocked != null) {
                                            showAlertSettingsToast(
                                                context,
                                                resources.getString(
                                                    FloatBallR.string.float_ball_preset_toggle_blocked,
                                                    resources.getString(blocked.reasonRes()),
                                                ),
                                            )
                                            return@LunoSwitchRow
                                        }
                                    }
                                    update { it.copy(enabled = checked) }
                                },
                            )
                        }
                        item { shape ->
                            LunoInputRow(
                                label = stringResource(FloatBallR.string.float_ball_layer_name),
                                value = nameDraft,
                                onValueChange = { nameDraft = it.take(24) },
                                placeholder = stringResource(layer.family.labelRes()),
                                subtitle = stringResource(FloatBallR.string.float_ball_layer_name_hint),
                                shape = shape,
                            )
                        }
                        item { shape ->
                            AlertPaletteRow(
                                title = stringResource(FloatBallR.string.float_ball_layer_color),
                                library = editor.library,
                                selectedId = layer.color.paletteId,
                                followLabel = stringResource(FloatBallR.string.float_ball_layer_color_follow),
                                shape = shape,
                                onSelect = { id ->
                                    update { it.copy(color = layer.color.copy(paletteId = id)) }
                                },
                                onInspect = onInspectPalette,
                            )
                        }
                    }
                }
                item(key = "params") {
                    LayerParams(
                        layer = layer,
                        onUpdate = pushLayer,
                    )
                }
                item(key = "timing") {
                    group(
                        title = stringResource(FloatBallR.string.float_ball_layer_group_timing),
                    ) {
                        item { shape ->
                            LayerIntSlider(
                                label = stringResource(FloatBallR.string.float_ball_layer_base_millis),
                                value = layer.timing.baseMillis,
                                range = 200..4000,
                                suffix = stringResource(FloatBallR.string.unit_ms),
                                shape = shape,
                                onCommit = { value ->
                                    update { it.copy(timing = it.timing.copy(baseMillis = value)) }
                                },
                            )
                        }
                        item { shape ->
                            LayerIntSlider(
                                label = stringResource(FloatBallR.string.float_ball_layer_cycles),
                                value = layer.timing.cycles,
                                range = 1..10,
                                shape = shape,
                                onCommit = { value ->
                                    update { it.copy(timing = it.timing.copy(cycles = value)) }
                                },
                            )
                        }
                        item { shape ->
                            LayerIntSlider(
                                label = stringResource(FloatBallR.string.float_ball_layer_delay),
                                value = layer.timing.delayMillis,
                                range = 0..AlertLimits.MaxDelayMillis,
                                suffix = stringResource(FloatBallR.string.unit_ms),
                                shape = shape,
                                onCommit = { value ->
                                    update { it.copy(timing = it.timing.copy(delayMillis = value)) }
                                },
                            )
                        }
                        item { shape ->
                            LayerIntSlider(
                                label = stringResource(FloatBallR.string.float_ball_layer_layer_speed),
                                value = layer.timing.speedPercent,
                                range = 25..300,
                                suffix = stringResource(FloatBallR.string.unit_percent),
                                shape = shape,
                                onCommit = { value ->
                                    update {
                                        it.copy(timing = it.timing.copy(speedPercent = value))
                                    }
                                },
                            )
                        }
                    }
                }
                item(key = "advanced") {
                    LayerAdvancedParams(
                        layer = layer,
                        onUpdate = pushLayer,
                    )
                }
            }
        }
    }
}

/** 主参数区：按 kind 分派。 */
@Composable
private fun LayerParams(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    when (layer.family) {
        hunoia.luno.config.model.alert.AlertFamily.Edge -> EdgeParamsBlock(
            layer = layer,
            onUpdate = onUpdate,
        )

        hunoia.luno.config.model.alert.AlertFamily.Ring -> RingParamsBlock(
            layer = layer,
            onUpdate = onUpdate,
        )

        hunoia.luno.config.model.alert.AlertFamily.Capsule -> CapsuleParamsBlock(
            layer = layer,
            onUpdate = onUpdate,
        )

        hunoia.luno.config.model.alert.AlertFamily.Wash -> WashParamsBlock(
            layer = layer,
            onUpdate = onUpdate,
        )

        hunoia.luno.config.model.alert.AlertFamily.Particles -> ParticleParamsBlock(
            layer = layer,
            onUpdate = onUpdate,
        )

        hunoia.luno.config.model.alert.AlertFamily.Reveal -> RevealParamsBlock(
            layer = layer,
            onUpdate = onUpdate,
        )
    }
}

/** 高级区：冷门但真实存在的字段（混合模式 / 翻面 / 抖动 / 遮罩方向）。 */
@Composable
private fun LayerAdvancedParams(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_advanced_fields),
    ) {
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_opacity),
                display = { percentDisplay(it) },
                value = layer.opacity,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> onUpdate(layer.copy(opacity = value)) },
            )
        }
        when (layer.family) {
            hunoia.luno.config.model.alert.AlertFamily.Particles -> {
                val params = layer.particle ?: return@group
                item { shape ->
                    LunoSwitchRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_blend_add),
                        subtitle = stringResource(FloatBallR.string.float_ball_layer_blend_add_hint),
                        checked = params.look.blendAdd,
                        shape = shape,
                        onCheckedChange = { checked ->
                            onUpdate(
                                layer.withLook(params.look.copy(blendAdd = checked)),
                            )
                        },
                    )
                }
                if (params.look.shape == AlertParticleShape.CustomImage) {
                    item { shape ->
                        LunoSwitchRow(
                            title = stringResource(FloatBallR.string.float_ball_layer_tint_image),
                            subtitle = stringResource(FloatBallR.string.float_ball_layer_tint_image_hint),
                            checked = params.look.tintImage,
                            shape = shape,
                            onCheckedChange = { checked ->
                                onUpdate(
                                    layer.withLook(params.look.copy(tintImage = checked)),
                                )
                            },
                        )
                    }
                }
                // 路径模式接管位置：自由积分的吸引 / 反弹不再生效，不摆出来。
                if (params.motion.mode == ParticleMotionMode.Free) {
                    item { shape ->
                        LayerFloatSlider(
                            label = stringResource(FloatBallR.string.float_ball_layer_motion_bounce),
                            value = params.motion.free.bounce,
                            range = 0f..1f,
                            decimals = 2,
                            shape = shape,
                            onCommit = { value ->
                                onUpdate(
                                    layer.withMotion(
                                        params.motion.copy(
                                            free = params.motion.free.copy(bounce = value),
                                        ),
                                    ),
                                )
                            },
                        )
                    }
                    item { shape ->
                        LayerFloatSlider(
                            label = stringResource(FloatBallR.string.float_ball_layer_motion_attract),
                            value = params.motion.free.attract,
                            range = 0f..1f,
                            decimals = 2,
                            shape = shape,
                            onCommit = { value ->
                                onUpdate(
                                    layer.withMotion(
                                        params.motion.copy(
                                            free = params.motion.free.copy(attract = value),
                                        ),
                                    ),
                                )
                            },
                        )
                    }
                }
            }

            hunoia.luno.config.model.alert.AlertFamily.Edge,
            hunoia.luno.config.model.alert.AlertFamily.Ring,
            hunoia.luno.config.model.alert.AlertFamily.Capsule,
            hunoia.luno.config.model.alert.AlertFamily.Wash,
            -> Unit

            hunoia.luno.config.model.alert.AlertFamily.Reveal -> {
                val params = layer.reveal ?: return@group
                item { shape ->
                    LayerDropdownRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_reveal_direction),
                        options = RevealDirection.entries,
                        selected = params.maskDirection,
                        shape = shape,
                        optionLabel = { direction ->
                            when (direction) {
                                RevealDirection.LeftToRight ->
                                    stringResource(FloatBallR.string.float_ball_layer_direction_ltr)

                                RevealDirection.RightToLeft ->
                                    stringResource(FloatBallR.string.float_ball_layer_direction_rtl)

                                RevealDirection.TopToBottom ->
                                    stringResource(FloatBallR.string.float_ball_layer_direction_ttb)

                                RevealDirection.BottomToTop ->
                                    stringResource(FloatBallR.string.float_ball_layer_direction_btt)
                            }
                        },
                        onSelect = { direction ->
                            onUpdate(layer.withReveal(params.copy(maskDirection = direction)))
                        },
                    )
                }
            }
        }
    }
}

/** 族级 + 形态级两层：族参数所有形态共用，形态参数只渲染当前那一份。 */
@Composable
private fun EdgeParamsBlock(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    val params = layer.edge ?: return
    fun set(transform: (EdgeParams) -> EdgeParams) = onUpdate(layer.copy(edge = transform(params)))

    group(title = stringResource(FloatBallR.string.float_ball_layer_group_family)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_form),
                options = EdgeShape.entries,
                selected = params.shape,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { value -> set { it.copy(shape = value) } },
            )
        }
        // 雷电是纯 CPU 折线，没有着色器路径：后端旋钮对它无意义，不摆出来。
        if (params.shape != EdgeShape.Lightning) {
            item { shape ->
                LayerDropdownRow(
                    title = stringResource(FloatBallR.string.float_ball_layer_backend),
                    options = AlertRenderBackend.entries,
                    selected = params.backend,
                    shape = shape,
                    optionLabel = { stringResource(it.labelRes()) },
                    onSelect = { backend -> set { it.copy(backend = backend) } },
                )
            }
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_corner_radius),
                value = params.cornerRadiusDp.toFloat(),
                range = 0f..96f,
                decimals = 0,
                shape = shape,
                onCommit = { value -> set { it.copy(cornerRadiusDp = value.roundToInt()) } },
            )
        }
    }

    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_form_params),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_group_form_hint),
    ) {
        when (params.shape) {
            EdgeShape.Breathing -> {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_depth),
                        display = { dpDisplay(it) },
                        value = params.breathing.depthDp,
                        range = 2f..64f,
                        decimals = 1,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(breathing = it.breathing.copy(depthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_hardness),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_hardness_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_hardness_high),
                        value = params.breathing.hardness,
                        range = 1f..4f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(breathing = it.breathing.copy(hardness = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_breath_amount),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_breath_amount_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_breath_amount_high),
                        value = params.breathing.breathAmount,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(breathing = it.breathing.copy(breathAmount = value)) }
                        },
                    )
                }
            }

            EdgeShape.Sweep -> {
                item { shape ->
                    LayerDropdownRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_path),
                        options = BandPath.entries,
                        selected = params.sweep.path,
                        shape = shape,
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = { path ->
                            set { it.copy(sweep = it.sweep.copy(path = path)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_travel),
                        display = { percentDisplay(it) },
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_travel_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_travel_high),
                        value = params.sweep.travel,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(travel = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_head_width),
                        display = { dpDisplay(it) },
                        value = params.sweep.headWidthDp,
                        range = 2f..48f,
                        decimals = 1,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(headWidthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_depth),
                        display = { dpDisplay(it) },
                        value = params.sweep.depthDp,
                        range = 2f..64f,
                        decimals = 1,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(depthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_hardness),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_hardness_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_hardness_high),
                        value = params.sweep.hardness,
                        range = 1f..4f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(hardness = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_tail_length),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_tail_length_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_tail_length_high),
                        value = params.sweep.tailPercent,
                        range = 0..60,
                        suffix = stringResource(FloatBallR.string.unit_percent),
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(tailPercent = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_tail_falloff),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_tail_falloff_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_tail_falloff_high),
                        value = params.sweep.tailFalloff,
                        range = 0.5f..4f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(tailFalloff = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_tail_alpha),
                        display = { percentDisplay(it) },
                        value = params.sweep.tailAlpha,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(tailAlpha = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_head_boost),
                        display = { percentDisplay(it) },
                        value = params.sweep.headBoost,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(headBoost = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_noise),
                        value = params.sweep.noise,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(noise = value)) }
                        },
                    )
                }
                item { shape ->
                    LunoSwitchRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_dual),
                        checked = params.sweep.dual,
                        shape = shape,
                        onCheckedChange = { checked ->
                            set { it.copy(sweep = it.sweep.copy(dual = checked)) }
                        },
                    )
                }
                item { shape ->
                    LunoSwitchRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_reverse),
                        checked = params.sweep.reverse,
                        shape = shape,
                        onCheckedChange = { checked ->
                            set { it.copy(sweep = it.sweep.copy(reverse = checked)) }
                        },
                    )
                }
            }

            EdgeShape.Wave -> {
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_crests),
                        value = params.wave.crests,
                        range = 2..6,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(wave = it.wave.copy(crests = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_wave_width),
                        display = { dpDisplay(it) },
                        value = params.wave.waveWidthDp,
                        range = 2f..64f,
                        decimals = 1,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(wave = it.wave.copy(waveWidthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_travel),
                        display = { percentDisplay(it) },
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_travel_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_travel_high),
                        value = params.wave.travel,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(wave = it.wave.copy(travel = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_depth),
                        display = { dpDisplay(it) },
                        value = params.wave.depthDp,
                        range = 2f..64f,
                        decimals = 1,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(wave = it.wave.copy(depthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_hardness),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_hardness_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_hardness_high),
                        value = params.wave.hardness,
                        range = 1f..4f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(wave = it.wave.copy(hardness = value)) }
                        },
                    )
                }
            }

            EdgeShape.Lightning -> {
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_bolt_flashes),
                        value = params.lightning.flashes,
                        range = 1..8,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(lightning = it.lightning.copy(flashes = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_bolts),
                        value = params.lightning.bolts,
                        range = 1..8,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(lightning = it.lightning.copy(bolts = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_bolt_window),
                        display = { percentDisplay(it) },
                        value = params.lightning.window,
                        range = 0.05f..0.9f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(lightning = it.lightning.copy(window = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_stroke),
                        display = { dpDisplay(it) },
                        value = params.lightning.widthDp,
                        range = 0.5f..6f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(lightning = it.lightning.copy(widthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_bolt_reach),
                        value = params.lightning.reachPercent,
                        range = 10..90,
                        suffix = stringResource(FloatBallR.string.unit_percent),
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(lightning = it.lightning.copy(reachPercent = value)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RingParamsBlock(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    val params = layer.ring ?: return
    fun set(transform: (RingParams) -> RingParams) = onUpdate(layer.copy(ring = transform(params)))

    group(title = stringResource(FloatBallR.string.float_ball_layer_group_family)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_form),
                options = RingStyle.entries,
                selected = params.style,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { style -> set { it.copy(style = style) } },
            )
        }
        item { shape ->
            LunoSwitchRow(
                title = stringResource(FloatBallR.string.float_ball_layer_center_at_anchor),
                checked = params.centerAtAnchor,
                shape = shape,
                onCheckedChange = { checked -> set { it.copy(centerAtAnchor = checked) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_stroke),
                display = { dpDisplay(it) },
                value = params.strokeWidthDp,
                range = 1f..12f,
                decimals = 1,
                shape = shape,
                onCommit = { value -> set { it.copy(strokeWidthDp = value) } },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_rings),
                value = params.ringsPerCycle,
                range = 1..4,
                shape = shape,
                onCommit = { value -> set { it.copy(ringsPerCycle = value) } },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_travel_percent),
                hints = stringResource(FloatBallR.string.float_ball_layer_hint_travel_percent_low) to
                    stringResource(FloatBallR.string.float_ball_layer_hint_travel_percent_high),
                value = params.travelPercent,
                range = 0..300,
                suffix = stringResource(FloatBallR.string.unit_percent),
                shape = shape,
                onCommit = { value -> set { it.copy(travelPercent = value) } },
            )
        }
    }
    // 三层描边没有额外参数：形态参数组只在有参数时出现，不留空组。
    if (params.style != RingStyle.ThreeStroke) {
        group(
            title = stringResource(FloatBallR.string.float_ball_layer_group_form_params),
            subtitle = stringResource(FloatBallR.string.float_ball_layer_group_form_hint),
        ) {
            item { shape ->
                val halo = if (params.style == RingStyle.Halo) {
                    params.halo.haloScale
                } else {
                    params.nested.haloScale
                }
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_halo_scale),
                    value = halo,
                    range = 0f..3f,
                    decimals = 2,
                    shape = shape,
                    onCommit = { value ->
                        set {
                            if (it.style == RingStyle.Halo) {
                                it.copy(halo = it.halo.copy(haloScale = value))
                            } else {
                                it.copy(nested = it.nested.copy(haloScale = value))
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun CapsuleParamsBlock(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    val params = layer.capsule ?: return
    fun set(transform: (CapsuleParams) -> CapsuleParams) = onUpdate(layer.copy(capsule = transform(params)))

    group(title = stringResource(FloatBallR.string.float_ball_layer_group_family)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_form),
                options = CapsuleShape.entries,
                selected = params.shape,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { value -> set { it.copy(shape = value) } },
            )
        }
    }
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_form_params),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_group_form_hint),
    ) {
        when (params.shape) {
            CapsuleShape.Sweep -> {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_stroke),
                        display = { dpDisplay(it) },
                        value = params.sweep.strokeWidthDp,
                        range = 0.5f..6f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(strokeWidthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LunoSwitchRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_capsule_fill),
                        checked = params.sweep.fill,
                        shape = shape,
                        onCheckedChange = { checked ->
                            set { it.copy(sweep = it.sweep.copy(fill = checked)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_heads),
                        value = params.sweep.heads,
                        range = 1..2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(heads = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_band),
                        value = params.sweep.bandPercent,
                        range = 5..90,
                        suffix = stringResource(FloatBallR.string.unit_percent),
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(bandPercent = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_travel),
                        display = { percentDisplay(it) },
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_travel_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_travel_high),
                        value = params.sweep.travel,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(travel = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_trail_scale),
                        display = { stringResource(FloatBallR.string.format_layer_trail_scale, it) },
                        value = params.sweep.trailScale,
                        range = 0f..4f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(trailScale = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_trail_alpha),
                        display = { percentDisplay(it) },
                        value = params.sweep.trailAlpha,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(sweep = it.sweep.copy(trailAlpha = value)) }
                        },
                    )
                }
                item { shape ->
                    LunoSwitchRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_reverse),
                        checked = params.sweep.reverse,
                        shape = shape,
                        onCheckedChange = { checked ->
                            set { it.copy(sweep = it.sweep.copy(reverse = checked)) }
                        },
                    )
                }
            }

            CapsuleShape.Pulse -> {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_stroke),
                        display = { dpDisplay(it) },
                        value = params.pulse.strokeWidthDp,
                        range = 0.5f..6f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(pulse = it.pulse.copy(strokeWidthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_glow_layers),
                        value = params.pulse.glowLayers,
                        range = 0..2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(pulse = it.pulse.copy(glowLayers = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_glow_scale),
                        value = params.pulse.glowScale,
                        range = 0f..2f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(pulse = it.pulse.copy(glowScale = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_breath_scale),
                        value = params.pulse.breatheScale,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(pulse = it.pulse.copy(breatheScale = value)) }
                        },
                    )
                }
            }

            CapsuleShape.Flip -> {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_stroke),
                        display = { dpDisplay(it) },
                        value = params.flip.strokeWidthDp,
                        range = 0.5f..6f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(flip = it.flip.copy(strokeWidthDp = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_flip_degrees),
                        value = params.flip.degrees,
                        range = 0..360,
                        suffix = stringResource(FloatBallR.string.unit_degree),
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(flip = it.flip.copy(degrees = value)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WashParamsBlock(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    val params = layer.wash ?: return
    fun set(transform: (WashParams) -> WashParams) = onUpdate(layer.copy(wash = transform(params)))

    group(title = stringResource(FloatBallR.string.float_ball_layer_group_family)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_form),
                options = WashShape.entries,
                selected = params.shape,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { value -> set { it.copy(shape = value) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_amplitude),
                value = params.amplitude,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(amplitude = value) } },
            )
        }
        item { shape ->
            LunoSwitchRow(
                title = stringResource(FloatBallR.string.float_ball_layer_breath),
                checked = params.breath,
                shape = shape,
                onCheckedChange = { checked -> set { it.copy(breath = checked) } },
            )
        }
    }
    if (params.shape != WashShape.Flat) {
        group(
            title = stringResource(FloatBallR.string.float_ball_layer_group_form_params),
            subtitle = stringResource(FloatBallR.string.float_ball_layer_group_form_hint),
        ) {
            if (params.shape == WashShape.Radial) {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_softness),
                        value = params.radial.softness,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(radial = it.radial.copy(softness = value)) }
                        },
                    )
                }
            } else {
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_zoom),
                        value = params.ring.zoomPercent,
                        range = 0..40,
                        suffix = stringResource(FloatBallR.string.unit_percent),
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(ring = it.ring.copy(zoomPercent = value)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RevealParamsBlock(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    val params = layer.reveal ?: return
    fun set(transform: (hunoia.luno.config.model.alert.RevealParams) -> hunoia.luno.config.model.alert.RevealParams) = onUpdate(layer.copy(reveal = transform(params)))
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_appearance),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_reveal_hint),
    ) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_pattern),
                options = RevealPattern.entries,
                selected = params.pattern,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { pattern -> set { it.copy(pattern = pattern) } },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_stagger),
                hints = stringResource(FloatBallR.string.float_ball_layer_hint_stagger_low) to
                    stringResource(FloatBallR.string.float_ball_layer_hint_stagger_high),
                value = params.staggerPercent,
                range = 0..90,
                suffix = stringResource(FloatBallR.string.unit_percent),
                shape = shape,
                onCommit = { value -> set { it.copy(staggerPercent = value) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_scale_from),
                value = params.scaleFrom,
                range = 0.2f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(scaleFrom = value) } },
            )
        }
    }
}
