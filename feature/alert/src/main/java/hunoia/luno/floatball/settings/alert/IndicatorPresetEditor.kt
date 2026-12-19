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
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.CometIndicator
import hunoia.luno.config.model.FluidIndicator
import hunoia.luno.config.model.GlowIndicator
import hunoia.luno.config.model.IndicatorFamily
import hunoia.luno.config.model.IndicatorPreset
import hunoia.luno.config.model.RippleIndicator
import hunoia.luno.config.model.WaveIndicator
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.paletteById
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.toMarkColor
import hunoia.luno.floatball.R as FloatBallR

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
    Pill(IndicatorFamily.Fluid, FloatBallR.string.swipe_indicator_style_pill),
    Droplet(IndicatorFamily.Fluid, FloatBallR.string.swipe_indicator_style_droplet),
    Jelly(IndicatorFamily.Fluid, FloatBallR.string.swipe_indicator_style_jelly),
    Ribbon(IndicatorFamily.Fluid, FloatBallR.string.swipe_indicator_style_ribbon),
    Quiver(IndicatorFamily.Fluid, FloatBallR.string.swipe_indicator_style_quiver),
    Wave(IndicatorFamily.Wave, FloatBallR.string.swipe_indicator_style_wave),
    Aurora(IndicatorFamily.Wave, FloatBallR.string.swipe_indicator_style_aurora),
    Billow(IndicatorFamily.Wave, FloatBallR.string.swipe_indicator_style_billow),
    Glow(IndicatorFamily.Glow, FloatBallR.string.swipe_indicator_style_glow),
    Neon(IndicatorFamily.Glow, FloatBallR.string.swipe_indicator_style_neon),
    Blade(IndicatorFamily.Glow, FloatBallR.string.swipe_indicator_style_blade),
    Halo(IndicatorFamily.Glow, FloatBallR.string.swipe_indicator_style_halo),
    Laser(IndicatorFamily.Glow, FloatBallR.string.swipe_indicator_style_laser),
    Breath(IndicatorFamily.Glow, FloatBallR.string.swipe_indicator_style_breath),
    Ripple(IndicatorFamily.Ripple, FloatBallR.string.swipe_indicator_style_ripple),
    Pulse(IndicatorFamily.Ripple, FloatBallR.string.swipe_indicator_style_pulse),
    Concentric(IndicatorFamily.Ripple, FloatBallR.string.swipe_indicator_style_concentric),
    Comet(IndicatorFamily.Comet, FloatBallR.string.swipe_indicator_style_comet),
    Meteor(IndicatorFamily.Comet, FloatBallR.string.swipe_indicator_style_meteor),
    Spark(IndicatorFamily.Comet, FloatBallR.string.swipe_indicator_style_spark),
    ;

    fun apply(preset: IndicatorPreset): IndicatorPreset {
        val base = preset.withFamily(family)
        return base.copy(
            fluid = when (this) {
                Pill -> FluidIndicator(
                    tipPercent = 0f,
                    cornerPercent = 0.55f,
                    pulsePercent = 0f,
                    bouncePercent = 0f,
                )

                Droplet -> FluidIndicator(
                    tipPercent = 1f,
                    shoulderPercent = 0.55f,
                    cornerPercent = 0f,
                    pulsePercent = 0f,
                    bouncePercent = 0f,
                )

                Jelly -> FluidIndicator(
                    tipPercent = 0.2f,
                    cornerPercent = 0.8f,
                    pulsePercent = 0.06f,
                    pulseSpeed = 0.9f,
                    bouncePercent = 1f,
                )

                Ribbon -> FluidIndicator(
                    tipPercent = 0f,
                    shoulderPercent = 0.28f,
                    cornerPercent = 0.35f,
                    spanPercent = 1.9f,
                    bulgePercent = 0.65f,
                    pulsePercent = 0f,
                    bouncePercent = 0f,
                )

                Quiver -> FluidIndicator(
                    tipPercent = 0.2f,
                    shoulderPercent = 0.65f,
                    cornerPercent = 0.6f,
                    spanPercent = 0.9f,
                    bulgePercent = 1f,
                    pulsePercent = 0.28f,
                    pulseSpeed = 2.6f,
                    bouncePercent = 0f,
                )

                else -> base.fluid
            },
            wave = when (this) {
                Wave -> WaveIndicator(layers = 1, secondaryMix = 0f)

                Aurora -> WaveIndicator(
                    layers = 3,
                    secondaryMix = 0.8f,
                    phaseSpread = 0.33f,
                    wavelengthPercent = 1.6f,
                    flowSpeed = 0.4f,
                    verticalDrift = 1f,
                    amplitudePercent = 0.28f,
                )

                Billow -> WaveIndicator(
                    amplitudePercent = 0.34f,
                    wavelengthPercent = 1.1f,
                    layers = 2,
                    phaseSpread = 0.42f,
                    alphaFalloff = 0.5f,
                    flowSpeed = 0.55f,
                    verticalDrift = 0.12f,
                    secondaryMix = 0.15f,
                    crestPercent = 0.35f,
                )

                else -> base.wave
            },
            glow = when (this) {
                Glow -> GlowIndicator(
                    coreWidthPercent = 0.18f,
                    haloRadiusPercent = 1.1f,
                    haloSoftness = 0.5f,
                    strokeLayers = 0,
                    taperPercent = 0f,
                    glowAlpha = 0.9f,
                )

                Neon -> GlowIndicator(
                    coreWidthPercent = 0.35f,
                    strokeLayers = 2,
                    secondaryMix = 0.5f,
                    haloRadiusPercent = 0.8f,
                    haloSoftness = 0.35f,
                )

                Blade -> GlowIndicator(
                    coreWidthPercent = 0.6f,
                    taperPercent = 0.8f,
                    haloRadiusPercent = 0.75f,
                    secondaryMix = 0.25f,
                )

                Halo -> GlowIndicator(
                    haloRadiusPercent = 2.4f,
                    haloSoftness = 0.95f,
                    coreWidthPercent = 0f,
                    glowAlpha = 0.7f,
                )

                Laser -> GlowIndicator(
                    haloRadiusPercent = 0.5f,
                    haloSoftness = 0.1f,
                    coreWidthPercent = 0f,
                    glowAlpha = 0.35f,
                    beamPercent = 1f,
                )

                Breath -> GlowIndicator(
                    haloRadiusPercent = 1.5f,
                    haloSoftness = 0.6f,
                    coreWidthPercent = 0.28f,
                    glowAlpha = 0.85f,
                    pulsePercent = 0.35f,
                    pulseSpeed = 1.2f,
                )

                else -> base.glow
            },
            ripple = when (this) {
                Ripple -> RippleIndicator()

                Pulse -> RippleIndicator(
                    ringCount = 1,
                    ringSpeed = 2.6f,
                    ringWidthPercent = 0.14f,
                    ringSpacing = 0.6f,
                    bodyAlpha = 0.06f,
                    originAtDown = false,
                    ringFade = 0.8f,
                    ringTaperPercent = 0.6f,
                )

                Concentric -> RippleIndicator(
                    ringCount = 5,
                    ringSpeed = 0.45f,
                    ringWidthPercent = 0.03f,
                    ringSpacing = 0.5f,
                    bodyAlpha = 0.08f,
                    ringFade = 0.5f,
                    ringTaperPercent = 0.25f,
                )

                else -> base.ripple
            },
            comet = when (this) {
                Comet -> CometIndicator()

                Meteor -> CometIndicator(
                    tailPercent = 3.4f,
                    tailHeightPercent = 0.35f,
                    headSizePercent = 0.55f,
                    headSoftness = 0.15f,
                    tailFade = 1f,
                    sparkleCount = 0,
                    flowSpeed = 0.8f,
                )

                Spark -> CometIndicator(
                    tailPercent = 0.8f,
                    tailHeightPercent = 0.7f,
                    headSizePercent = 0.3f,
                    headSoftness = 0.7f,
                    tailFade = 0.7f,
                    sparkleCount = 18,
                    sparkleLife = 0.7f,
                    sparkleSizePercent = 0.2f,
                    flowSpeed = 1.2f,
                )

                else -> base.comet
            },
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
    group(title = stringResource(FloatBallR.string.swipe_indicator_style_group)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.button_alert_indicator_style),
                options = IndicatorFamily.entries,
                selected = preset.family,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { family -> onUpdate(preset.withFamily(family)) },
            )
        }
        item { shape ->
            LayerDropdownRow(
                title = stringResource(FloatBallR.string.swipe_indicator_quick_recipe),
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
                float(0.1f, 1f, params.shoulderPercent, FloatBallR.string.swipe_indicator_shoulder) {
                    onUpdate(preset.copy(fluid = params.copy(shoulderPercent = it)))
                }
                float(0f, 1f, params.tipPercent, FloatBallR.string.swipe_indicator_tip) {
                    onUpdate(preset.copy(fluid = params.copy(tipPercent = it)))
                }
                float(0f, 1f, params.cornerPercent, FloatBallR.string.swipe_indicator_corner) {
                    onUpdate(preset.copy(fluid = params.copy(cornerPercent = it)))
                }
                float(0.3f, 2f, params.spanPercent, FloatBallR.string.swipe_indicator_span) {
                    onUpdate(preset.copy(fluid = params.copy(spanPercent = it)))
                }
                float(0.3f, 2f, params.bulgePercent, FloatBallR.string.swipe_indicator_bulge) {
                    onUpdate(preset.copy(fluid = params.copy(bulgePercent = it)))
                }
                float(0f, 0.5f, params.pulsePercent, FloatBallR.string.swipe_indicator_pulse) {
                    onUpdate(preset.copy(fluid = params.copy(pulsePercent = it)))
                }
                float(0f, 3f, params.pulseSpeed, FloatBallR.string.swipe_indicator_pulse_speed) {
                    onUpdate(preset.copy(fluid = params.copy(pulseSpeed = it)))
                }
                float(0f, 1f, params.bouncePercent, FloatBallR.string.swipe_indicator_bounce) {
                    onUpdate(preset.copy(fluid = params.copy(bouncePercent = it)))
                }
                if (params.bouncePercent > 0.01f) {
                    float(80f, 400f, params.springStiffness, FloatBallR.string.swipe_indicator_spring_stiffness) {
                        onUpdate(preset.copy(fluid = params.copy(springStiffness = it)))
                    }
                    float(4f, 30f, params.springDamping, FloatBallR.string.swipe_indicator_spring_damping) {
                        onUpdate(preset.copy(fluid = params.copy(springDamping = it)))
                    }
                    float(0f, 2f, params.stretchPercent, FloatBallR.string.swipe_indicator_stretch) {
                        onUpdate(preset.copy(fluid = params.copy(stretchPercent = it)))
                    }
                }
            }

            IndicatorFamily.Wave -> preset.wave?.let { params ->
                float(0f, 0.5f, params.amplitudePercent, FloatBallR.string.swipe_indicator_amplitude) {
                    onUpdate(preset.copy(wave = params.copy(amplitudePercent = it)))
                }
                float(0.5f, 4f, params.wavelengthPercent, FloatBallR.string.swipe_indicator_wavelength) {
                    onUpdate(preset.copy(wave = params.copy(wavelengthPercent = it)))
                }
                int(1, 4, params.layers, FloatBallR.string.swipe_indicator_layers) {
                    onUpdate(preset.copy(wave = params.copy(layers = it)))
                }
                float(0f, 1f, params.phaseSpread, FloatBallR.string.swipe_indicator_phase_spread) {
                    onUpdate(preset.copy(wave = params.copy(phaseSpread = it)))
                }
                float(0f, 1f, params.alphaFalloff, FloatBallR.string.swipe_indicator_alpha_falloff) {
                    onUpdate(preset.copy(wave = params.copy(alphaFalloff = it)))
                }
                float(0f, 3f, params.flowSpeed, FloatBallR.string.swipe_indicator_flow_speed) {
                    onUpdate(preset.copy(wave = params.copy(flowSpeed = it)))
                }
                float(0f, 1f, params.verticalDrift, FloatBallR.string.swipe_indicator_drift) {
                    onUpdate(preset.copy(wave = params.copy(verticalDrift = it)))
                }
                float(0f, 1f, params.secondaryMix, FloatBallR.string.swipe_indicator_secondary_mix) {
                    onUpdate(preset.copy(wave = params.copy(secondaryMix = it)))
                }
                float(0f, 1f, params.crestPercent, FloatBallR.string.swipe_indicator_crest) {
                    onUpdate(preset.copy(wave = params.copy(crestPercent = it)))
                }
                float(-1f, 1f, params.slantPercent, FloatBallR.string.swipe_indicator_slant) {
                    onUpdate(preset.copy(wave = params.copy(slantPercent = it)))
                }
            }

            IndicatorFamily.Glow -> preset.glow?.let { params ->
                float(0.5f, 3f, params.haloRadiusPercent, FloatBallR.string.swipe_indicator_halo_radius) {
                    onUpdate(preset.copy(glow = params.copy(haloRadiusPercent = it)))
                }
                float(0f, 1f, params.haloSoftness, FloatBallR.string.swipe_indicator_halo_softness) {
                    onUpdate(preset.copy(glow = params.copy(haloSoftness = it)))
                }
                float(0f, 1f, params.coreWidthPercent, FloatBallR.string.swipe_indicator_core_width) {
                    onUpdate(preset.copy(glow = params.copy(coreWidthPercent = it)))
                }
                float(0f, 1f, params.coreSharpness, FloatBallR.string.swipe_indicator_core_sharpness) {
                    onUpdate(preset.copy(glow = params.copy(coreSharpness = it)))
                }
                int(0, 3, params.strokeLayers, FloatBallR.string.swipe_indicator_stroke_layers) {
                    onUpdate(preset.copy(glow = params.copy(strokeLayers = it)))
                }
                float(0f, 1f, params.glowAlpha, FloatBallR.string.swipe_indicator_glow_alpha) {
                    onUpdate(preset.copy(glow = params.copy(glowAlpha = it)))
                }
                float(0f, 1f, params.taperPercent, FloatBallR.string.swipe_indicator_taper) {
                    onUpdate(preset.copy(glow = params.copy(taperPercent = it)))
                }
                float(0f, 1f, params.secondaryMix, FloatBallR.string.swipe_indicator_secondary_mix) {
                    onUpdate(preset.copy(glow = params.copy(secondaryMix = it)))
                }
                float(0f, 0.5f, params.pulsePercent, FloatBallR.string.swipe_indicator_glow_pulse) {
                    onUpdate(preset.copy(glow = params.copy(pulsePercent = it)))
                }
                float(0f, 3f, params.pulseSpeed, FloatBallR.string.swipe_indicator_glow_pulse_speed) {
                    onUpdate(preset.copy(glow = params.copy(pulseSpeed = it)))
                }
                float(0f, 1f, params.beamPercent, FloatBallR.string.swipe_indicator_beam) {
                    onUpdate(preset.copy(glow = params.copy(beamPercent = it)))
                }
            }

            IndicatorFamily.Ripple -> preset.ripple?.let { params ->
                int(1, 5, params.ringCount, FloatBallR.string.swipe_indicator_ring_count) {
                    onUpdate(preset.copy(ripple = params.copy(ringCount = it)))
                }
                float(0f, 3f, params.ringSpeed, FloatBallR.string.swipe_indicator_ring_speed) {
                    onUpdate(preset.copy(ripple = params.copy(ringSpeed = it)))
                }
                float(0f, 0.3f, params.ringWidthPercent, FloatBallR.string.swipe_indicator_ring_width) {
                    onUpdate(preset.copy(ripple = params.copy(ringWidthPercent = it)))
                }
                float(0.2f, 1f, params.ringSpacing, FloatBallR.string.swipe_indicator_ring_spacing) {
                    onUpdate(preset.copy(ripple = params.copy(ringSpacing = it)))
                }
                float(0f, 1f, params.bodyAlpha, FloatBallR.string.swipe_indicator_body_alpha) {
                    onUpdate(preset.copy(ripple = params.copy(bodyAlpha = it)))
                }
                switchRow(
                    title = stringResource(FloatBallR.string.swipe_indicator_origin_at_down),
                    checked = params.originAtDown,
                    onCheckedChange = {
                        onUpdate(preset.copy(ripple = params.copy(originAtDown = it)))
                    },
                )
                float(0f, 1f, params.ringFade, FloatBallR.string.swipe_indicator_ring_fade) {
                    onUpdate(preset.copy(ripple = params.copy(ringFade = it)))
                }
                float(0f, 1f, params.ringTaperPercent, FloatBallR.string.swipe_indicator_ring_taper) {
                    onUpdate(preset.copy(ripple = params.copy(ringTaperPercent = it)))
                }
            }

            IndicatorFamily.Comet -> preset.comet?.let { params ->
                float(0.5f, 4f, params.tailPercent, FloatBallR.string.swipe_indicator_tail) {
                    onUpdate(preset.copy(comet = params.copy(tailPercent = it)))
                }
                float(0.2f, 2f, params.headSizePercent, FloatBallR.string.swipe_indicator_head_size) {
                    onUpdate(preset.copy(comet = params.copy(headSizePercent = it)))
                }
                float(0f, 1f, params.headSoftness, FloatBallR.string.swipe_indicator_head_softness) {
                    onUpdate(preset.copy(comet = params.copy(headSoftness = it)))
                }
                float(0f, 1f, params.tailFade, FloatBallR.string.swipe_indicator_tail_fade) {
                    onUpdate(preset.copy(comet = params.copy(tailFade = it)))
                }
                int(0, 30, params.sparkleCount, FloatBallR.string.swipe_indicator_sparkle_count) {
                    onUpdate(preset.copy(comet = params.copy(sparkleCount = it)))
                }
                float(0f, 1f, params.sparkleLife, FloatBallR.string.swipe_indicator_sparkle_life) {
                    onUpdate(preset.copy(comet = params.copy(sparkleLife = it)))
                }
                float(0f, 1f, params.sparkleSizePercent, FloatBallR.string.swipe_indicator_sparkle_size) {
                    onUpdate(preset.copy(comet = params.copy(sparkleSizePercent = it)))
                }
                float(0f, 3f, params.flowSpeed, FloatBallR.string.swipe_indicator_flow_speed) {
                    onUpdate(preset.copy(comet = params.copy(flowSpeed = it)))
                }
                float(0f, 0.5f, params.headPulsePercent, FloatBallR.string.swipe_indicator_head_pulse) {
                    onUpdate(preset.copy(comet = params.copy(headPulsePercent = it)))
                }
                float(0.2f, 1.2f, params.tailHeightPercent, FloatBallR.string.swipe_indicator_tail_height) {
                    onUpdate(preset.copy(comet = params.copy(tailHeightPercent = it)))
                }
            }
        }
    }
}

@Composable
internal fun IndicatorAppearanceGroup(
    preset: IndicatorPreset,
    library: AlertLibrary,
    onUpdate: (IndicatorPreset) -> Unit,
    onPickColor: () -> Unit,
    onPickSecondaryColor: () -> Unit,
    onPickStrokeColor: () -> Unit,
    onInspectPalette: (String) -> Unit,
) {
    fun applyPalette(id: String?) {
        val colors = id
            ?.let { library.paletteById(it) }
            ?.let { palette -> palette.colors }
            ?.filter { it != 0 }
            .orEmpty()
        onUpdate(
            preset.copy(
                paletteId = id,
                followButtonColor = if (id != null) false else preset.followButtonColor,
                color = colors.firstOrNull()?.let {
                    ColorSpec(source = ColorSource.Custom, customColor = it)
                } ?: preset.color,
                secondaryColor = colors.lastOrNull()?.let {
                    ColorSpec(source = ColorSource.Custom, customColor = it)
                } ?: preset.secondaryColor,
            ),
        )
    }

    group(title = stringResource(FloatBallR.string.swipe_indicator_appearance_group)) {
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.button_alert_indicator_size),
                value = preset.effectiveSizePercent,
                range = GestureSettingsDefaults.SwipeIndicatorSizeMinPercent..GestureSettingsDefaults.SwipeIndicatorSizeMaxPercent,
                suffix = stringResource(FloatBallR.string.unit_percent),
                shape = shape,
                onCommit = { onUpdate(preset.copy(sizePercent = it)) },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.swipe_indicator_opacity),
                value = preset.effectiveOpacityPercent,
                range = 20..100,
                suffix = stringResource(FloatBallR.string.unit_percent),
                shape = shape,
                onCommit = { onUpdate(preset.copy(opacityPercent = it)) },
            )
        }
        item { shape ->
            AlertPaletteRow(
                title = stringResource(FloatBallR.string.swipe_indicator_palette),
                library = library,
                selectedId = preset.paletteId,
                followLabel = stringResource(FloatBallR.string.swipe_indicator_palette_follow),
                shape = shape,
                onSelect = ::applyPalette,
                onInspect = onInspectPalette,
            )
        }
        switchRow(
            title = stringResource(FloatBallR.string.button_alert_indicator_follow_button),
            checked = preset.followButtonColor,
            onCheckedChange = { checked ->
                onUpdate(
                    preset.copy(
                        followButtonColor = checked,
                        paletteId = if (checked) null else preset.paletteId,
                    ),
                )
            },
        )
        if (!preset.followButtonColor) {
            colorRow(
                title = stringResource(FloatBallR.string.button_alert_indicator_color),
                subtitle = stringResource(
                    if (preset.paletteId != null) {
                        FloatBallR.string.swipe_indicator_color_fallback_hint
                    } else {
                        FloatBallR.string.button_alert_indicator_color_hint
                    },
                ),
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
                title = stringResource(FloatBallR.string.swipe_indicator_secondary_color),
                subtitle = stringResource(FloatBallR.string.swipe_indicator_secondary_color_hint),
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
                label = stringResource(FloatBallR.string.button_alert_indicator_stroke),
                value = preset.effectiveStrokeWidthDp,
                range = GestureSettingsDefaults.SwipeIndicatorStrokeMinDp..GestureSettingsDefaults.SwipeIndicatorStrokeMaxDp,
                suffix = stringResource(FloatBallR.string.unit_dp),
                shape = shape,
                onCommit = { onUpdate(preset.copy(strokeWidthDp = it)) },
            )
        }
        if (preset.effectiveStrokeWidthDp > 0) {
            colorRow(
                title = stringResource(FloatBallR.string.button_alert_indicator_stroke_color),
                subtitle = stringResource(FloatBallR.string.button_alert_indicator_stroke_color_hint),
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
    group(title = stringResource(FloatBallR.string.swipe_indicator_handfeel_group)) {
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.button_alert_indicator_max_drag),
                value = preset.effectiveMaxDragDp,
                range = GestureSettingsDefaults.SwipeIndicatorMaxDragMinDp..GestureSettingsDefaults.SwipeIndicatorMaxDragMaxDp,
                suffix = stringResource(FloatBallR.string.unit_dp),
                shape = shape,
                onCommit = { onUpdate(preset.copy(maxDragDp = it)) },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.swipe_indicator_reveal_in),
                value = preset.effectiveRevealInMs,
                range = 0..600,
                suffix = stringResource(FloatBallR.string.unit_ms),
                shape = shape,
                onCommit = { onUpdate(preset.copy(revealInMs = it)) },
            )
        }
        item { shape ->
            LayerIntSlider(
                label = stringResource(FloatBallR.string.swipe_indicator_reveal_out),
                value = preset.effectiveRevealOutMs,
                range = 0..600,
                suffix = stringResource(FloatBallR.string.unit_ms),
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
