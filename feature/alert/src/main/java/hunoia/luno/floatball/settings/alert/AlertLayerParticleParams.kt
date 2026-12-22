package hunoia.luno.floatball.settings.alert

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.alert.AlertLayer
import hunoia.luno.config.model.alert.AlertParticleShape
import hunoia.luno.config.model.alert.ParticleArea
import hunoia.luno.config.model.alert.ParticleCluster
import hunoia.luno.config.model.alert.ParticleDirection
import hunoia.luno.config.model.alert.ParticleEmission
import hunoia.luno.config.model.alert.ParticleHaloStyle
import hunoia.luno.config.model.alert.ParticleLook
import hunoia.luno.config.model.alert.ParticleMotionMode
import hunoia.luno.config.model.alert.ParticleParams
import hunoia.luno.config.model.alert.ParticlePath
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.LunoSwitchRow
import hunoia.luno.ui.component.row.group
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt
import hunoia.luno.floatball.R as FloatBallR

@Composable
internal fun ParticleParamsBlock(
    layer: AlertLayer,
    onUpdate: (AlertLayer) -> Unit,
) {
    val params = layer.particle ?: return
    fun set(transform: (ParticleParams) -> ParticleParams) = onUpdate(layer.copy(particle = transform(params)))

    group(
        title = stringResource(FloatBallR.string.float_ball_layer_quick_shapes),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_quick_shapes_hint),
    ) {
        item { shape ->
            ParticleQuickShapeRow(shape = shape) { picked, timing ->
                onUpdate(
                    layer.copy(
                        particle = picked,
                        timing = layer.timing.copy(
                            baseMillis = timing.baseMillis ?: layer.timing.baseMillis,
                            cycles = timing.cycles ?: layer.timing.cycles,
                        ),
                    ),
                )
            }
        }
    }
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_emitter),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_group_emitter_hint),
    ) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_area),
                options = ParticleArea.entries,
                selected = params.emitter.area,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { area ->
                    set { it.copy(emitter = it.emitter.copy(area = area)) }
                },
            )
        }
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_emission),
                options = ParticleEmission.entries,
                selected = params.emitter.emission,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { emission ->
                    set { it.copy(emitter = it.emitter.copy(emission = emission)) }
                },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_count),
                value = params.emitter.count,
                range = 1..200,
                shape = shape,
                onCommit = { value -> set { it.copy(emitter = it.emitter.copy(count = value)) } },
            )
        }
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_direction_mode),
                options = ParticleDirection.entries,
                selected = params.emitter.direction,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { mode ->
                    set { it.copy(emitter = it.emitter.copy(direction = mode)) }
                },
            )
        }
        if (params.emitter.direction == ParticleDirection.Fixed) {
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_direction),
                    value = params.emitter.directionDeg,
                    range = 0f..360f,
                    decimals = 0,
                    shape = shape,
                    display = { value ->
                        stringResource(
                            FloatBallR.string.format_layer_direction_deg,
                            value.roundToInt(),
                            directionArrow(value),
                        )
                    },
                    onCommit = { value ->
                        set { it.copy(emitter = it.emitter.copy(directionDeg = value)) }
                    },
                )
            }
        }
        if (params.emitter.direction != ParticleDirection.Radial) {
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_spread),
                    value = params.emitter.spreadDeg,
                    range = 0f..360f,
                    decimals = 0,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(emitter = it.emitter.copy(spreadDeg = value)) }
                    },
                )
            }
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_speed),
                display = { value -> stringResource(FloatBallR.string.format_layer_speed, value) },
                value = params.emitter.speed,
                range = 0.05f..2.5f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(emitter = it.emitter.copy(speed = value)) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_speed_jitter),
                display = { percentDisplay(it) },
                value = params.emitter.speedJitter,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value ->
                    set { it.copy(emitter = it.emitter.copy(speedJitter = value)) }
                },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_delay_spread),
                display = { percentDisplay(it) },
                hints = stringResource(FloatBallR.string.float_ball_layer_hint_delay_spread_low) to
                    stringResource(FloatBallR.string.float_ball_layer_hint_delay_spread_high),
                value = params.emitter.delaySpread,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value ->
                    set { it.copy(emitter = it.emitter.copy(delaySpread = value)) }
                },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_life_share),
                display = { percentDisplay(it) },
                hints = stringResource(FloatBallR.string.float_ball_layer_hint_life_share_low) to
                    stringResource(FloatBallR.string.float_ball_layer_hint_life_share_high),
                value = params.emitter.lifeShare,
                range = 0.1f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value ->
                    set { it.copy(emitter = it.emitter.copy(lifeShare = value)) }
                },
            )
        }
    }
    // 锚点簇：关闭时整组参数不存在（不是「调了没用」的死值）。
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_cluster),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_cluster_hint),
    ) {
        item { shape ->
            LunoSwitchRow(
                title = stringResource(FloatBallR.string.float_ball_layer_cluster_on),
                checked = params.cluster != null,
                shape = shape,
                onCheckedChange = { checked ->
                    set {
                        it.copy(
                            cluster = if (checked) ParticleCluster() else null,
                        )
                    }
                },
            )
        }
        val cluster = params.cluster
        if (cluster != null) {
            item { shape ->
                LayerIntSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_anchor_count),
                    value = cluster.anchors,
                    range = 1..8,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(cluster = it.cluster?.copy(anchors = value)) }
                    },
                )
            }
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_launch_height),
                    display = { value ->
                        stringResource(
                            FloatBallR.string.format_layer_launch_height,
                            (value * 100).toInt(),
                        )
                    },
                    value = cluster.launchHeight,
                    range = 0f..0.9f,
                    decimals = 2,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(cluster = it.cluster?.copy(launchHeight = value)) }
                    },
                )
            }
            if (cluster.launchHeight > 0.001f) {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_launch_share),
                        display = { percentDisplay(it) },
                        value = cluster.launchShare,
                        range = 0.1f..0.9f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(cluster = it.cluster?.copy(launchShare = value)) }
                        },
                    )
                }
            }
        }
    }
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_motion),
        subtitle = stringResource(FloatBallR.string.float_ball_layer_group_motion_hint),
    ) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_motion_path),
                options = ParticleMotionMode.entries,
                selected = params.motion.mode,
                shape = shape,
                optionLabel = { mode -> stringResource(mode.labelRes()) },
                onSelect = { mode ->
                    set { it.copy(motion = it.motion.copy(mode = mode)) }
                },
            )
        }
        // 自转 / 翻面两种模式都生效，始终可见。
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_motion_spin),
                value = params.motion.spin,
                range = 0f..2f,
                decimals = 2,
                shape = shape,
                onCommit = { value ->
                    set { it.copy(motion = it.motion.copy(spin = value)) }
                },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_motion_tilt),
                value = params.motion.tilt,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value ->
                    set { it.copy(motion = it.motion.copy(tilt = value)) }
                },
            )
        }
        when (params.motion.mode) {
            ParticleMotionMode.Free -> {
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_gravity),
                        value = params.motion.free.gravity,
                        range = -3f..3f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(gravity = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_drag),
                        hints = stringResource(FloatBallR.string.float_ball_layer_hint_motion_drag_low) to
                            stringResource(FloatBallR.string.float_ball_layer_hint_motion_drag_high),
                        value = params.motion.free.drag,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(drag = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_wind),
                        value = params.motion.free.wind,
                        range = -1f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(wind = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_turbulence),
                        value = params.motion.free.turbulence,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(turbulence = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_brownian),
                        value = params.motion.free.brownian,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(brownian = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_orbit),
                        value = params.motion.free.orbit,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(orbit = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_spiral),
                        value = params.motion.free.spiral,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(spiral = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_sway),
                        value = params.motion.free.sway,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(sway = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_sway_cycles),
                        display = { stringResource(FloatBallR.string.format_layer_sway_cycles, it) },
                        value = params.motion.free.swayCycles,
                        range = 0.5f..4f,
                        decimals = 1,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(swayCycles = value),
                                    ),
                                )
                            }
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
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(attract = value),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_motion_bounce),
                        value = params.motion.free.bounce,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        free = it.motion.free.copy(bounce = value),
                                    ),
                                )
                            }
                        },
                    )
                }
            }

            ParticleMotionMode.Path -> {
                item { shape ->
                    LayerDropdownRow(
                        title = stringResource(FloatBallR.string.float_ball_layer_path_form),
                        options = ParticlePath.entries,
                        selected = params.motion.path.shape,
                        shape = shape,
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = { path ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        path = it.motion.path.copy(shape = path),
                                    ),
                                )
                            }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(FloatBallR.string.float_ball_layer_path_travel),
                        value = params.motion.path.travelScale,
                        range = 0.2f..2.5f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set {
                                it.copy(
                                    motion = it.motion.copy(
                                        path = it.motion.path.copy(travelScale = value),
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
    group(
        title = stringResource(FloatBallR.string.float_ball_layer_group_look),
    ) {
        item { rowShape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_shape),
                options = AlertParticleShape.entries,
                selected = params.look.shape,
                shape = rowShape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { shape ->
                    set { it.copy(look = it.look.copy(shape = shape)) }
                },
            )
        }
        if (params.look.shape == AlertParticleShape.CustomImage) {
            item { shape ->
                ParticleImageRow(
                    look = params.look,
                    onLook = { look -> set { it.copy(look = look) } },
                    shape = shape,
                )
            }
        }
        if (params.look.shape == AlertParticleShape.Emoji ||
            params.look.shape == AlertParticleShape.Text
        ) {
            item { shape ->
                var text by remember(params.look.shape) {
                    mutableStateOf(params.look.text)
                }
                LunoInputRow(
                    label = stringResource(FloatBallR.string.float_ball_layer_text),
                    value = text,
                    placeholder = stringResource(FloatBallR.string.float_ball_layer_text_hint),
                    shape = shape,
                    onValueChange = {
                        text = it.take(16)
                        set { current ->
                            current.copy(look = current.look.copy(text = text))
                        }
                    },
                )
            }
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_size),
                value = params.look.sizeDp,
                range = 1f..24f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(look = it.look.copy(sizeDp = value)) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_size_jitter),
                display = { percentDisplay(it) },
                value = params.look.sizeJitter,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(look = it.look.copy(sizeJitter = value)) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_alpha),
                display = { percentDisplay(it) },
                value = params.look.alpha,
                range = 0.05f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(look = it.look.copy(alpha = value)) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_alpha_jitter),
                display = { percentDisplay(it) },
                value = params.look.alphaJitter,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(look = it.look.copy(alphaJitter = value)) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_size_shrink),
                display = { percentDisplay(it) },
                value = params.look.sizeShrink,
                range = 0f..0.9f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(look = it.look.copy(sizeShrink = value)) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_fade_exp),
                hints = stringResource(FloatBallR.string.float_ball_layer_hint_fade_exp_low) to
                    stringResource(FloatBallR.string.float_ball_layer_hint_fade_exp_high),
                value = params.look.fadeExp,
                range = 0.5f..4f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(look = it.look.copy(fadeExp = value)) } },
            )
        }
        item { shape ->
            LunoSwitchRow(
                title = stringResource(FloatBallR.string.float_ball_layer_color_per_wave),
                checked = params.look.colorPerWave,
                shape = shape,
                onCheckedChange = { checked ->
                    set { it.copy(look = it.look.copy(colorPerWave = checked)) }
                },
            )
        }
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_layer_halo),
                options = ParticleHaloStyle.entries,
                selected = params.look.haloStyle,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { style ->
                    set { it.copy(look = it.look.copy(haloStyle = style)) }
                },
            )
        }
        if (params.look.haloStyle != ParticleHaloStyle.Off) {
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_halo_alpha),
                    display = { percentDisplay(it) },
                    value = params.look.haloAlpha,
                    range = 0f..1f,
                    decimals = 2,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(look = it.look.copy(haloAlpha = value)) }
                    },
                )
            }
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_halo_scale),
                    value = params.look.haloScale,
                    range = 1f..4f,
                    decimals = 2,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(look = it.look.copy(haloScale = value)) }
                    },
                )
            }
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(FloatBallR.string.float_ball_layer_trail_length),
                value = params.look.trailDp,
                range = 0f..64f,
                decimals = 0,
                shape = shape,
                onCommit = { value ->
                    set { it.copy(look = it.look.copy(trailDp = value)) }
                },
            )
        }
        if (params.look.trailDp > 0.5f) {
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_trail_alpha),
                    display = { percentDisplay(it) },
                    value = params.look.trailAlpha,
                    range = 0f..1f,
                    decimals = 2,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(look = it.look.copy(trailAlpha = value)) }
                    },
                )
            }
        }
        item { shape ->
            LunoSwitchRow(
                title = stringResource(FloatBallR.string.float_ball_layer_blink),
                checked = params.look.blink,
                shape = shape,
                onCheckedChange = { checked ->
                    set { it.copy(look = it.look.copy(blink = checked)) }
                },
            )
        }
        if (params.look.blink) {
            item { shape ->
                LayerFloatSlider(
                    label = stringResource(FloatBallR.string.float_ball_layer_blink_cycles),
                    display = { stringResource(FloatBallR.string.format_layer_sway_cycles, it) },
                    value = params.look.blinkCycles,
                    range = 0.5f..6f,
                    decimals = 1,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(look = it.look.copy(blinkCycles = value)) }
                    },
                )
            }
        }
    }
}

/** 自定义图片：选择后拷贝到 `filesDir/floatball_particle_shape`，只存文件名。 */
@Composable
private fun ParticleImageRow(
    look: ParticleLook,
    onLook: (ParticleLook) -> Unit,
    shape: androidx.compose.ui.graphics.Shape,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) {
            picking = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val name = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.filesDir, ParticleLook.ImageDirName).apply { mkdirs() }
                    val target = File(dir, "img_${UUID.randomUUID()}.png")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("no stream")
                    target.name
                }.getOrNull()
            }
            picking = false
            if (name != null) onLook(look.copy(customImage = name))
        }
    }
    LunoSettingsRow(
        title = stringResource(FloatBallR.string.float_ball_layer_pick_image),
        subtitle = look.customImage.ifBlank {
            stringResource(FloatBallR.string.float_ball_layer_pick_image_hint)
        },
        shape = shape,
        enabled = !picking,
        onClick = {
            picking = true
            picker.launch("image/*")
        },
    )
    if (look.customImage.isNotBlank()) {
        LunoSettingsRow(
            title = stringResource(FloatBallR.string.float_ball_layer_remove_image),
            shape = shape,
            onClick = { onLook(look.copy(customImage = "")) },
        )
    }
}
