package hunoia.luno.ui.settings.action

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import hunoia.luno.R
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.PageBackgroundDefaultGradientAngle
import hunoia.luno.config.model.PageBackgroundMode
import hunoia.luno.config.model.PageBackgroundSettings
import hunoia.luno.config.model.UiAppearanceSettings
import hunoia.luno.config.model.rainbowRing
import hunoia.luno.floatball.settings.alert.AlertPaletteRow
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.LunoPaletteScheme
import hunoia.luno.ui.theme.PageBackgroundThumbSize
import hunoia.luno.ui.theme.PaletteDotSpacing
import hunoia.luno.ui.theme.SliderInnerPadding
import hunoia.luno.ui.theme.SliderRowMinHeight
import hunoia.luno.ui.theme.UiAppearance
import hunoia.luno.ui.theme.subtleSurfaceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * 外观页「页面背景」组（ui-guidelines §2.5）。
 *
 * 纯色 / 渐变独立选调色板（可跟随主题）；图片复制到 filesDir 后只存绝对路径。
 * 背景直接铺在 LunoPage 底下，本页即实时预览；滑杆统一松手提交。
 */
@Composable
fun PageBackgroundSection(
    ui: UiAppearanceSettings,
    onChange: (UiAppearanceSettings) -> Unit,
    onInspectPalette: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val background = ui.background
    val library = rememberUiThemeLibrary()
    val palette = remember(background.paletteId, UiAppearance.customPalettes) {
        LunoPaletteScheme.paletteById(background.paletteId, UiAppearance.customPalettes)
    }
    val paletteColors = remember(palette) {
        palette?.let { if (it.rainbow) it.rainbowRing() else it.colors }.orEmpty()
    }
    val image = remember(background.imagePath) {
        background.imagePath?.let { File(it) }?.takeIf { it.isFile }
    }

    fun update(next: PageBackgroundSettings) = onChange(ui.copy(background = next))

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { PageBackgroundFiles.save(context, uri) }
            if (saved == null) {
                showToast(R.string.appearance_background_image_failed)
                return@launch
            }
            val old = background.imagePath
            update(background.copy(mode = PageBackgroundMode.Image, imagePath = saved))
            withContext(Dispatchers.IO) { PageBackgroundFiles.delete(old) }
        }
    }

    group(title = stringResource(R.string.appearance_group_background)) {
        dropdownRow(
            title = stringResource(R.string.appearance_background_mode),
            options = listOf(
                stringResource(R.string.appearance_background_solid),
                stringResource(R.string.appearance_background_gradient),
                stringResource(R.string.appearance_background_image),
            ),
            selectedIndex = background.mode.ordinal,
            onSelect = { index ->
                update(background.copy(mode = PageBackgroundMode.entries[index]))
            },
        )
        if (background.mode != PageBackgroundMode.Image) {
            item {
                AlertPaletteRow(
                    title = stringResource(R.string.appearance_background_palette),
                    library = library,
                    selectedId = background.paletteId,
                    followLabel = stringResource(R.string.appearance_background_follow_theme),
                    shape = it,
                    includeRainbow = true,
                    onInspect = onInspectPalette,
                    onSelect = { paletteId ->
                        // 换调色板后色数可能变少：色点下标回到第一色，避免选到不存在的颜色。
                        update(background.copy(paletteId = paletteId, colorIndex = 0))
                    },
                )
            }
        }

        if (background.mode == PageBackgroundMode.Solid && paletteColors.isNotEmpty()) {
            item {
                BackgroundColorRow(
                    colors = paletteColors,
                    selectedIndex = background.colorIndex.coerceIn(0, paletteColors.lastIndex),
                    shape = it,
                    onSelect = { index -> update(background.copy(colorIndex = index)) },
                )
            }
        }

        // 纯色跟随主题时没有「来源色」可调强度（就是页面底色），只在有调色板或渐变时给滑杆。
        if (background.mode == PageBackgroundMode.Gradient ||
            (background.mode == PageBackgroundMode.Solid && background.paletteId != null)
        ) {
            var strengthDraft by remember(background.strength) {
                mutableFloatStateOf(background.strength.toFloat())
            }
            sliderRow(
                value = strengthDraft,
                onValueChange = { strengthDraft = it },
                onValueChangeFinished = {
                    update(background.withStrength(strengthDraft.roundToInt()))
                },
                text = stringResource(R.string.appearance_background_strength),
                valueDisplay = { "${it.roundToInt()}%" },
                valueRange = 0f..100f,
            )
        }

        if (background.mode == PageBackgroundMode.Gradient) {
            val paletteId = background.paletteId
            // 跟随主题时没有调色板可挂角度（gradientAngles 按 paletteId 存），故不显示该行。
            if (paletteId != null) {
                val angle = UiAppearance.paletteGradientAngles[paletteId]
                    ?: PageBackgroundDefaultGradientAngle
                row(
                    title = stringResource(R.string.appearance_background_angle),
                    subtitle = stringResource(R.string.appearance_background_open_palette),
                    onClick = { onInspectPalette(paletteId) },
                    trailing = {
                        Text(
                            text = stringResource(R.string.appearance_background_angle_value, angle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }

        // 遮罩对所有模式生效（纯色 / 渐变用它压回页面色可读性）；模糊只对图片可见，但保留滑杆。
        var maskDraft by remember(background.maskPercent) {
            mutableFloatStateOf(background.maskPercent.toFloat())
        }
        sliderRow(
            value = maskDraft,
            onValueChange = { maskDraft = it },
            onValueChangeFinished = {
                update(background.withMaskPercent(maskDraft.roundToInt()))
            },
            text = stringResource(R.string.appearance_background_mask),
            valueDisplay = { "${it.roundToInt()}%" },
            valueRange = 0f..80f,
        )

        if (background.mode == PageBackgroundMode.Image) {
            row(
                title = stringResource(
                    if (image != null) {
                        R.string.appearance_background_image_change
                    } else {
                        R.string.appearance_background_image_pick
                    },
                ),
                subtitle = stringResource(
                    if (image != null) {
                        R.string.appearance_background_image_set
                    } else {
                        R.string.appearance_background_image_none
                    },
                ),
                leading = {
                    Box(
                        modifier = Modifier
                            .size(PageBackgroundThumbSize)
                            .clip(MaterialTheme.shapes.small)
                            .background(subtleSurfaceColor()),
                    ) {
                        if (image != null) {
                            AsyncImage(
                                model = image,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                },
                onClick = {
                    picker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
            )
            if (image != null) {
                row(
                    title = stringResource(R.string.appearance_background_image_remove),
                    onClick = {
                        update(background.copy(imagePath = null))
                        scope.launch(Dispatchers.IO) { PageBackgroundFiles.delete(background.imagePath) }
                    },
                )
            }
            var blurDraft by remember(background.blurDp) {
                mutableFloatStateOf(background.blurDp.toFloat())
            }
            sliderRow(
                value = blurDraft,
                onValueChange = { blurDraft = it },
                onValueChangeFinished = {
                    update(background.withBlurDp(blurDraft.roundToInt()))
                },
                text = stringResource(R.string.appearance_background_blur),
                valueDisplay = { "${it.roundToInt()} dp" },
                valueRange = 0f..40f,
            )
        }

        var listOpacityDraft by remember(background.listOpacity) {
            mutableFloatStateOf(background.listOpacity.toFloat())
        }
        sliderRow(
            value = listOpacityDraft,
            onValueChange = { listOpacityDraft = it },
            onValueChangeFinished = {
                update(background.withListOpacity(listOpacityDraft.roundToInt()))
            },
            text = stringResource(R.string.appearance_background_list_opacity),
            valueDisplay = { "${it.roundToInt()}%" },
            valueRange = 0f..100f,
        )
    }
}

/** 纯色背景取色：调色板内任意一色，色点口径与主题主色行一致（5 列换行）。 */
@Composable
private fun BackgroundColorRow(
    colors: List<Int>,
    selectedIndex: Int,
    shape: Shape,
    onSelect: (Int) -> Unit,
) {
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SliderRowMinHeight)
                .padding(horizontal = SliderInnerPadding, vertical = ListItemVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Text(
                text = stringResource(R.string.appearance_background_color),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            colors.withIndex().chunked(5).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(PaletteDotSpacing)) {
                    rowItems.forEach { (index, argb) ->
                        SeedDot(
                            argb = argb,
                            label = stringResource(R.string.appearance_background_color) + " ${index + 1}",
                            selected = index == selectedIndex,
                            onClick = { onSelect(index) },
                        )
                    }
                }
            }
        }
    }
}
