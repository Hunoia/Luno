package hunoia.luno.floatball.settings.alert

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import hunoia.luno.config.model.PaletteCategory
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.config.model.alert.GradientEasing
import hunoia.luno.config.model.alert.GradientGrainContrastMax
import hunoia.luno.config.model.alert.GradientGrainSizeMax
import hunoia.luno.config.model.alert.GradientGrainSizeMin
import hunoia.luno.config.model.alert.GradientMode
import hunoia.luno.config.model.alert.GradientShape
import hunoia.luno.config.model.alert.gradientAngleOf
import hunoia.luno.config.model.alert.gradientDitherOf
import hunoia.luno.config.model.alert.gradientEasingOf
import hunoia.luno.config.model.alert.gradientGrainContrastOf
import hunoia.luno.config.model.alert.gradientGrainOf
import hunoia.luno.config.model.alert.gradientGrainSizeOf
import hunoia.luno.config.model.alert.gradientShapeOf
import hunoia.luno.config.model.alert.removePalette
import hunoia.luno.config.model.alert.toggleFavoritePalette
import hunoia.luno.config.model.alert.withGradientAngle
import hunoia.luno.config.model.alert.withGradientDither
import hunoia.luno.config.model.alert.withGradientEasing
import hunoia.luno.config.model.alert.withGradientGrain
import hunoia.luno.config.model.alert.withGradientGrainContrast
import hunoia.luno.config.model.alert.withGradientGrainSize
import hunoia.luno.config.model.alert.withGradientShape
import hunoia.luno.config.model.categoryOf
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.input.LunoTextSlider
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.PaletteColorGap
import hunoia.luno.ui.theme.PaletteGradientPreviewHeight
import hunoia.luno.ui.theme.PalettePagerDotSelectedSize
import hunoia.luno.ui.theme.PalettePagerDotSize
import hunoia.luno.ui.theme.PalettePagerDotTouchSize
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.floatingSurfaceColor
import hunoia.luno.ui.theme.gradientBackground
import hunoia.luno.ui.theme.grainOverlay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import hunoia.luno.floatball.R as FloatBallR

/**
 * 调色板查看页（photoo 同款全屏 pager）：第 1 页整套色带，之后渐变页 + 每种颜色一页整屏铺色；
 * 文字按底色亮度自动黑 / 白。顶栏浮层只做返回 / 标题，收藏、分享、编辑、设为主题、删除都在右上角菜单。
 *
 * 分享导出当前页：整套 → 等高分横带卡，渐变 → 同角度 / 形状 / 缓动渐变卡，单色 → 整屏单色卡。
 * 彩虹已是普通多色色表，按 整套 / 渐变 / 单色 正常分页。
 * 渐变设置（形状 / 缓动 / 角度 / 防色带 / 颗粒）收在顶栏 Tune 图标打开的「渐变设置」面板里。
 */
private sealed interface PalettePage {
    data object All : PalettePage

    data object Gradient : PalettePage

    data class Single(val index: Int) : PalettePage
}

@Composable
fun AlertPaletteViewScreen(
    paletteId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onSetTheme: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val editor = rememberAlertEditor()
    val palette = editor.library.palettes.firstOrNull { it.id == paletteId }
        ?: BuiltinAlertPalettes.builtin(paletteId)
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var exportPage by remember { mutableStateOf<PaletteCardPage?>(null) }
    var showGradientPanel by remember { mutableStateOf(false) }

    LaunchedEffect(paletteId, palette) {
        if (palette == null) onBack()
    }
    if (palette == null) return

    val colors = palette.colors.take(AlertLimits.MaxPaletteColors).ifEmpty {
        listOf(MaterialTheme.colorScheme.outline.toArgb())
    }
    val hardBands = palette.gradientMode == GradientMode.HardBands
    val pages = remember(colors) {
        buildList {
            if (colors.size > 1) add(PalettePage.All)
            if (colors.size > 1) add(PalettePage.Gradient)
            colors.indices.forEach { add(PalettePage.Single(it)) }
        }
    }
    val pagerState = rememberPagerState { pages.size }
    LaunchedEffect(pages.size) {
        if (pagerState.currentPage > pages.lastIndex) pagerState.scrollToPage(0)
    }
    val current = pagerState.currentPage
    val currentPage = pages.getOrNull(current) ?: PalettePage.All
    val angle = editor.library.gradientAngleOf(palette.id)
    var angleDraft by remember(palette.id, angle) { mutableFloatStateOf(angle.toFloat()) }
    val shape = editor.library.gradientShapeOf(palette.id)
    val easing = editor.library.gradientEasingOf(palette.id)
    val dither = editor.library.gradientDitherOf(palette.id)
    val grain = editor.library.gradientGrainOf(palette.id)
    val grainSize = editor.library.gradientGrainSizeOf(palette.id)
    val grainContrast = editor.library.gradientGrainContrastOf(palette.id)
    var grainDraft by remember(palette.id, grain) { mutableFloatStateOf(grain.toFloat()) }
    var grainSizeDraft by remember(palette.id, grainSize) { mutableFloatStateOf(grainSize.toFloat()) }
    var grainContrastDraft by remember(palette.id, grainContrast) { mutableFloatStateOf(grainContrast.toFloat()) }

    fun shareCurrent() {
        exportPage = when (val page = currentPage) {
            PalettePage.All -> PaletteCardPage.All
            PalettePage.Gradient -> PaletteCardPage.Gradient
            is PalettePage.Single -> PaletteCardPage.Single(page.index.coerceIn(0, colors.lastIndex))
        }
    }

    fun toggleFavorite() {
        scope.launch {
            persistLibraryNow { it.toggleFavoritePalette(palette.id) }
            editor.refresh()
            TuneConfig.syncActionSnapshot()
        }
    }

    fun edit() {
        scope.launch {
            onEdit(editor.paletteEditTargetId(palette))
        }
    }

    val custom = categoryOf(palette) == PaletteCategory.Custom
    val favorite = palette.id in editor.library.favoritePaletteIds
    val menu = rememberLunoMenuState()
    LunoPage(
        title = palette.name,
        onBack = onBack,
        actions = {
            PressIconButton(onClick = {
                showGradientPanel = true
                val gradientIndex = pages.indexOf(PalettePage.Gradient)
                if (gradientIndex >= 0 && current != gradientIndex) {
                    scope.launch { pagerState.animateScrollToPage(gradientIndex) }
                }
            }) {
                Icon(
                    imageVector = LunoIcons.Tune.vector,
                    contentDescription = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_gradient_settings,
                    ),
                )
            }
            LunoMenuButton(state = menu) {
                Icon(
                    imageVector = LunoIcons.MoreVert.vector,
                    contentDescription = stringResource(FloatBallR.string.float_ball_alert_more),
                )
            }
            LunoDropdownMenu(state = menu) {
                LunoDropdownMenuItem(
                    text = stringResource(
                        if (favorite) {
                            FloatBallR.string.float_ball_capsule_alert_palette_unfavorite
                        } else {
                            FloatBallR.string.float_ball_capsule_alert_palette_favorite
                        },
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = if (favorite) LunoIcons.Star.vector else LunoIcons.StarBorder.vector,
                            contentDescription = null,
                        )
                    },
                    onClick = ::toggleFavorite,
                )
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_title),
                    leadingIcon = { Icon(LunoIcons.Share.vector, contentDescription = null) },
                    onClick = ::shareCurrent,
                )
                LunoDropdownMenuItem(
                    text = stringResource(
                        if (custom) {
                            FloatBallR.string.float_ball_capsule_alert_palette_edit
                        } else {
                            FloatBallR.string.float_ball_capsule_alert_palette_duplicate
                        },
                    ),
                    leadingIcon = { Icon(LunoIcons.Edit.vector, contentDescription = null) },
                    onClick = ::edit,
                )
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_set_theme),
                    leadingIcon = { Icon(LunoIcons.Palette.vector, contentDescription = null) },
                    onClick = { onSetTheme(palette.id) },
                )
                if (custom) {
                    LunoDropdownMenuItem(
                        text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_delete),
                        leadingIcon = { Icon(LunoIcons.Delete.vector, contentDescription = null) },
                        isError = true,
                        onClick = { showDeleteConfirm = true },
                    )
                }
            }
        },
    ) {
        raw {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    when (val page = pages.getOrNull(index)) {
                        PalettePage.All -> AllColorsPage(colors, grain, grainSize, grainContrast)

                        PalettePage.Gradient -> GradientPage(
                            colors = colors,
                            angle = angleDraft.roundToInt(),
                            shape = shape,
                            mode = palette.gradientMode,
                            easing = easing,
                            grain = grain,
                            grainSize = grainSize,
                            grainContrast = grainContrast,
                            dither = dither,
                        )

                        is PalettePage.Single -> SingleColorPage(
                            colors.getOrElse(page.index) { colors.first() },
                            grain,
                            grainSize,
                            grainContrast,
                        )

                        null -> Unit
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = PageGutter, vertical = CardInnerSpacing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    if (pages.size > 1) {
                        PageDots(
                            pages = pages,
                            colors = colors,
                            current = current,
                            onClick = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(
                FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm_title,
                palette.name,
            ),
            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_delete_subtitle),
            confirmLabel = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm),
            destructive = true,
            onDismissRequest = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    persistLibraryNow { it.removePalette(palette.id) }
                    clearIndicatorPaletteRefs(palette.id)
                    TuneConfig.syncActionSnapshot()
                    onBack()
                }
            },
        )
    }

    exportPage?.let { page ->
        PaletteExportSheet(
            palette = palette,
            page = page,
            gradientAngleDeg = angle,
            gradientShape = shape,
            gradientEasing = easing,
            gradientDither = dither,
            gradientGrain = grain,
            gradientGrainSize = grainSize,
            gradientGrainContrast = grainContrast,
            onDismiss = { exportPage = null },
        )
    }

    if (showGradientPanel) {
        LunoSheet(
            onDismissRequest = { showGradientPanel = false },
            title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_settings),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = SheetContentTopPadding, bottom = PageGutter),
                verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                // 面板内实时预览：滑杆用草稿值（拖动即更新），chips 用已提交值。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PaletteGradientPreviewHeight)
                        .clip(CapsuleShape)
                        .gradientBackground(
                            colors = colors.map { Color(it) },
                            angleDeg = angleDraft.roundToInt(),
                            shape = shape,
                            mode = palette.gradientMode,
                            easing = easing,
                        )
                        .grainOverlay(
                            grain = grainDraft.roundToInt(),
                            dither = dither,
                            grainSize = grainSizeDraft.roundToInt(),
                            grainContrast = grainContrastDraft.roundToInt(),
                        ),
                )
                if (colors.size > 1) {
                    Text(
                        text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_shape),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        GradientShape.entries.forEach { option ->
                            PressFilterChip(
                                selected = shape == option,
                                onClick = { editor.updateLibrary { it.withGradientShape(palette.id, option) } },
                                label = { Text(stringResource(gradientShapeLabelRes(option))) },
                            )
                        }
                    }
                    if (hardBands) {
                        Text(
                            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_hard_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_easing),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        ) {
                            GradientEasing.entries.forEach { option ->
                                PressFilterChip(
                                    selected = easing == option,
                                    onClick = { editor.updateLibrary { it.withGradientEasing(palette.id, option) } },
                                    label = { Text(stringResource(gradientEasingLabelRes(option))) },
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_dither),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_dither_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            PressFilterChip(
                                selected = dither,
                                onClick = { editor.updateLibrary { it.withGradientDither(palette.id, !dither) } },
                                label = {
                                    Text(stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_dither))
                                },
                            )
                        }
                    }
                }
                LunoTextSlider(
                    value = grainDraft,
                    onValueChange = { grainDraft = it },
                    onValueChangeFinished = {
                        editor.updateLibrary { it.withGradientGrain(palette.id, grainDraft.roundToInt()) }
                    },
                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_grain),
                    shape = CapsuleShape,
                    valueDisplay = { "${it.roundToInt()}%" },
                    valueRange = 0f..100f,
                )
                LunoTextSlider(
                    value = grainSizeDraft,
                    onValueChange = { grainSizeDraft = it },
                    onValueChangeFinished = {
                        editor.updateLibrary { it.withGradientGrainSize(palette.id, grainSizeDraft.roundToInt()) }
                    },
                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_grain_size),
                    shape = CapsuleShape,
                    valueDisplay = { "${it.roundToInt()}px" },
                    valueRange = GradientGrainSizeMin.toFloat()..GradientGrainSizeMax.toFloat(),
                    steps = GradientGrainSizeMax - GradientGrainSizeMin - 1,
                )
                LunoTextSlider(
                    value = grainContrastDraft,
                    onValueChange = { grainContrastDraft = it },
                    onValueChangeFinished = {
                        editor.updateLibrary {
                            it.withGradientGrainContrast(palette.id, grainContrastDraft.roundToInt())
                        }
                    },
                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_grain_contrast),
                    shape = CapsuleShape,
                    valueDisplay = { "${it.roundToInt()}%" },
                    valueRange = 0f..GradientGrainContrastMax.toFloat(),
                )
                if (colors.size > 1 && (shape == GradientShape.Linear || shape == GradientShape.Mirror)) {
                    LunoTextSlider(
                        value = angleDraft,
                        onValueChange = { angleDraft = it },
                        onValueChangeFinished = {
                            editor.updateLibrary { it.withGradientAngle(palette.id, angleDraft.roundToInt()) }
                        },
                        text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_angle),
                        shape = CapsuleShape,
                        valueDisplay = { "${it.roundToInt()}°" },
                        valueRange = 0f..359f,
                    )
                }
            }
        }
    }
}

/** 整套页：等高分横带，HEX 居中。 */
@Composable
private fun AllColorsPage(
    colors: List<Int>,
    grain: Int,
    grainSize: Int,
    grainContrast: Int,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        colors.forEach { argb ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(argb))
                    .grainOverlay(grain, grainSize = grainSize, grainContrast = grainContrast),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "#%06X".format(argb and 0xFFFFFF),
                    color = contentColorFor(argb),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

/** 单色页：整屏铺该色 + HEX / RGB。 */
@Composable
private fun SingleColorPage(
    argb: Int,
    grain: Int,
    grainSize: Int,
    grainContrast: Int,
) {
    val textColor = contentColorFor(argb)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(argb))
            .grainOverlay(grain, grainSize = grainSize, grainContrast = grainContrast),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "#%06X".format(argb and 0xFFFFFF),
                color = textColor,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = "RGB  ${(argb ushr 16) and 0xFF}  ${(argb ushr 8) and 0xFF}  ${argb and 0xFF}",
                color = textColor.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** 渐变页：整屏按调色板全部颜色 + 当前角度 / 形状 / 缓动铺开，可叠颗粒 / 防色带。 */
@Composable
private fun GradientPage(
    colors: List<Int>,
    angle: Int,
    shape: GradientShape,
    mode: GradientMode,
    easing: GradientEasing,
    grain: Int,
    grainSize: Int,
    grainContrast: Int,
    dither: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .gradientBackground(colors.map { Color(it) }, angle, shape, mode, easing)
            .grainOverlay(grain, dither, grainSize, grainContrast),
    )
}

@StringRes
private fun gradientShapeLabelRes(shape: GradientShape): Int = when (shape) {
    GradientShape.Linear -> FloatBallR.string.float_ball_capsule_alert_palette_gradient_shape_linear
    GradientShape.Radial -> FloatBallR.string.float_ball_capsule_alert_palette_gradient_shape_radial
    GradientShape.Sweep -> FloatBallR.string.float_ball_capsule_alert_palette_gradient_shape_sweep
    GradientShape.Mirror -> FloatBallR.string.float_ball_capsule_alert_palette_gradient_shape_mirror
}

@StringRes
private fun gradientEasingLabelRes(easing: GradientEasing): Int = when (easing) {
    GradientEasing.Linear -> FloatBallR.string.float_ball_capsule_alert_palette_easing_linear
    GradientEasing.Smooth -> FloatBallR.string.float_ball_capsule_alert_palette_easing_smooth
    GradientEasing.EaseIn -> FloatBallR.string.float_ball_capsule_alert_palette_easing_ease_in
    GradientEasing.EaseOut -> FloatBallR.string.float_ball_capsule_alert_palette_easing_ease_out
}

/** 底部色点指示：点哪个跳哪页；渐变页用迷你渐变点区分。 */
@Composable
private fun PageDots(
    pages: List<PalettePage>,
    colors: List<Int>,
    current: Int,
    onClick: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(CapsuleShape)
            .background(floatingSurfaceColor())
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = CardInnerSpacing, vertical = FilterRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(PaletteColorGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        pages.forEachIndexed { index, page ->
            Box(
                modifier = Modifier
                    .size(PalettePagerDotTouchSize)
                    .pressClickable(onClick = { onClick(index) }),
                contentAlignment = Alignment.Center,
            ) {
                val dot = Modifier
                    .size(
                        if (index == current) {
                            PalettePagerDotSelectedSize
                        } else {
                            PalettePagerDotSize
                        },
                    )
                    .clip(CircleShape)
                when (page) {
                    PalettePage.All -> Box(dot.background(Color(colors.first())))

                    PalettePage.Gradient -> Box(
                        if (colors.size > 1) {
                            dot.background(Brush.linearGradient(colors.map { Color(it) }))
                        } else {
                            dot.background(Color(colors.first()))
                        },
                    )

                    is PalettePage.Single -> Box(
                        dot.background(Color(colors.getOrElse(page.index) { colors.first() })),
                    )
                }
            }
        }
    }
}
