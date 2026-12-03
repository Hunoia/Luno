package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import hunoia.luno.config.model.AlertLimits
import hunoia.luno.config.model.BuiltinAlertPalettes
import hunoia.luno.config.model.PaletteCategory
import hunoia.luno.config.model.categoryOf
import hunoia.luno.config.model.gradientAngleOf
import hunoia.luno.config.model.rainbowRing
import hunoia.luno.config.model.removePalette
import hunoia.luno.config.model.toggleFavoritePalette
import hunoia.luno.config.model.withGradientAngle
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.input.LunoTextSlider
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.PaletteColorGap
import hunoia.luno.ui.theme.PalettePagerDotSelectedSize
import hunoia.luno.ui.theme.PalettePagerDotSize
import hunoia.luno.ui.theme.PalettePagerDotTouchSize
import hunoia.luno.ui.theme.floatingSurfaceColor
import hunoia.luno.ui.theme.gradientBackground
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

/**
 * 调色板查看页（photoo 同款全屏 pager）：第 1 页整套色带，之后渐变页 + 每种颜色一页整屏铺色；
 * 文字按底色亮度自动黑 / 白。顶栏浮层只做返回与标题，动作在底部胶囊。
 *
 * 分享导出当前页：整套 → 等高分横带卡，渐变 → 同角度渐变卡，单色 → 整屏单色卡。
 * 彩虹只有一页渐变（角度同样可调）。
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

    LaunchedEffect(paletteId, palette) {
        if (palette == null) onBack()
    }
    if (palette == null) return

    val colors = if (palette.rainbow) {
        palette.rainbowRing().take(AlertLimits.MaxPaletteColors)
    } else {
        palette.colors.take(AlertLimits.MaxPaletteColors).ifEmpty { listOf(0xFF9E9E9E.toInt()) }
    }
    val pages = remember(colors, palette.rainbow) {
        buildList {
            if (!palette.rainbow && colors.size > 1) add(PalettePage.All)
            if (colors.size > 1) add(PalettePage.Gradient)
            if (!palette.rainbow) colors.indices.forEach { add(PalettePage.Single(it)) }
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
        if (categoryOf(palette) == PaletteCategory.Custom) {
            onEdit(palette.id)
            return
        }
        scope.launch {
            val copy = palette.copy(
                id = "custom_${UUID.randomUUID()}",
                name = palette.name,
            )
            persistLibraryNow { it.copy(palettes = it.palettes + copy) }
            TuneConfig.syncActionSnapshot()
            editor.refresh()
            onEdit(copy.id)
        }
    }

    LunoPage(
        title = palette.name,
        onBack = onBack,
        postfixTitle = {
            Text(
                text = if (palette.rainbow) {
                    stringResource(R.string.float_ball_capsule_alert_palette_category_rainbow)
                } else {
                    "${stringResource(R.string.float_ball_capsule_alert_palette_color_count, colors.size)} · ${
                        stringResource(
                            if (palette.hardBands) {
                                R.string.float_ball_capsule_alert_palette_hard_bands
                            } else {
                                R.string.float_ball_capsule_alert_palette_gradient
                            },
                        )
                    }"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        raw {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    when (val page = pages.getOrNull(index)) {
                        PalettePage.All -> AllColorsPage(colors)

                        PalettePage.Gradient -> GradientPage(
                            colors = colors,
                            angle = angleDraft.roundToInt(),
                        )

                        is PalettePage.Single -> SingleColorPage(
                            colors.getOrElse(page.index) { colors.first() },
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
                    if (currentPage == PalettePage.Gradient && colors.size > 1) {
                        LunoTextSlider(
                            value = angleDraft,
                            onValueChange = { angleDraft = it },
                            onValueChangeFinished = {
                                editor.updateLibrary {
                                    it.withGradientAngle(palette.id, angleDraft.roundToInt())
                                }
                            },
                            text = stringResource(R.string.float_ball_capsule_alert_palette_gradient_angle),
                            shape = CapsuleShape,
                            valueDisplay = { "${it.roundToInt()}°" },
                            valueRange = 0f..359f,
                        )
                    }
                    if (pages.size > 1) {
                        PageDots(
                            pages = pages,
                            colors = colors,
                            current = current,
                            onClick = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CapsuleShape)
                            .background(floatingSurfaceColor())
                            .padding(horizontal = CardInnerSpacing, vertical = FilterRowVerticalPadding),
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PressIconButton(onClick = ::toggleFavorite) {
                            Icon(
                                imageVector = if (palette.id in editor.library.favoritePaletteIds) {
                                    LunoIcons.Star.vector
                                } else {
                                    LunoIcons.StarBorder.vector
                                },
                                contentDescription = stringResource(
                                    if (palette.id in editor.library.favoritePaletteIds) {
                                        R.string.float_ball_capsule_alert_palette_unfavorite
                                    } else {
                                        R.string.float_ball_capsule_alert_palette_favorite
                                    },
                                ),
                            )
                        }
                        PressIconButton(onClick = ::shareCurrent) {
                            Icon(
                                imageVector = LunoIcons.Share.vector,
                                contentDescription = stringResource(
                                    R.string.float_ball_capsule_alert_palette_export_title,
                                ),
                            )
                        }
                        PressIconButton(onClick = ::edit) {
                            Icon(
                                imageVector = LunoIcons.Edit.vector,
                                contentDescription = stringResource(
                                    if (categoryOf(palette) == PaletteCategory.Custom) {
                                        R.string.float_ball_capsule_alert_palette_edit
                                    } else {
                                        R.string.float_ball_capsule_alert_palette_duplicate
                                    },
                                ),
                            )
                        }
                        if (!palette.rainbow) {
                            PressIconButton(onClick = { onSetTheme(palette.id) }) {
                                Icon(
                                    imageVector = LunoIcons.Palette.vector,
                                    contentDescription = stringResource(
                                        R.string.float_ball_capsule_alert_palette_set_theme,
                                    ),
                                )
                            }
                        }
                        if (categoryOf(palette) == PaletteCategory.Custom) {
                            PressIconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(
                                    imageVector = LunoIcons.Delete.vector,
                                    contentDescription = stringResource(
                                        R.string.float_ball_capsule_alert_palette_delete,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = stringResource(
                R.string.float_ball_capsule_alert_palette_delete_confirm_title,
                palette.name,
            ),
            text = stringResource(R.string.float_ball_capsule_alert_palette_delete_subtitle),
            confirmLabel = stringResource(R.string.float_ball_capsule_alert_palette_delete_confirm),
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
            onDismiss = { exportPage = null },
        )
    }
}

/** 整套页：等高分横带，HEX 居中。 */
@Composable
private fun AllColorsPage(colors: List<Int>) {
    Column(modifier = Modifier.fillMaxSize()) {
        colors.forEach { argb ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(argb)),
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
private fun SingleColorPage(argb: Int) {
    val textColor = contentColorFor(argb)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(argb)),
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

/** 渐变页：整屏按调色板全部颜色 + 当前角度铺开，滑杆在页面底部浮动。 */
@Composable
private fun GradientPage(
    colors: List<Int>,
    angle: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .gradientBackground(colors.map { Color(it) }, angle),
    )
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
