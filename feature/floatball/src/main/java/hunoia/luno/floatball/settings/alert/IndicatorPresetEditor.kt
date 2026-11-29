package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.defaults.GestureSettingsDefaults
import hunoia.luno.config.model.CometIndicator
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.GlowIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import hunoia.luno.config.model.RippleIndicator
import hunoia.luno.config.model.WaveIndicator
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.toMarkColor

internal fun IndicatorPreset.withFamily(family: IndicatorFamily): IndicatorPreset = copy(
    family = family,
    fluid = if (family == IndicatorFamily.Fluid) fluid ?: FluidIndicator() else fluid,
    wave = if (family == IndicatorFamily.Wave) wave ?: WaveIndicator() else wave,
    glow = if (family == IndicatorFamily.Glow) glow ?: GlowIndicator() else glow,
    ripple = if (family == IndicatorFamily.Ripple) ripple ?: RippleIndicator() else ripple,
    comet = if (family == IndicatorFamily.Comet) comet ?: CometIndicator() else comet,
)

/** 快速配方：只写参数，不新增枚举、不落盘成预设。 */
internal enum class IndicatorRecipe(val family: IndicatorFamily, val labelRes: Int) {
    Pill(IndicatorFamily.Fluid, R.string.swipe_indicator_style_pill),
    Droplet(IndicatorFamily.Fluid, R.string.swipe_indicator_style_droplet),
    Jelly(IndicatorFamily.Fluid, R.string.swipe_indicator_style_jelly),
    Wave(IndicatorFamily.Wave, R.string.swipe_indicator_style_wave),
    Aurora(IndicatorFamily.Wave, R.string.swipe_indicator_style_aurora),
    Glow(IndicatorFamily.Glow, R.string.swipe_indicator_style_glow),
    Neon(IndicatorFamily.Glow, R.string.swipe_indicator_style_neon),
    Blade(IndicatorFamily.Glow, R.string.swipe_indicator_style_blade),
    Ripple(IndicatorFamily.Ripple, R.string.swipe_indicator_style_ripple),
    Comet(IndicatorFamily.Comet, R.string.swipe_indicator_style_comet),
    ;

    fun apply(preset: IndicatorPreset): IndicatorPreset {
        val base = preset.withFamily(family)
        return base.copy(
            fluid = when (this) {
                Pill -> FluidIndicator(tipPercent = 0f, cornerPercent = 0.55f, pulsePercent = 0f)
                Droplet -> FluidIndicator(tipPercent = 1f, shoulderPercent = 0.62f, pulsePercent = 0f)
                Jelly -> FluidIndicator(tipPercent = 0.4f, cornerPercent = 0.8f, pulsePercent = 0.08f)
                else -> base.fluid
            },
            wave = when (this) {
                Wave -> WaveIndicator(layers = 1, secondaryMix = 0f)
                Aurora -> WaveIndicator(layers = 3, secondaryMix = 0.8f, phaseSpread = 0.33f)
                else -> base.wave
            },
            glow = when (this) {
                Glow -> GlowIndicator(coreWidthPercent = 0f, strokeLayers = 0, taperPercent = 0f)

                Neon -> GlowIndicator(coreWidthPercent = 0.35f, strokeLayers = 2, secondaryMix = 0.5f)

                Blade -> GlowIndicator(
                    coreWidthPercent = 0.6f,
                    taperPercent = 0.8f,
                    haloRadiusPercent = 0.75f,
                    secondaryMix = 0.25f,
                )

                else -> base.glow
            },
            ripple = if (this == Ripple) RippleIndicator() else base.ripple,
            comet = if (this == Comet) CometIndicator() else base.comet,
        )
    }
}

@Composable
internal fun IndicatorStyleGroup(
    preset: IndicatorPreset,
    onUpdate: (IndicatorPreset) -> Unit,
) {
    val recipes = IndicatorRecipe.entries.filter { it.family == preset.family }
    var recipe by remember(preset.id, preset.family) { mutableStateOf(recipes.first()) }
    group(title = stringResource(R.string.swipe_indicator_style_group)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(R.string.button_alert_indicator_style),
                options = IndicatorFamily.entries,
                selected = preset.family,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { family -> onUpdate(preset.withFamily(family)) },
            )
        }
        item { shape ->
            LayerDropdownRow(
                title = stringResource(R.string.swipe_indicator_quick_recipe),
                options = recipes,
                selected = recipe,
                shape = shape,
                optionLabel = { stringResource(it.labelRes) },
                onSelect = { value ->
                    recipe = value
                    onUpdate(value.apply(preset))
                },
            )
        }
        when (preset.family) {
            IndicatorFamily.Fluid -> preset.fluid?.let { params ->
                float(0.1f, 1f, params.shoulderPercent, R.string.swipe_indicator_shoulder) {
                    onUpdate(preset.copy(fluid = params.copy(shoulderPercent = it)))
                }
                float(0f, 1f, params.tipPercent, R.string.swipe_indicator_tip) {
                    onUpdate(preset.copy(fluid = params.copy(tipPercent = it)))
                }
                float(0f, 1f, params.cornerPercent, R.string.swipe_indicator_corner) {
                    onUpdate(preset.copy(fluid = params.copy(cornerPercent = it)))
                }
                float(0.3f, 2f, params.spanPercent, R.string.swipe_indicator_span) {
                    onUpdate(preset.copy(fluid = params.copy(spanPercent = it)))
                }
                float(0.3f, 2f, params.bulgePercent, R.string.swipe_indicator_bulge) {
                    onUpdate(preset.copy(fluid = params.copy(bulgePercent = it)))
                }
                float(0f, 0.5f, params.pulsePercent, R.string.swipe_indicator_pulse) {
                    onUpdate(preset.copy(fluid = params.copy(pulsePercent = it)))
                }
                float(0f, 3f, params.pulseSpeed, R.string.swipe_indicator_pulse_speed) {
                    onUpdate(preset.copy(fluid = params.copy(pulseSpeed = it)))
                }
            }

            IndicatorFamily.Wave -> preset.wave?.let { params ->
                float(0f, 0.5f, params.amplitudePercent, R.string.swipe_indicator_amplitude) {
                    onUpdate(preset.copy(wave = params.copy(amplitudePercent = it)))
                }
                float(0.5f, 4f, params.wavelengthPercent, R.string.swipe_indicator_wavelength) {
                    onUpdate(preset.copy(wave = params.copy(wavelengthPercent = it)))
                }
                int(1, 4, params.layers, R.string.swipe_indicator_layers) {
                    onUpdate(preset.copy(wave = params.copy(layers = it)))
                }
                float(0f, 1f, params.phaseSpread, R.string.swipe_indicator_phase_spread) {
                    onUpdate(preset.copy(wave = params.copy(phaseSpread = it)))
                }
                float(0f, 1f, params.alphaFalloff, R.string.swipe_indicator_alpha_falloff) {
                    onUpdate(preset.copy(wave = params.copy(alphaFalloff = it)))
                }
                float(0f, 3f, params.flowSpeed, R.string.swipe_indicator_flow_speed) {
                    onUpdate(preset.copy(wave = params.copy(flowSpeed = it)))
                }
                float(0f, 1f, params.verticalDrift, R.string.swipe_indicator_drift) {
                    onUpdate(preset.copy(wave = params.copy(verticalDrift = it)))
                }
                float(0f, 1f, params.secondaryMix, R.string.swipe_indicator_secondary_mix) {
                    onUpdate(preset.copy(wave = params.copy(secondaryMix = it)))
                }
            }

            IndicatorFamily.Glow -> preset.glow?.let { params ->
                float(0.5f, 3f, params.haloRadiusPercent, R.string.swipe_indicator_halo_radius) {
                    onUpdate(preset.copy(glow = params.copy(haloRadiusPercent = it)))
                }
                float(0f, 1f, params.haloSoftness, R.string.swipe_indicator_halo_softness) {
                    onUpdate(preset.copy(glow = params.copy(haloSoftness = it)))
                }
                float(0f, 1f, params.coreWidthPercent, R.string.swipe_indicator_core_width) {
                    onUpdate(preset.copy(glow = params.copy(coreWidthPercent = it)))
                }
                float(0f, 1f, params.coreSharpness, R.string.swipe_indicator_core_sharpness) {
                    onUpdate(preset.copy(glow = params.copy(coreSharpness = it)))
                }
                int(0, 3, params.strokeLayers, R.string.swipe_indicator_stroke_layers) {
                    onUpdate(preset.copy(glow = params.copy(strokeLayers = it)))
                }
                float(0f, 1f, params.glowAlpha, R.string.swipe_indicator_glow_alpha) {
                    onUpdate(preset.copy(glow = params.copy(glowAlpha = it)))
                }
                float(0f, 1f, params.taperPercent, R.string.swipe_indicator_taper) {
                    onUpdate(preset.copy(glow = params.copy(taperPercent = it)))
                }
                float(0f, 1f, params.secondaryMix, R.string.swipe_indicator_secondary_mix) {
                    onUpdate(preset.copy(glow = params.copy(secondaryMix = it)))
                }
            }

            IndicatorFamily.Ripple -> preset.ripple?.let { params ->
                int(1, 5, params.ringCount, R.string.swipe_indicator_ring_count) {
                    onUpdate(preset.copy(ripple = params.copy(ringCount = it)))
                }
                float(0f, 3f, params.ringSpeed, R.string.swipe_indicator_ring_speed) {
                    onUpdate(preset.copy(ripple = params.copy(ringSpeed = it)))
                }
                float(0f, 0.3f, params.ringWidthPercent, R.string.swipe_indicator_ring_width) {
                    onUpdate(preset.copy(ripple = params.copy(ringWidthPercent = it)))
                }
                float(0.2f, 1f, params.ringSpacing, R.string.swipe_indicator_ring_spacing) {
                    onUpdate(preset.copy(ripple = params.copy(ringSpacing = it)))
                }
                float(0f, 1f, params.bodyAlpha, R.string.swipe_indicator_body_alpha) {
                    onUpdate(preset.copy(ripple = params.copy(bodyAlpha = it)))
                }
                switchRow(
                    title = stringResource(R.string.swipe_indicator_origin_at_down),
                    checked = params.originAtDown,
                    onCheckedChange = {
                        onUpdate(preset.copy(ripple = params.copy(originAtDown = it)))
                    },
                )
                float(0f, 1f, params.ringFade, R.string.swipe_indicator_ring_fade) {
                    onUpdate(preset.copy(ripple = params.copy(ringFade = it)))
                }
            }

            IndicatorFamily.Comet -> preset.comet?.let { params ->
                float(0.5f, 4f, params.tailPercent, R.string.swipe_indicator_tail) {
                    onUpdate(preset.copy(comet = params.copy(tailPercent = it)))
                }
                float(0.2f, 2f, params.headSizePercent, R.string.swipe_indicator_head_size) {
                    onUpdate(preset.copy(comet = params.copy(headSizePercent = it)))
                }
                float(0f, 1f, params.headSoftness, R.string.swipe_indicator_head_softness) {
                    onUpdate(preset.copy(comet = params.copy(headSoftness = it)))
                }
                float(0f, 1f, params.tailFade, R.string.swipe_indicator_tail_fade) {
                    onUpdate(preset.copy(comet = params.copy(tailFade = it)))
                }
                int(0, 30, params.sparkleCount, R.string.swipe_indicator_sparkle_count) {
                    onUpdate(preset.copy(comet = params.copy(sparkleCount = it)))
                }
                float(0f, 1f, params.sparkleLife, R.string.swipe_indicator_sparkle_life) {
                    onUpdate(preset.copy(comet = params.copy(sparkleLife = it)))
                }
                float(0f, 1f, params.sparkleSizePercent, R.string.swipe_indicator_sparkle_size) {
                    onUpdate(preset.copy(comet = params.copy(sparkleSizePercent = it)))
                }
                float(0f, 3f, params.flowSpeed, R.string.swipe_indicator_flow_speed) {
                    onUpdate(preset.copy(comet = params.copy(flowSpeed = it)))
                }
            }
        }
    }
}

@Composable
internal fun IndicatorAppearanceGroup(
    preset: IndicatorPreset,
    onUpdate: (IndicatorPreset) -> Unit,
    onPickColor: () -> Unit,
    onPickSecondaryColor: () -> Unit,
    onPickStrokeColor: () -> Unit,
) {
    group(title = stringResource(R.string.swipe_indicator_appearance_group)) {
        item { shape ->
            LayerIntSlider(
                label = stringResource(R.string.button_alert_indicator_size),
                value = preset.effectiveSizePercent,
                range = GestureSettingsDefaults.SwipeIndicatorSizeMinPercent..GestureSettingsDefaults.SwipeIndicatorSizeMaxPercent,
                suffix = "%",
                shape = shape,
                onCommit = { onUpdate(preset.copy(sizePercent = it)) },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(R.string.swipe_indicator_opacity),
                value = preset.effectiveOpacityPercent,
                range = 20..100,
                suffix = "%",
                shape = shape,
                onCommit = { onUpdate(preset.copy(opacityPercent = it)) },
            )
        }
        switchRow(
            title = stringResource(R.string.button_alert_indicator_follow_button),
            checked = preset.followButtonColor,
            onCheckedChange = { onUpdate(preset.copy(followButtonColor = it)) },
        )
        if (!preset.followButtonColor) {
            colorRow(
                title = stringResource(R.string.button_alert_indicator_color),
                subtitle = stringResource(R.string.button_alert_indicator_color_hint),
                onClick = onPickColor,
            ) {
                preset.color.toMarkColor()
            }
        }
        if (preset.family == IndicatorFamily.Wave ||
            preset.family == IndicatorFamily.Glow ||
            preset.family == IndicatorFamily.Comet
        ) {
            colorRow(
                title = stringResource(R.string.swipe_indicator_secondary_color),
                subtitle = stringResource(R.string.swipe_indicator_secondary_color_hint),
                onClick = onPickSecondaryColor,
            ) {
                if (preset.secondaryColor.isUnset) {
                    preset.color.toMarkColor()
                } else {
                    preset.secondaryColor.toMarkColor()
                }
            }
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(R.string.button_alert_indicator_stroke),
                value = preset.effectiveStrokeWidthDp,
                range = GestureSettingsDefaults.SwipeIndicatorStrokeMinDp..GestureSettingsDefaults.SwipeIndicatorStrokeMaxDp,
                suffix = " dp",
                shape = shape,
                onCommit = { onUpdate(preset.copy(strokeWidthDp = it)) },
            )
        }
        if (preset.effectiveStrokeWidthDp > 0) {
            colorRow(
                title = stringResource(R.string.button_alert_indicator_stroke_color),
                subtitle = stringResource(R.string.button_alert_indicator_stroke_color_hint),
                onClick = onPickStrokeColor,
            ) {
                if (preset.strokeColor.isUnset) preset.color.toMarkColor() else preset.strokeColor.toMarkColor()
            }
        }
    }
}

@Composable
internal fun IndicatorHandfeelGroup(
    preset: IndicatorPreset,
    onUpdate: (IndicatorPreset) -> Unit,
) {
    group(title = stringResource(R.string.swipe_indicator_handfeel_group)) {
        item { shape ->
            LayerIntSlider(
                label = stringResource(R.string.button_alert_indicator_max_drag),
                value = preset.effectiveMaxDragDp,
                range = GestureSettingsDefaults.SwipeIndicatorMaxDragMinDp..GestureSettingsDefaults.SwipeIndicatorMaxDragMaxDp,
                suffix = " dp",
                shape = shape,
                onCommit = { onUpdate(preset.copy(maxDragDp = it)) },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(R.string.swipe_indicator_reveal_in),
                value = preset.effectiveRevealInMs,
                range = 0..600,
                suffix = " ms",
                shape = shape,
                onCommit = { onUpdate(preset.copy(revealInMs = it)) },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(R.string.swipe_indicator_reveal_out),
                value = preset.effectiveRevealOutMs,
                range = 0..600,
                suffix = " ms",
                shape = shape,
                onCommit = { onUpdate(preset.copy(revealOutMs = it)) },
            )
        }
    }
}

private fun LunoGroupScope.float(
    min: Float,
    max: Float,
    value: Float,
    labelRes: Int,
    onCommit: (Float) -> Unit,
) {
    item { shape ->
        LayerFloatSlider(
            label = androidx.compose.ui.res.stringResource(labelRes),
            value = value,
            range = min..max,
            shape = shape,
            onCommit = onCommit,
        )
    }
}

private fun LunoGroupScope.int(
    min: Int,
    max: Int,
    value: Int,
    labelRes: Int,
    onCommit: (Int) -> Unit,
) {
    item { shape ->
        LayerIntSlider(
            label = androidx.compose.ui.res.stringResource(labelRes),
            value = value,
            range = min..max,
            shape = shape,
            onCommit = onCommit,
        )
    }
}

private fun LunoGroupScope.colorRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    color: @Composable () -> androidx.compose.ui.graphics.Color,
) {
    row(
        title = title,
        subtitle = subtitle,
        leading = {
            Box(
                modifier = Modifier
                    .size(MarkColorSize)
                    .background(color = color(), shape = CircleShape),
            )
        },
        onClick = onClick,
    )
}
