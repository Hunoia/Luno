package hunoia.luno.floatball.settings.alert

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.CoverMask
import hunoia.luno.config.model.CoverParams
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.row.group

/**
 * 全屏覆盖的参数分组：遮罩 / 幅度 / 曲线 + 当前遮罩自己的参数。
 *
 * 老预设的 Cover 层编辑器与锁屏动画页共用；锁屏页不经过预设，直接编辑这一份参数。
 */
@Composable
internal fun CoverParamsGroup(
    params: CoverParams,
    onUpdate: (CoverParams) -> Unit,
) {
    fun set(transform: (CoverParams) -> CoverParams) = onUpdate(transform(params))

    group(title = stringResource(R.string.float_ball_layer_cover_group)) {
        item { shape ->
            LayerDropdownRow(
                title = stringResource(R.string.float_ball_layer_form),
                options = CoverMask.entries,
                selected = params.mask,
                shape = shape,
                optionLabel = { stringResource(it.labelRes()) },
                onSelect = { value -> set { it.copy(mask = value) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(R.string.float_ball_layer_amplitude),
                value = params.amplitude,
                range = 0f..1f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(amplitude = value) } },
            )
        }
        item { shape ->
            LayerFloatSlider(
                label = stringResource(R.string.float_ball_layer_curve),
                hints = stringResource(R.string.float_ball_layer_hint_curve_low) to
                    stringResource(R.string.float_ball_layer_hint_curve_high),
                value = params.curve,
                range = 1f..4f,
                decimals = 2,
                shape = shape,
                onCommit = { value -> set { it.copy(curve = value) } },
            )
        }
    }
    group(
        title = stringResource(R.string.float_ball_layer_group_form_params),
        subtitle = stringResource(R.string.float_ball_layer_group_form_hint),
    ) {
        when (params.mask) {
            CoverMask.Circle -> item { shape ->
                LayerFloatSlider(
                    label = stringResource(R.string.float_ball_layer_softness),
                    value = params.circle.softness,
                    range = 0f..1f,
                    decimals = 2,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(circle = it.circle.copy(softness = value)) }
                    },
                )
            }

            CoverMask.Iris -> item { shape ->
                LayerFloatSlider(
                    label = stringResource(R.string.float_ball_layer_rim),
                    value = params.iris.rimDp,
                    range = 0f..6f,
                    decimals = 1,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(iris = it.iris.copy(rimDp = value)) }
                    },
                )
            }

            CoverMask.Slit -> item { shape ->
                LayerFloatSlider(
                    label = stringResource(R.string.float_ball_layer_slit),
                    value = params.slit.slitDp,
                    range = 2f..24f,
                    decimals = 1,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(slit = it.slit.copy(slitDp = value)) }
                    },
                )
            }

            CoverMask.Bands -> item { shape ->
                LayerIntSlider(
                    label = stringResource(R.string.float_ball_layer_bands),
                    value = params.bands.count,
                    range = 3..15,
                    shape = shape,
                    onCommit = { value ->
                        set { it.copy(bands = it.bands.copy(count = value)) }
                    },
                )
            }

            CoverMask.Shards -> {
                item { shape ->
                    LayerIntSlider(
                        label = stringResource(R.string.float_ball_layer_shards),
                        value = params.shards.count,
                        range = 6..30,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(shards = it.shards.copy(count = value)) }
                        },
                    )
                }
                item { shape ->
                    LayerFloatSlider(
                        label = stringResource(R.string.float_ball_layer_softness),
                        value = params.shards.softness,
                        range = 0f..1f,
                        decimals = 2,
                        shape = shape,
                        onCommit = { value ->
                            set { it.copy(shards = it.shards.copy(softness = value)) }
                        },
                    )
                }
            }
        }
    }
}
