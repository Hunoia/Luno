package hunoia.luno.ui.settings.action

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.BuildConfig
import hunoia.luno.R
import hunoia.luno.config.model.HomeDockTabs
import hunoia.luno.config.model.HomeFeatureBar
import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.ListStyle
import hunoia.luno.config.model.MotionSpeed
import hunoia.luno.config.model.MotionTuningSettings
import hunoia.luno.config.model.OverscrollPageSettings
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.appearance.IconPackId
import hunoia.luno.config.model.appearance.LayerColorSetting
import hunoia.luno.config.model.appearance.ThemeContrast
import hunoia.luno.config.model.appearance.ThemeMode
import hunoia.luno.config.model.appearance.ThemePaletteSetting
import hunoia.luno.config.model.appearance.ThemeVariant
import hunoia.luno.config.model.appearance.UiAppearancePresets
import hunoia.luno.config.model.appearance.UiAppearanceSettings
import hunoia.luno.config.model.appearance.layerColorsFor
import hunoia.luno.config.model.appearance.withLayerColors
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.floatball.settings.alert.AlertPaletteRow
import hunoia.luno.ui.component.MotionTuningPreview
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ColorSelection
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.SheetDetent
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.home.contentDescriptionRes
import hunoia.luno.ui.home.toMainTab
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContainerLayer
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.LocalDarkTheme
import hunoia.luno.ui.theme.LunoPaletteScheme
import hunoia.luno.ui.theme.PaletteDotSize
import hunoia.luno.ui.theme.PaletteDotSpacing
import hunoia.luno.ui.theme.PaletteDotTouchSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SliderInnerPadding
import hunoia.luno.ui.theme.SliderRowMinHeight
import hunoia.luno.ui.theme.UiAppearance
import hunoia.luno.ui.theme.defaultThemeKey
import hunoia.luno.ui.theme.layerColor
import hunoia.luno.ui.theme.settingOf
import hunoia.luno.ui.theme.toProfile
import hunoia.luno.ui.theme.withLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 外观设置页：主题、背景、颜色、形状、模糊、动效、图标与主页个性化。
 *
 * 单页按**用户先看到的东西**排序：颜色 → 形状与布局 → 模糊与动效 → 图标 → 主页。
 * 圆角与模糊这两组纯 dropdown / 滑杆收进 sheet；主题、背景、容器色阶会再打开
 * 调色板 / 取色器 sheet，按 §3.2「一屏一个弹层」留在页面内联。
 *
 * 恢复默认拆成「视觉」与「主页与图标」两项，避免一次误触清掉图标包 / 桌面图标等
 * 重配成本高的内容；两项都走顶栏 overflow + 二次确认。
 */
@Composable
fun AppearanceSettingsScreen(
    onBack: () -> Unit,
    onInspectPalette: (String) -> Unit = {},
    onNavToAppIconPack: () -> Unit = {},
    onNavToLauncherIcon: () -> Unit = {},
    onNavToHomeDock: () -> Unit = {},
    onNavToHomeFeature: () -> Unit = {},
    onNavToOverscrollPage: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val advanced by TuneConfig.advanced
        .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val ui = advanced.ui
    val menuState = rememberLunoMenuState()
    var openSheet by remember { mutableStateOf<AppearanceSheet?>(null) }
    var resetTarget by remember { mutableStateOf<AppearanceReset?>(null) }

    fun updateMotion(transform: (MotionTuningSettings) -> MotionTuningSettings) {
        scope.launch {
            TuneConfig.updateAdvanced { it.copy(motion = transform(it.motion)) }
        }
    }

    fun updateUi(transform: (UiAppearanceSettings) -> UiAppearanceSettings) {
        scope.launch {
            TuneConfig.updateAdvanced { it.copy(ui = transform(it.ui)) }
        }
    }

    fun openGallery() {
        // 画廊 Activity 只在 debug 变体（app/src/debug）里，release 主源集看不见这个类：
        // 反射拿，拿不到就不跳（外层 BuildConfig.DEBUG 已挡）。
        runCatching {
            Class.forName("hunoia.luno.ui.theme.DesignGalleryActivity")
        }.getOrNull()?.let { clazz ->
            context.startActivity(
                Intent(context, clazz).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** 视觉默认：保留图标包 / 应用图标覆盖 / 桌面图标，避免一次误触把重配成本最高的内容清掉。 */
    fun resetVisual() {
        scope.launch {
            val oldImage = TuneConfig.latestAdvanced().ui.background.imagePath
            TuneConfig.updateAdvanced { current ->
                val defaults = UiAppearanceSettings()
                current.copy(
                    listStyle = ListStyle.Segmented,
                    listDividerVisible = true,
                    motion = MotionTuningSettings(),
                    ui = defaults.copy(
                        iconPack = current.ui.iconPack,
                        appIconPack = current.ui.appIconPack,
                        launcherIcon = current.ui.launcherIcon,
                    ),
                )
            }
            if (oldImage != null) {
                withContext(Dispatchers.IO) { PageBackgroundFiles.delete(oldImage) }
            }
        }
    }

    /** 主页与图标默认：只动主页编排和图标三件套，不动颜色 / 形状 / 模糊 / 间距 / 列表 / 动效。 */
    fun resetHomeAndIcons() {
        scope.launch {
            val defaults = UiAppearanceSettings()
            TuneConfig.updateAdvanced { current ->
                current.copy(
                    homeTab = HomeTab.Home,
                    homeDockTabs = HomeDockTabs(),
                    homeFeatureBar = HomeFeatureBar(),
                    overscrollPage = OverscrollPageSettings(),
                    ui = current.ui.copy(
                        iconPack = defaults.iconPack,
                        appIconPack = defaults.appIconPack,
                        launcherIcon = defaults.launcherIcon,
                    ),
                )
            }
        }
    }

    LunoPage(
        title = stringResource(R.string.action_settings_appearance_group),
        onBack = onBack,
        actions = {
            LunoMenuIconButton(
                state = menuState,
                icon = LunoIcons.MoreVert,
                contentDescription = stringResource(R.string.common_more),
            )
            LunoDropdownMenu(state = menuState) {
                LunoDropdownMenuItem(
                    text = stringResource(R.string.appearance_reset_visual),
                    leadingIcon = { Icon(LunoIcons.Restore.vector, contentDescription = null) },
                    isError = true,
                    onClick = { resetTarget = AppearanceReset.Visual },
                )
                LunoDropdownMenuItem(
                    text = stringResource(R.string.appearance_reset_home_icon),
                    leadingIcon = { Icon(LunoIcons.Restore.vector, contentDescription = null) },
                    isError = true,
                    onClick = { resetTarget = AppearanceReset.HomeAndIcons },
                )
                if (BuildConfig.DEBUG) {
                    LunoDropdownMenuItem(
                        text = stringResource(R.string.settings_debug_gallery),
                        leadingIcon = { Icon(LunoIcons.Palette.vector, contentDescription = null) },
                        onClick = ::openGallery,
                    )
                }
            }
        },
        dialogs = {
            val target = resetTarget
            if (target != null) {
                ConfirmDialog(
                    title = stringResource(target.titleRes),
                    text = stringResource(target.textRes),
                    destructive = true,
                    onDismissRequest = { resetTarget = null },
                    onConfirm = {
                        when (target) {
                            AppearanceReset.Visual -> resetVisual()
                            AppearanceReset.HomeAndIcons -> resetHomeAndIcons()
                        }
                        resetTarget = null
                    },
                )
            }
        },
        sheets = {
            when (openSheet) {
                AppearanceSheet.Shape -> LunoSheet(
                    onDismissRequest = { openSheet = null },
                    title = stringResource(R.string.appearance_group_shape),
                    initialDetent = SheetDetent.Large,
                    actions = {
                        LunoIconButton(
                            icon = LunoIcons.Restore,
                            contentDescription = stringResource(R.string.appearance_reset_group),
                            onClick = { updateUi { it.resetShapeDefaults() } },
                        )
                    },
                ) {
                    ShapeSheetContent(ui = ui, onChange = { next -> updateUi { next } })
                }

                AppearanceSheet.Blur -> LunoSheet(
                    onDismissRequest = { openSheet = null },
                    title = stringResource(R.string.appearance_group_blur),
                    actions = {
                        LunoIconButton(
                            icon = LunoIcons.Restore,
                            contentDescription = stringResource(R.string.appearance_reset_group),
                            onClick = { updateUi { it.resetBlurDefaults() } },
                        )
                    },
                ) {
                    BlurSheetContent(ui = ui, onChange = { next -> updateUi { next } })
                }

                null -> Unit
            }
        },
    ) {
        list {
            block {
                ThemeSection(
                    ui = ui,
                    onChange = { next -> updateUi { next } },
                    onInspectPalette = onInspectPalette,
                )
            }
            block {
                PageBackgroundSection(
                    ui = ui,
                    onChange = { next -> updateUi { next } },
                    onInspectPalette = onInspectPalette,
                )
            }
            block {
                LayerColorsSection(ui = ui, onChange = { next -> updateUi { next } })
            }
            section(title = stringResource(R.string.appearance_group_shape_layout)) {
                row(
                    title = stringResource(R.string.appearance_group_shape),
                    subtitle = stringResource(
                        R.string.appearance_shape_summary,
                        ui.list.radiusDp,
                        ui.sheet.radiusDp,
                    ),
                    icon = LunoIcons.CropSquare,
                    onClick = { openSheet = AppearanceSheet.Shape },
                )
                dropdownRow(
                    title = stringResource(R.string.appearance_page_gutter),
                    options = UiAppearancePresets.PageGutter.map {
                        stringResource(R.string.appearance_radius_value, it)
                    },
                    selectedIndex = UiAppearancePresets.PageGutter
                        .indexOf(ui.spacing.pageGutterDp)
                        .coerceAtLeast(0),
                    onSelect = { index ->
                        updateUi {
                            it.copy(
                                spacing = it.spacing.copy(
                                    pageGutterDp = UiAppearancePresets.PageGutter[index],
                                ),
                            )
                        }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.appearance_list_spacing),
                    options = UiAppearancePresets.ListSpacing.map {
                        stringResource(R.string.appearance_radius_value, it)
                    },
                    selectedIndex = UiAppearancePresets.ListSpacing
                        .indexOf(ui.spacing.listSpacingDp)
                        .coerceAtLeast(0),
                    onSelect = { index ->
                        updateUi {
                            it.copy(
                                spacing = it.spacing.copy(
                                    listSpacingDp = UiAppearancePresets.ListSpacing[index],
                                ),
                            )
                        }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.action_settings_list_style),
                    options = listOf(
                        stringResource(R.string.list_style_segmented),
                        stringResource(R.string.list_style_card_divided),
                    ),
                    selectedIndex = advanced.listStyle.ordinal,
                    onSelect = { index ->
                        scope.launch {
                            TuneConfig.updateAdvanced { it.copy(listStyle = ListStyle.entries[index]) }
                        }
                    },
                )
                // 仅大卡分割线风格下才有「是否画行间分割线」这一项。
                if (advanced.listStyle == ListStyle.CardDivided) {
                    switchRow(
                        title = stringResource(R.string.list_style_show_divider),
                        checked = advanced.listDividerVisible,
                        onCheckedChange = { visible ->
                            scope.launch {
                                TuneConfig.updateAdvanced { it.copy(listDividerVisible = visible) }
                            }
                        },
                    )
                }
            }
            section(title = stringResource(R.string.appearance_group_effects)) {
                row(
                    title = stringResource(R.string.appearance_group_blur),
                    subtitle = stringResource(
                        R.string.appearance_blur_summary,
                        ui.topBarBlur.blurDp,
                        ui.floatingBlur.blurDp,
                    ),
                    icon = LunoIcons.BlurOn,
                    onClick = { openSheet = AppearanceSheet.Blur },
                )
                dropdownRow(
                    title = stringResource(R.string.motion_panel_speed),
                    options = motionSpeedOptions(),
                    selectedIndex = advanced.motion.panel.ordinal,
                    onSelect = { index ->
                        updateMotion { it.copy(panel = MotionSpeed.entries[index]) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.motion_overlay_speed),
                    options = motionSpeedOptions(),
                    selectedIndex = advanced.motion.overlay.ordinal,
                    onSelect = { index ->
                        updateMotion { it.copy(overlay = MotionSpeed.entries[index]) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.motion_floating_speed),
                    options = motionSpeedOptions(),
                    selectedIndex = advanced.motion.floating.ordinal,
                    onSelect = { index ->
                        updateMotion { it.copy(floating = MotionSpeed.entries[index]) }
                    },
                )
            }
            block {
                MotionTuningPreview(profile = advanced.motion.toProfile())
            }
            section(title = stringResource(R.string.appearance_group_icon)) {
                dropdownRow(
                    title = stringResource(R.string.appearance_icon_pack),
                    subtitle = stringResource(R.string.appearance_icon_pack_hint),
                    options = iconPackLabels(),
                    selectedIndex = ui.iconPack.ordinal,
                    onSelect = { index ->
                        updateUi { it.copy(iconPack = IconPackId.entries[index]) }
                    },
                )
                row(
                    title = stringResource(R.string.appearance_app_icon_pack),
                    subtitle = stringResource(R.string.appearance_app_icon_pack_hint),
                    icon = LunoIcons.Apps,
                    onClick = onNavToAppIconPack,
                )
                row(
                    title = stringResource(R.string.appearance_launcher_icon),
                    subtitle = stringResource(R.string.appearance_launcher_icon_hint),
                    icon = LunoIcons.AppShortcut,
                    onClick = onNavToLauncherIcon,
                )
            }
            section(title = stringResource(R.string.appearance_group_home)) {
                dropdownRow(
                    title = stringResource(R.string.appearance_home_tab),
                    subtitle = stringResource(R.string.appearance_home_tab_hint),
                    options = HomeTab.entries.map {
                        stringResource(it.toMainTab().contentDescriptionRes)
                    },
                    selectedIndex = advanced.homeTab.ordinal,
                    onSelect = { index ->
                        scope.launch {
                            TuneConfig.updateAdvanced { it.copy(homeTab = HomeTab.entries[index]) }
                        }
                    },
                )
                row(
                    title = stringResource(R.string.dock_arrangement_title),
                    subtitle = stringResource(R.string.dock_arrangement_entry_hint),
                    icon = LunoIcons.Dashboard,
                    onClick = onNavToHomeDock,
                )
                row(
                    title = stringResource(R.string.home_feature_bar_title),
                    subtitle = stringResource(R.string.home_feature_bar_entry_hint),
                    icon = LunoIcons.GridView,
                    onClick = onNavToHomeFeature,
                )
                row(
                    title = stringResource(R.string.overscroll_page_title),
                    subtitle = stringResource(R.string.overscroll_page_entry_hint),
                    icon = LunoIcons.Swipe,
                    onClick = onNavToOverscrollPage,
                )
            }
        }
    }
}

/** 外观页当前打开的 sheet；两者互斥，同一时刻只组合一个。 */
private enum class AppearanceSheet { Shape, Blur }

/** 两个恢复默认入口：标题 / 确认文案随目标切换。 */
private enum class AppearanceReset(val titleRes: Int, val textRes: Int) {
    Visual(R.string.appearance_reset_visual, R.string.appearance_reset_visual_desc),
    HomeAndIcons(R.string.appearance_reset_home_icon, R.string.appearance_reset_home_icon_desc),
}

/** 图标包下拉的显示名：枚举名进配置，界面只给可读标签。顺序与 [IconPackId.entries] 一致。 */
@Composable
private fun iconPackLabels(): List<String> = IconPackId.entries.map { id ->
    stringResource(
        when (id) {
            IconPackId.Material -> R.string.icon_pack_material_filled
            IconPackId.MaterialOutlined -> R.string.icon_pack_material_outlined
            IconPackId.MaterialRounded -> R.string.icon_pack_material_rounded
            IconPackId.MaterialSharp -> R.string.icon_pack_material_sharp
            IconPackId.LucideThin -> R.string.icon_pack_lucide_thin
            IconPackId.Lucide -> R.string.icon_pack_lucide
            IconPackId.LucideBold -> R.string.icon_pack_lucide_bold
            IconPackId.Tabler -> R.string.icon_pack_tabler
        },
    )
}

/**
 * 主题色：跟随系统动态取色，或选一套内置 / 自定义色板。
 *
 * 色板选择统一走到达提示的 [AlertPaletteRow] sheet（跟随系统 = 「跟随」卡语义）；
 * 色板只存 id，定义仍在到达提示素材库。Palette 模式下可继续调：主色（取色板第几色
 * 作 seed）、M3 风格与对比度，全部即时生效，不需要额外预览按钮。
 * 彩虹色板没有单一 seed，不进主题选择器。
 */
@Composable
private fun ThemeSection(
    ui: UiAppearanceSettings,
    onChange: (UiAppearanceSettings) -> Unit,
    onInspectPalette: (String) -> Unit,
) {
    val library = rememberUiThemeLibrary()
    val theme = ui.theme
    val isPalette = theme.mode == ThemeMode.Palette
    group(title = stringResource(R.string.appearance_group_theme)) {
        item { shape ->
            AlertPaletteRow(
                title = stringResource(R.string.appearance_theme_source),
                library = library,
                selectedId = if (isPalette) theme.paletteId else null,
                followLabel = stringResource(R.string.appearance_theme_system),
                shape = shape,
                includeRainbow = false,
                onInspect = onInspectPalette,
                onSelect = { paletteId ->
                    onChange(
                        ui.copy(
                            theme = if (paletteId != null) {
                                ThemePaletteSetting(
                                    mode = ThemeMode.Palette,
                                    paletteId = paletteId,
                                    seedIndex = theme.seedIndex,
                                    variant = theme.variant,
                                    contrast = theme.contrast,
                                )
                            } else {
                                ThemePaletteSetting(
                                    mode = ThemeMode.System,
                                    paletteId = null,
                                    seedIndex = theme.seedIndex,
                                    variant = theme.variant,
                                    contrast = theme.contrast,
                                )
                            },
                        ),
                    )
                },
            )
        }
        if (isPalette) {
            item { shape ->
                ThemeSeedRow(
                    theme = theme,
                    shape = shape,
                    onSeedChange = { seedIndex ->
                        onChange(ui.copy(theme = theme.copy(seedIndex = seedIndex)))
                    },
                )
            }
            dropdownRow(
                title = stringResource(R.string.appearance_theme_variant),
                options = themeVariantLabels(),
                selectedIndex = theme.variant.ordinal,
                onSelect = { index ->
                    onChange(
                        ui.copy(theme = theme.copy(variant = ThemeVariant.entries[index])),
                    )
                },
            )
            dropdownRow(
                title = stringResource(R.string.appearance_theme_contrast),
                options = themeContrastLabels(),
                selectedIndex = theme.contrast.ordinal,
                onSelect = { index ->
                    onChange(
                        ui.copy(theme = theme.copy(contrast = ThemeContrast.entries[index])),
                    )
                },
            )
        }
    }
}

/**
 * 「到达提示素材库」在主题侧的只读投影：库结构（内置 + 自定义调色板）与外观页需要的
 * 只是同一份选择 sheet。定义只有一处（到达提示素材库），这里只组装一份 [AlertLibrary]。
 */
@Composable
internal fun rememberUiThemeLibrary(): AlertLibrary {
    val customPalettes = UiAppearance.customPalettes
    val action by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val library = action.floatBall.notificationCapsule.alertLibrary
    return remember(customPalettes, library.favoritePaletteIds, library.recentPaletteIds) {
        AlertLibrary(
            palettes = customPalettes,
            favoritePaletteIds = library.favoritePaletteIds,
            recentPaletteIds = library.recentPaletteIds,
        )
    }
}

/**
 * Palette 模式下的主色（seed）行：色板每个色一个色点，点哪个哪个就是 seed。
 * 行高与内边距对齐滑杆行同款口径（`SliderRowMinHeight` + `SliderInnerPadding`），
 * 色点尺寸 / 间距复用调色板预览 token。
 */
@Composable
private fun ThemeSeedRow(
    theme: ThemePaletteSetting,
    shape: Shape,
    onSeedChange: (Int) -> Unit,
) {
    val palette = LunoPaletteScheme.resolve(theme)
    val colors = palette?.colors.orEmpty()
    if (colors.isEmpty()) return
    val current = theme.seedIndex.coerceIn(0, colors.lastIndex)
    LunoGroupItem(shape = shape) {
        // 标题与色点上下排：10 色 × 36dp 命中区 + 标题并排会横向溢出，
        // 竖排后色点按 5 列换行（与滑杆行的「标题 + 控件」同一口径）。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SliderRowMinHeight)
                .padding(horizontal = SliderInnerPadding, vertical = ListItemVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Text(
                text = stringResource(R.string.appearance_theme_seed),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            colors.withIndex().chunked(5).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(PaletteDotSpacing)) {
                    rowItems.forEach { (index, argb) ->
                        SeedDot(
                            argb = argb,
                            label = stringResource(R.string.appearance_theme_seed_color, index + 1),
                            selected = index == current,
                            onClick = { onSeedChange(index) },
                        )
                    }
                }
            }
        }
    }
}

/** 主色色点：正圆语义，选中加主题描边（近白色块也能辨出边界）。 */
@Composable
internal fun SeedDot(
    argb: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = Color(argb)
    // 色点是固定尺寸图形（不随字体缩放）：36dp 命中区低于默认 48dp，按 §1 第 6 条判据
    // 下调（外部几何压死——5 列换行、相邻命中区不重叠、色块边界可辨）。
    Box(
        modifier = Modifier
            .size(PaletteDotTouchSize)
            .clip(CircleShape)
            .pressClickable(onClick = onClick, role = Role.RadioButton)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(PaletteDotSize)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) CanvasStrokeWidth else CanvasStrokeWidth / 2,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = CircleShape,
                ),
        )
    }
}

/** M3 风格标签：顺序必须与 `ThemeVariant.entries` 一致（下拉按 ordinal 取）。 */
@Composable
private fun themeVariantLabels(): List<String> = listOf(
    stringResource(R.string.appearance_theme_variant_tonal_spot),
    stringResource(R.string.appearance_theme_variant_vibrant),
    stringResource(R.string.appearance_theme_variant_expressive),
    stringResource(R.string.appearance_theme_variant_neutral),
    stringResource(R.string.appearance_theme_variant_fidelity),
    stringResource(R.string.appearance_theme_variant_content),
    stringResource(R.string.appearance_theme_variant_rainbow),
    stringResource(R.string.appearance_theme_variant_fruit_salad),
    stringResource(R.string.appearance_theme_variant_monochrome),
    stringResource(R.string.appearance_theme_variant_cmf),
)

/** 对比度标签：顺序与 `ThemeContrast.entries` 一致。 */
@Composable
private fun themeContrastLabels(): List<String> = listOf(
    stringResource(R.string.appearance_theme_contrast_standard),
    stringResource(R.string.appearance_theme_contrast_medium),
    stringResource(R.string.appearance_theme_contrast_high),
)

@Composable
private fun motionSpeedOptions(): List<String> = listOf(
    stringResource(R.string.motion_speed_faster),
    stringResource(R.string.motion_speed_standard),
    stringResource(R.string.motion_speed_slower),
    stringResource(R.string.motion_speed_slowest),
)

/**
 * 容器色阶（ui-guidelines §2.2 / §2.5）：5 层（页面 / 卡片 / 抬升 / 轨道 / 次级）各自可
 * 覆盖色源（主题角色或自定义色）；明度偏移只作用于「主题色」档（自定义为精确色）。
 *
 * **亮/暗两份覆盖各自独立**：按当前 AppTheme 的亮暗态只编辑对应的一份（亮色改
 * `layerColors`、暗色改 `layerColorsDark`），色点预览就是当前模式的实际生效色。
 * 选色复用 [ColorPickerBottomSheet]（主题色 / 自定义两档；明度滑杆仅在主题色档显示），
 * 未设置过首次打开预选该层默认映射对应的主题角色（表面 / 中层表面…）。
 * 确定即落盘、实时生效；行尾「重置」恢复该层（当前模式这份）跟随默认。
 */
@Composable
private fun LayerColorsSection(
    ui: UiAppearanceSettings,
    onChange: (UiAppearanceSettings) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 亮色模式下调亮色那份，暗色模式下调暗色那份，两份互不牵连。
    val dark = LocalDarkTheme.current
    val colors = ui.layerColorsFor(dark)
    var editing by remember { mutableStateOf<ContainerLayer?>(null) }
    val layers = listOf(
        ContainerLayer.Page to R.string.appearance_layer_page,
        ContainerLayer.Card to R.string.appearance_layer_card,
        ContainerLayer.Raised to R.string.appearance_layer_raised,
        ContainerLayer.Track to R.string.appearance_layer_track,
        ContainerLayer.Subtle to R.string.appearance_layer_subtle,
    )
    group(
        title = stringResource(R.string.appearance_group_layers),
        subtitle = stringResource(
            if (dark) {
                R.string.appearance_layers_mode_dark
            } else {
                R.string.appearance_layers_mode_light
            },
        ),
    ) {
        layers.forEach { (layer, labelRes) ->
            val setting = colors.settingOf(layer)
            val overridden = setting.spec != null || setting.toneOffset != 0
            val resetCd = stringResource(R.string.appearance_layer_reset_cd)
            val dotCd = stringResource(R.string.appearance_layer_color_cd)
            row(
                title = stringResource(labelRes),
                key = layer.name,
                onClick = { editing = layer },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (overridden) {
                            PressIconButton(
                                onClick = {
                                    onChange(
                                        ui.withLayerColors(
                                            dark,
                                            colors.withLayer(layer, LayerColorSetting()),
                                        ),
                                    )
                                },
                            ) {
                                Icon(
                                    imageVector = LunoIcons.Restore.vector,
                                    contentDescription = resetCd,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(RowIconSize),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(PaletteDotTouchSize)
                                .clip(CircleShape)
                                .background(layerColor(layer, setting))
                                .border(
                                    width = CanvasStrokeWidth,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape,
                                )
                                .semantics { contentDescription = dotCd },
                        )
                    }
                },
            )
        }
    }
    editing?.let { layer ->
        val setting = colors.settingOf(layer)
        // 默认预选该层对应的主题角色：未设置过时首次打开就高亮「表面 / 中层表面…」，
        // 而不是一律落到 Primary。
        val defaultSelection = ColorSelection.Theme(layer.defaultThemeKey())
        var pendingTone by remember(editing) { mutableIntStateOf(setting.toneOffset) }
        ColorPickerBottomSheet(
            onDismissRequest = { editing = null },
            initialSelection = setting.spec?.toInitialSelection(scheme) ?: defaultSelection,
            initialToneOffset = setting.toneOffset,
            onToneOffsetSelected = { pendingTone = it },
            onColorSelected = { selection ->
                val tone = if (selection is ColorSelection.Theme) pendingTone else 0
                // 选中的正是该层默认角色 = 跟随默认（spec 存 null），明度偏移仍按 tone 叠加，
                // 不把层锁死到某个主题角色、也不误点亮重置按钮。
                val spec = if (selection == defaultSelection) {
                    null
                } else {
                    selection.toColorSpec(scheme)
                }
                onChange(
                    ui.withLayerColors(
                        dark,
                        colors.withLayer(layer, LayerColorSetting(spec, tone)),
                    ),
                )
            },
        )
    }
}
