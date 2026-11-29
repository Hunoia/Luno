package hunoia.luno.floatball.settings.alert

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.AlertLibrary
import hunoia.luno.config.model.BandsCover
import hunoia.luno.config.model.CoverFamily
import hunoia.luno.config.model.CoverPreset
import hunoia.luno.config.model.RadialCover
import hunoia.luno.config.model.ShardFill
import hunoia.luno.config.model.ShardsCover
import hunoia.luno.config.model.TileOrder
import hunoia.luno.config.model.TilesCover
import hunoia.luno.config.model.WipeCover
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.row.group

/** 换族：只补目标族的默认参数，其余族参数保留，切回时恢复。 */
internal fun CoverPreset.withFamily(family: CoverFamily): CoverPreset = copy(
    family = family,
    radial = if (family == CoverFamily.Radial) radial ?: RadialCover() else radial,
    wipe = if (family == CoverFamily.Wipe) wipe ?: WipeCover() else wipe,
    bands = if (family == CoverFamily.Bands) bands ?: BandsCover() else bands,
    tiles = if (family == CoverFamily.Tiles) tiles ?: TilesCover() else tiles,
    shards = if (family == CoverFamily.Shards) shards ?: ShardsCover() else shards,
)

/** 快速配方：只写参数，不新增枚举、不落盘成预设。 */
internal enum class CoverRecipe(val family: CoverFamily, val labelRes: Int) {
    Circle(CoverFamily.Radial, R.string.float_ball_layer_cover_circle),
    Iris(CoverFamily.Radial, R.string.float_ball_layer_cover_iris),
    Clock(CoverFamily.Radial, R.string.float_ball_cover_recipe_clock),
    Spiral(CoverFamily.Radial, R.string.float_ball_cover_recipe_spiral),
    Slit(CoverFamily.Wipe, R.string.float_ball_layer_cover_slit),
    Curtain(CoverFamily.Wipe, R.string.float_ball_cover_recipe_curtain),
    Sweep(CoverFamily.Wipe, R.string.float_ball_cover_recipe_sweep),
    Bands(CoverFamily.Bands, R.string.float_ball_layer_cover_bands),
    Tiles(CoverFamily.Tiles, R.string.float_ball_cover_recipe_tiles),
    Shards(CoverFamily.Shards, R.string.float_ball_layer_cover_shards),
    Cracks(CoverFamily.Shards, R.string.float_ball_cover_recipe_cracks),
    ;

    fun apply(preset: CoverPreset): CoverPreset {
        val base = preset.withFamily(family)
        return base.copy(
            radial = when (this) {
                Circle -> RadialCover(innerRadius = 0f, sweepDeg = 360f, spiralTurns = 0f, rimDp = 0f)
                Iris -> RadialCover(innerRadius = 0.95f, rimDp = 2f, rimAlpha = 0.8f)
                Clock -> RadialCover(sweepDeg = 300f, spiralTurns = 0f, innerRadius = 0f)
                Spiral -> RadialCover(sweepDeg = 300f, spiralTurns = 2.5f, arms = 2, softness = 0.35f)
                else -> base.radial
            },
            wipe = when (this) {
                Slit -> WipeCover(twoSided = true, seamDp = 10f, seamGlow = 0.9f)
                Curtain -> WipeCover(twoSided = true, seamDp = 0f)
                Sweep -> WipeCover(twoSided = false, angleDeg = 45f, seamDp = 6f)
                else -> base.wipe
            },
            bands = if (this == Bands) BandsCover() else base.bands,
            tiles = if (this == Tiles) TilesCover() else base.tiles,
            shards = when (this) {
                Shards -> ShardsCover(fill = ShardFill.Center, crackLines = 8)
                Cracks -> ShardsCover(fill = ShardFill.Diagonal, crackLines = 16, spread = 0.85f)
                else -> base.shards
            },
        )
    }
}

/** 形态组：族 + 快速配方 + 该族的全部参数。 */
@Composable
internal fun CoverShapeGroup(
    preset: CoverPreset,
    onUpdate: (CoverPreset) -> Unit,
) {
    val recipes = CoverRecipe.entries.filter { it.family == preset.family }
    var recipe by remember(preset.id, preset.family) { mutableStateOf(recipes.first()) }
    group(
        title = stringResource(R.string.lock_alert_shape_group),
        subtitle = stringResource(R.string.lock_alert_shape_hint),
    ) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(R.string.float_ball_cover_family),
                options = CoverFamily.entries,
                selected = preset.family,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { family -> onUpdate(preset.withFamily(family)) },
            )
        }
        item { shape ->
            LayerDropdownRow(
                title = stringResource(R.string.lock_alert_quick_recipe),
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
            CoverFamily.Radial -> preset.radial?.let { params ->
                floatRow(
                    labelRes = R.string.float_ball_cover_origin_x,
                    value = params.originX,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(radial = params.copy(originX = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_origin_y,
                    value = params.originY,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(radial = params.copy(originY = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_sweep_angle,
                    value = params.sweepDeg,
                    range = 10f..360f,
                    decimals = 0,
                ) { value -> onUpdate(preset.copy(radial = params.copy(sweepDeg = value))) }
                if (params.sweepDeg >= 359.5f) {
                    // 整圆：圆盘 / 圆瞳。内孔、椭圆、描边只在这里有意义。
                    if (params.innerRadius <= 0.01f) {
                        floatRow(
                            labelRes = R.string.float_ball_layer_softness,
                            value = params.softness,
                            range = 0f..1f,
                        ) { value -> onUpdate(preset.copy(radial = params.copy(softness = value))) }
                    }
                    floatRow(
                        labelRes = R.string.float_ball_cover_inner_radius,
                        value = params.innerRadius,
                        range = 0f..0.95f,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(innerRadius = value))) }
                    floatRow(
                        labelRes = R.string.float_ball_cover_aspect,
                        value = params.aspect,
                        range = 0.5f..2f,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(aspect = value))) }
                    floatRow(
                        labelRes = R.string.float_ball_cover_rim,
                        value = params.rimDp,
                        range = 0f..8f,
                        decimals = 1,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(rimDp = value))) }
                    floatRow(
                        labelRes = R.string.float_ball_cover_rim_alpha,
                        value = params.rimAlpha,
                        range = 0f..1f,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(rimAlpha = value))) }
                }
                if (params.sweepDeg < 359.5f || params.spiralTurns > 0.01f) {
                    // 时钟 / 螺旋：扫过角 + 旋转。
                    floatRow(
                        labelRes = R.string.float_ball_cover_start_angle,
                        value = params.startAngleDeg,
                        range = 0f..360f,
                        decimals = 0,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(startAngleDeg = value))) }
                    switchRow(
                        title = stringResource(R.string.float_ball_cover_clockwise),
                        checked = params.clockwise,
                        onCheckedChange = { value ->
                            onUpdate(preset.copy(radial = params.copy(clockwise = value)))
                        },
                    )
                    floatRow(
                        labelRes = R.string.float_ball_cover_spiral_turns,
                        value = params.spiralTurns,
                        range = 0f..5f,
                        decimals = 1,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(spiralTurns = value))) }
                    intRow(
                        labelRes = R.string.float_ball_cover_arms,
                        value = params.arms,
                        range = 1..8,
                    ) { value -> onUpdate(preset.copy(radial = params.copy(arms = value))) }
                }
            }

            CoverFamily.Wipe -> preset.wipe?.let { params ->
                floatRow(
                    labelRes = R.string.float_ball_cover_angle,
                    value = params.angleDeg,
                    range = -180f..180f,
                    decimals = 0,
                ) { value -> onUpdate(preset.copy(wipe = params.copy(angleDeg = value))) }
                switchRow(
                    title = stringResource(R.string.float_ball_cover_two_sided),
                    checked = params.twoSided,
                    onCheckedChange = { value ->
                        onUpdate(preset.copy(wipe = params.copy(twoSided = value)))
                    },
                )
                switchRow(
                    title = stringResource(R.string.float_ball_cover_reverse),
                    checked = params.reverse,
                    onCheckedChange = { value ->
                        onUpdate(preset.copy(wipe = params.copy(reverse = value)))
                    },
                )
                floatRow(
                    labelRes = R.string.float_ball_cover_offset,
                    value = params.offset,
                    range = -0.5f..0.5f,
                ) { value -> onUpdate(preset.copy(wipe = params.copy(offset = value))) }
                floatRow(
                    labelRes = R.string.float_ball_layer_softness,
                    value = params.softness,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(wipe = params.copy(softness = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_seam,
                    value = params.seamDp,
                    range = 0f..32f,
                    decimals = 1,
                ) { value -> onUpdate(preset.copy(wipe = params.copy(seamDp = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_seam_glow,
                    value = params.seamGlow,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(wipe = params.copy(seamGlow = value))) }
            }

            CoverFamily.Bands -> preset.bands?.let { params ->
                intRow(
                    labelRes = R.string.float_ball_cover_count,
                    value = params.count,
                    range = 3..30,
                ) { value -> onUpdate(preset.copy(bands = params.copy(count = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_angle,
                    value = params.angleDeg,
                    range = -180f..180f,
                    decimals = 0,
                ) { value -> onUpdate(preset.copy(bands = params.copy(angleDeg = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_stagger,
                    value = params.stagger,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(bands = params.copy(stagger = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_band_ratio,
                    value = params.bandRatio,
                    range = 0.1f..1f,
                ) { value -> onUpdate(preset.copy(bands = params.copy(bandRatio = value))) }
                switchRow(
                    title = stringResource(R.string.float_ball_cover_from_center),
                    checked = params.fromCenter,
                    onCheckedChange = { value ->
                        onUpdate(preset.copy(bands = params.copy(fromCenter = value)))
                    },
                )
                switchRow(
                    title = stringResource(R.string.float_ball_cover_alternate),
                    checked = params.alternate,
                    onCheckedChange = { value ->
                        onUpdate(preset.copy(bands = params.copy(alternate = value)))
                    },
                )
                floatRow(
                    labelRes = R.string.float_ball_layer_softness,
                    value = params.softness,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(bands = params.copy(softness = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_offset,
                    value = params.offset,
                    range = -1f..1f,
                ) { value -> onUpdate(preset.copy(bands = params.copy(offset = value))) }
            }

            CoverFamily.Tiles -> preset.tiles?.let { params ->
                intRow(
                    labelRes = R.string.float_ball_cover_columns,
                    value = params.columns,
                    range = 2..30,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(columns = value))) }
                intRow(
                    labelRes = R.string.float_ball_cover_rows,
                    value = params.rows,
                    range = 2..60,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(rows = value))) }
                item { shape ->
                    LayerDropdownRow(
                        title = stringResource(R.string.float_ball_cover_order),
                        options = TileOrder.entries,
                        selected = params.order,
                        shape = shape,
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = { value -> onUpdate(preset.copy(tiles = params.copy(order = value))) },
                    )
                }
                floatRow(
                    labelRes = R.string.float_ball_cover_origin_x,
                    value = params.originX,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(originX = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_origin_y,
                    value = params.originY,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(originY = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_jitter,
                    value = params.jitter,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(jitter = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_gap,
                    value = params.gap,
                    range = 0f..0.5f,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(gap = value))) }
                floatRow(
                    labelRes = R.string.float_ball_layer_softness,
                    value = params.softness,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(softness = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_rotation,
                    value = params.rotationDeg,
                    range = -180f..180f,
                    decimals = 0,
                ) { value -> onUpdate(preset.copy(tiles = params.copy(rotationDeg = value))) }
            }

            CoverFamily.Shards -> preset.shards?.let { params ->
                intRow(
                    labelRes = R.string.float_ball_layer_shards,
                    value = params.count,
                    range = 6..40,
                ) { value -> onUpdate(preset.copy(shards = params.copy(count = value))) }
                floatRow(
                    labelRes = R.string.float_ball_layer_softness,
                    value = params.softness,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(shards = params.copy(softness = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_origin_x,
                    value = params.originX,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(shards = params.copy(originX = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_origin_y,
                    value = params.originY,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(shards = params.copy(originY = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_rotation,
                    value = params.rotationDeg,
                    range = -180f..180f,
                    decimals = 0,
                ) { value -> onUpdate(preset.copy(shards = params.copy(rotationDeg = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_spread,
                    value = params.spread,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(shards = params.copy(spread = value))) }
                intRow(
                    labelRes = R.string.float_ball_cover_crack_lines,
                    value = params.crackLines,
                    range = 0..24,
                ) { value -> onUpdate(preset.copy(shards = params.copy(crackLines = value))) }
                floatRow(
                    labelRes = R.string.float_ball_cover_crack_width,
                    value = params.crackWidthDp,
                    range = 0.5f..6f,
                    decimals = 1,
                ) { value -> onUpdate(preset.copy(shards = params.copy(crackWidthDp = value))) }
                item { shape ->
                    LayerDropdownRow(
                        title = stringResource(R.string.float_ball_cover_fill),
                        options = ShardFill.entries,
                        selected = params.fill,
                        shape = shape,
                        optionLabel = { stringResource(it.labelRes()) },
                        onSelect = { value -> onUpdate(preset.copy(shards = params.copy(fill = value))) },
                    )
                }
                floatRow(
                    labelRes = R.string.float_ball_cover_jitter,
                    value = params.jitter,
                    range = 0f..1f,
                ) { value -> onUpdate(preset.copy(shards = params.copy(jitter = value))) }
            }
        }
    }
}

/** 时序组：单循环 / 循环 / 速度。 */
@Composable
internal fun CoverTimingGroup(
    preset: CoverPreset,
    onUpdate: (CoverPreset) -> Unit,
) {
    group(title = stringResource(R.string.float_ball_layer_group_timing), subtitle = stringResource(R.string.lock_alert_timing_hint)) {
        intRow(
            labelRes = R.string.float_ball_layer_base_millis,
            value = preset.effectiveBaseMillis,
            range = CoverPreset.BaseMillisMin..CoverPreset.BaseMillisMax,
            suffix = " ms",
        ) { value -> onUpdate(preset.copy(baseMillis = value)) }
        intRow(
            labelRes = R.string.float_ball_layer_cycles,
            value = preset.effectiveCycles,
            range = CoverPreset.CyclesMin..CoverPreset.CyclesMax,
        ) { value -> onUpdate(preset.copy(cycles = value)) }
        floatRow(
            labelRes = R.string.lock_alert_speed,
            value = preset.speedPercent.toFloat(),
            range = hunoia.luno.config.model.AlertLimits.SpeedMin.toFloat()..hunoia.luno.config.model.AlertLimits.SpeedMax.toFloat(),
            decimals = 0,
        ) { value -> onUpdate(preset.copy(speedPercent = value.toInt())) }
    }
}

/** 外观组：幅度 / 曲线 / 强度 / 调色板。 */
@Composable
internal fun CoverAppearanceGroup(
    preset: CoverPreset,
    library: AlertLibrary,
    onUpdate: (CoverPreset) -> Unit,
) {
    group(title = stringResource(R.string.lock_alert_appearance_group)) {
        floatRow(
            labelRes = R.string.float_ball_layer_amplitude,
            value = preset.amplitude,
            range = 0f..1f,
        ) { value -> onUpdate(preset.copy(amplitude = value)) }
        floatRow(
            labelRes = R.string.float_ball_layer_curve,
            value = preset.curve,
            range = 1f..4f,
        ) { value -> onUpdate(preset.copy(curve = value)) }
        floatRow(
            labelRes = R.string.lock_alert_intensity,
            value = preset.intensityPercent.toFloat(),
            range = hunoia.luno.config.model.AlertLimits.IntensityMin.toFloat()..hunoia.luno.config.model.AlertLimits.IntensityMax.toFloat(),
            decimals = 0,
        ) { value -> onUpdate(preset.copy(intensityPercent = value.toInt())) }
        item { shape ->
            AlertPaletteRow(
                title = stringResource(R.string.float_ball_layer_color),
                library = library,
                selectedId = preset.color.paletteId,
                followLabel = stringResource(R.string.lock_alert_color_follow),
                shape = shape,
                onSelect = { id -> onUpdate(preset.copy(color = preset.color.copy(paletteId = id))) },
            )
        }
    }
}

/** 组内复用的滑杆 / 下拉行（声明式，shape 由组注入）。 */
private fun hunoia.luno.ui.component.row.LunoGroupScope.floatRow(
    labelRes: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    decimals: Int = 2,
    onCommit: (Float) -> Unit,
) {
    item { shape ->
        LayerFloatSlider(
            label = androidx.compose.ui.res.stringResource(labelRes),
            value = value,
            range = range,
            decimals = decimals,
            shape = shape,
            onCommit = onCommit,
        )
    }
}

private fun hunoia.luno.ui.component.row.LunoGroupScope.intRow(
    labelRes: Int,
    value: Int,
    range: IntRange,
    suffix: String = "",
    onCommit: (Int) -> Unit,
) {
    item { shape ->
        LayerIntSlider(
            label = androidx.compose.ui.res.stringResource(labelRes),
            value = value,
            range = range,
            suffix = suffix,
            shape = shape,
            onCommit = onCommit,
        )
    }
}

private fun TileOrder.labelRes(): Int = when (this) {
    TileOrder.Center -> R.string.float_ball_cover_order_center
    TileOrder.Random -> R.string.float_ball_cover_order_random
    TileOrder.RowMajor -> R.string.float_ball_cover_order_row
    TileOrder.ColumnMajor -> R.string.float_ball_cover_order_column
    TileOrder.Diagonal -> R.string.float_ball_cover_order_diagonal
}

private fun ShardFill.labelRes(): Int = when (this) {
    ShardFill.Center -> R.string.float_ball_cover_fill_center
    ShardFill.Diagonal -> R.string.float_ball_cover_fill_diagonal
    ShardFill.Random -> R.string.float_ball_cover_fill_random
}
