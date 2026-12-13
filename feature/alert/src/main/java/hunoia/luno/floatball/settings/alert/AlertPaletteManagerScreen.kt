package hunoia.luno.floatball.settings.alert

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import dev.chrisbanes.haze.HazeState
import hunoia.luno.bridge.system.PaletteExtractor
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.PaletteCategory
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.BuiltinAlertPalettes
import hunoia.luno.config.model.alert.removePalette
import hunoia.luno.config.model.alert.toggleFavoritePalette
import hunoia.luno.config.model.categoryOf
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.LunoActionBarMenu
import hunoia.luno.ui.component.LunoCapsuleSearch
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.swallowTouches
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.BottomBarPadding
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockMaxWidth
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.MotionSwapIn
import hunoia.luno.ui.theme.PageGutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import hunoia.luno.design.R as DesignR
import hunoia.luno.floatball.R as FloatBallR

/** 调色板库筛选档。 */
private enum class PaletteFilter {
    All,
    Favorites,
    Recent,
    Custom,
    Terminal,
    ChineseTraditional,
    Museum,
    Nature,
    Mood,
    Rainbow,
}

private sealed interface LibraryEntry {
    data class Header(val title: String) : LibraryEntry

    data class Palette(val palette: AlertPalette) : LibraryEntry
}

/**
 * 到达提示·调色板库：底栏搜索 + 分类筛选 + 单列大卡（photoo 同款）。
 *
 * 卡片右侧是「编辑 + 更多菜单」（收藏 / 分享 / 设为主题色 / 删除），点卡进查看页，
 * 新建走底栏加号菜单（空白新建 / 从图片添加 / 从壁纸添加）。后两者直接提取颜色建好调色板并进编辑页。
 */
@Composable
fun AlertPaletteManagerScreen(
    onBack: () -> Unit,
    onViewPalette: (String) -> Unit,
    onEditPalette: (String) -> Unit,
    onSetTheme: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editor = rememberAlertEditor()
    val keyboard = LocalSoftwareKeyboardController.current
    var creating by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(PaletteFilter.All) }
    var exportTarget by remember { mutableStateOf<AlertPalette?>(null) }
    var deleteTarget by remember { mutableStateOf<AlertPalette?>(null) }
    val defaultName = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_default_name)
    val imageName = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_image_name)
    val wallpaperName = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_wallpaper_name)
    val extractFailed = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_extract_failed)
    val wallpaperHint = stringResource(DesignR.string.color_picker_extract_wallpaper_hint)

    fun closeSearch() {
        keyboard?.hide()
        query = ""
        searchExpanded = false
    }
    // 系统返回先收搜索框，不直接退页。
    BackHandler(enabled = searchExpanded) { closeSearch() }

    fun createNew() {
        if (creating) return
        creating = true
        val newPalette = AlertPalette(
            id = "custom_${UUID.randomUUID()}",
            name = defaultName,
            colors = DefaultPaletteColors,
        )
        scope.launch {
            persistLibraryNow { it.copy(palettes = it.palettes + newPalette) }
            TuneConfig.syncActionSnapshot()
            editor.refresh()
            creating = false
            onViewPalette(newPalette.id)
        }
    }

    fun addExtracted(colors: List<Int>, baseName: String) {
        val palette = AlertPalette(
            id = "custom_${UUID.randomUUID()}",
            name = uniquePaletteName(baseName, editor.library.palettes.mapTo(mutableSetOf()) { it.name }),
            colors = colors.take(AlertLimits.MaxPaletteColors),
        )
        scope.launch {
            persistLibraryNow { it.copy(palettes = it.palettes + palette) }
            TuneConfig.syncActionSnapshot()
            editor.refresh()
            onEditPalette(palette.id)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { picked ->
        if (picked == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val colors = withContext(Dispatchers.IO) {
                PaletteExtractor.extractFromUri(context, picked)
            }
            busy = false
            if (colors.isEmpty()) showToast(extractFailed) else addExtracted(colors, imageName)
        }
    }

    fun addFromImage() {
        if (busy) return
        photoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    fun addFromWallpaper() {
        if (busy) return
        // 壁纸直读 Android 14 起必需「所有文件访问」；没有就只提示，不跳转。
        if (!Environment.isExternalStorageManager()) {
            showToast(wallpaperHint)
            return
        }
        busy = true
        scope.launch {
            val colors = withContext(Dispatchers.IO) {
                PaletteExtractor.extractFromWallpaper(context)
            }
            busy = false
            if (colors.isEmpty()) showToast(extractFailed) else addExtracted(colors, wallpaperName)
        }
    }

    fun toggleFavorite(palette: AlertPalette) {
        scope.launch {
            persistLibraryNow { it.toggleFavoritePalette(palette.id) }
            editor.refresh()
            TuneConfig.syncActionSnapshot()
        }
    }

    /** 编辑入口：自定义直接进；内置先复制成自定义再进（与查看页同口径）。 */
    fun editPalette(palette: AlertPalette) {
        scope.launch {
            onEditPalette(editor.paletteEditTargetId(palette))
        }
    }

    fun deletePalette(palette: AlertPalette) {
        scope.launch {
            editor.commitLibrary { it.removePalette(palette.id) }
            clearIndicatorPaletteRefs(palette.id)
        }
    }

    val categoryTexts = PaletteCategory.entries.associateWith {
        stringResource(paletteCategoryLabelRes(it))
    }

    fun matchesFilter(palette: AlertPalette): Boolean = when (filter) {
        PaletteFilter.All -> true
        PaletteFilter.Favorites -> palette.id in editor.library.favoritePaletteIds
        PaletteFilter.Recent -> palette.id in editor.library.recentPaletteIds
        PaletteFilter.Custom -> categoryOf(palette) == PaletteCategory.Custom
        PaletteFilter.Terminal -> categoryOf(palette) == PaletteCategory.Terminal
        PaletteFilter.ChineseTraditional -> categoryOf(palette) == PaletteCategory.ChineseTraditional
        PaletteFilter.Museum -> categoryOf(palette) == PaletteCategory.Museum
        PaletteFilter.Nature -> categoryOf(palette) == PaletteCategory.Nature
        PaletteFilter.Mood -> categoryOf(palette) == PaletteCategory.Mood
        PaletteFilter.Rainbow -> categoryOf(palette) == PaletteCategory.Rainbow
    }

    fun matchesQuery(palette: AlertPalette): Boolean {
        if (query.isBlank()) return true
        val text = query.trim()
        return palette.name.contains(text, ignoreCase = true) ||
            categoryTexts.getValue(categoryOf(palette)).contains(text, ignoreCase = true)
    }

    val library = editor.library
    val custom = library.palettes.filter { matchesFilter(it) && matchesQuery(it) }
    val builtin = BuiltinAlertPalettes.all.filter { matchesFilter(it) && matchesQuery(it) }
    val recentRank = library.recentPaletteIds.withIndex().associate { (index, id) -> id to index }
    val ordered = (custom + builtin)
        .let { if (filter == PaletteFilter.Recent) it.sortedBy { palette -> recentRank[palette.id] ?: Int.MAX_VALUE } else it }
    val entries = buildList {
        if (filter == PaletteFilter.All) {
            if (custom.isNotEmpty()) {
                add(LibraryEntry.Header(stringResource(FloatBallR.string.float_ball_capsule_alert_palette_custom)))
                custom.forEach { add(LibraryEntry.Palette(it)) }
            }
            if (builtin.isNotEmpty()) {
                add(LibraryEntry.Header(stringResource(FloatBallR.string.float_ball_capsule_alert_palette_builtin)))
                builtin.forEach { add(LibraryEntry.Palette(it)) }
            }
        } else {
            ordered.forEach { add(LibraryEntry.Palette(it)) }
        }
    }

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_manage),
        onBack = onBack,
        bottomBar = { hazeState ->
            PaletteLibraryToolbar(
                hazeState = hazeState,
                query = query,
                onQueryChange = { query = it },
                searchExpanded = searchExpanded,
                onToggleSearch = { searchExpanded = true },
                onCancelSearch = ::closeSearch,
                enabled = !busy,
                onCreateBlank = ::createNew,
                onCreateFromImage = ::addFromImage,
                onCreateFromWallpaper = ::addFromWallpaper,
            )
        },
    ) {
        list {
            lazy {
                item(key = "filters") {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = FilterRowVerticalPadding),
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        items(PaletteFilter.entries.toList(), key = { it.name }) { option ->
                            PressFilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = {
                                    Text(
                                        when (option) {
                                            PaletteFilter.All -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_filter_all)
                                            PaletteFilter.Favorites -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_filter_favorites)
                                            PaletteFilter.Recent -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_filter_recent)
                                            PaletteFilter.Custom -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_custom)
                                            PaletteFilter.Terminal -> stringResource(paletteCategoryLabelRes(PaletteCategory.Terminal))
                                            PaletteFilter.ChineseTraditional -> stringResource(paletteCategoryLabelRes(PaletteCategory.ChineseTraditional))
                                            PaletteFilter.Museum -> stringResource(paletteCategoryLabelRes(PaletteCategory.Museum))
                                            PaletteFilter.Nature -> stringResource(paletteCategoryLabelRes(PaletteCategory.Nature))
                                            PaletteFilter.Mood -> stringResource(paletteCategoryLabelRes(PaletteCategory.Mood))
                                            PaletteFilter.Rainbow -> stringResource(paletteCategoryLabelRes(PaletteCategory.Rainbow))
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_empty_search),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = CardInnerSpacing),
                        )
                    }
                }
                items(entries, key = { entry ->
                    when (entry) {
                        is LibraryEntry.Header -> "header_${entry.title}"
                        is LibraryEntry.Palette -> entry.palette.id
                    }
                }) { entry ->
                    when (entry) {
                        is LibraryEntry.Header -> Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = CardInnerSpacing),
                        )

                        is LibraryEntry.Palette -> {
                            val palette = entry.palette
                            val favorite = palette.id in library.favoritePaletteIds
                            val custom = categoryOf(palette) == PaletteCategory.Custom
                            val cardMenu = rememberLunoMenuState()
                            PaletteCard(
                                palette = palette,
                                trailing = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                                    ) {
                                        PressIconButton(onClick = { editPalette(palette) }) {
                                            Icon(
                                                imageVector = LunoIcons.Edit.vector,
                                                contentDescription = stringResource(
                                                    if (custom) {
                                                        FloatBallR.string.float_ball_capsule_alert_palette_edit
                                                    } else {
                                                        FloatBallR.string.float_ball_capsule_alert_palette_duplicate
                                                    },
                                                ),
                                            )
                                        }
                                        Box {
                                            LunoMenuButton(state = cardMenu) {
                                                Icon(
                                                    imageVector = LunoIcons.MoreVert.vector,
                                                    contentDescription = stringResource(
                                                        FloatBallR.string.float_ball_alert_more,
                                                    ),
                                                )
                                            }
                                            LunoDropdownMenu(state = cardMenu) {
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
                                                            imageVector = if (favorite) {
                                                                LunoIcons.Star.vector
                                                            } else {
                                                                LunoIcons.StarBorder.vector
                                                            },
                                                            contentDescription = null,
                                                        )
                                                    },
                                                    onClick = { toggleFavorite(palette) },
                                                )
                                                LunoDropdownMenuItem(
                                                    text = stringResource(
                                                        FloatBallR.string.float_ball_capsule_alert_palette_export_title,
                                                    ),
                                                    leadingIcon = {
                                                        Icon(LunoIcons.Share.vector, contentDescription = null)
                                                    },
                                                    onClick = { exportTarget = palette },
                                                )
                                                if (!palette.rainbow) {
                                                    LunoDropdownMenuItem(
                                                        text = stringResource(
                                                            FloatBallR.string.float_ball_capsule_alert_palette_set_theme,
                                                        ),
                                                        leadingIcon = {
                                                            Icon(LunoIcons.Palette.vector, contentDescription = null)
                                                        },
                                                        onClick = { onSetTheme(palette.id) },
                                                    )
                                                }
                                                if (custom) {
                                                    LunoDropdownMenuItem(
                                                        text = stringResource(
                                                            FloatBallR.string.float_ball_capsule_alert_palette_delete,
                                                        ),
                                                        leadingIcon = {
                                                            Icon(LunoIcons.Delete.vector, contentDescription = null)
                                                        },
                                                        isError = true,
                                                        onClick = { deleteTarget = palette },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                onClick = { onViewPalette(palette.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    exportTarget?.let { palette ->
        PaletteExportSheet(
            palette = palette,
            page = PaletteCardPage.All,
            onDismiss = { exportTarget = null },
        )
    }

    deleteTarget?.let { palette ->
        ConfirmDialog(
            title = stringResource(
                FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm_title,
                palette.name,
            ),
            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_delete_subtitle),
            confirmLabel = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm),
            destructive = true,
            onDismissRequest = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                deletePalette(palette)
            },
        )
    }
}

/**
 * 底栏：常态是「加号菜单 + 搜索」，搜索态换成通栏双模糊胶囊。
 *
 * 搜索层叠在常态层上、视觉 alpha 立即驱动；节点保留到键盘滑完（`searchExpanded || imeVisible`），
 * 输入框不在下滑途中销毁，键盘有完整收起的动画（ui-guidelines §4.3）。
 */
@Composable
private fun PaletteLibraryToolbar(
    hazeState: HazeState,
    query: String,
    onQueryChange: (String) -> Unit,
    searchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    enabled: Boolean,
    onCreateBlank: () -> Unit,
    onCreateFromImage: () -> Unit,
    onCreateFromWallpaper: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(density, imeInsets) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    // 键盘与导航栏取并集：IME 可见时底部 inset 已含导航栏，相加会多顶一截。
    val bottomInsets = WindowInsets.navigationBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    val searchAlpha by animateFloatAsState(
        targetValue = if (searchExpanded) 1f else 0f,
        animationSpec = tween(MotionSwapIn),
        label = "paletteSearchAlpha",
    )

    Box(Modifier.fillMaxWidth()) {
        if (!searchExpanded) {
            LunoActionBar(
                hazeState = hazeState,
                modifier = Modifier.graphicsLayer { alpha = 1f - searchAlpha },
            ) {
                val addMenu = rememberLunoMenuState()
                Box {
                    LunoActionBarMenu(
                        state = addMenu,
                        icon = LunoIcons.Add,
                        contentDescription = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_new),
                        enabled = enabled,
                    )
                    LunoDropdownMenu(state = addMenu) {
                        LunoDropdownMenuItem(
                            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_new),
                            leadingIcon = { Icon(LunoIcons.Add.vector, contentDescription = null) },
                            enabled = enabled,
                            onClick = onCreateBlank,
                        )
                        LunoDropdownMenuItem(
                            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_from_image),
                            leadingIcon = { Icon(LunoIcons.Image.vector, contentDescription = null) },
                            enabled = enabled,
                            onClick = onCreateFromImage,
                        )
                        LunoDropdownMenuItem(
                            text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_from_wallpaper),
                            leadingIcon = { Icon(LunoIcons.Wallpaper.vector, contentDescription = null) },
                            enabled = enabled,
                            onClick = onCreateFromWallpaper,
                        )
                    }
                }
                LunoActionBarItem(
                    onClick = onToggleSearch,
                    icon = LunoIcons.Search,
                    contentDescription = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_search),
                )
            }
        }
        // 搜索层：叠在上层，alpha 立即淡出/淡入；节点保留到键盘滑完再移除。
        if (searchExpanded || imeVisible) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .swallowTouches()
                    .windowInsetsPadding(bottomInsets)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(start = PageGutter, end = PageGutter, bottom = BottomBarPadding)
                    .graphicsLayer { alpha = searchAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LunoCapsuleSearch(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_search),
                    onCancel = onCancelSearch,
                    cancelContentDescription = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_search_collapse,
                    ),
                    hazeState = hazeState,
                    focusRequester = focusRequester,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DockMaxWidth)
                        .height(DockCapsuleHeight),
                )
            }
        }
    }
}

/** 同名调色板追加 (2)(3)…，与照片页 / 导入的避重口径一致。 */
private fun uniquePaletteName(base: String, existing: Set<String>): String {
    if (base !in existing) return base
    var suffix = 2
    while ("$base ($suffix)" in existing) suffix++
    return "$base ($suffix)"
}

/** 空白新建的 5 色默认（比原来 3 色更接近一套完整色卡）。 */
private val DefaultPaletteColors = listOf(
    0xFFE53935.toInt(),
    0xFFFB8C00.toInt(),
    0xFFFDD835.toInt(),
    0xFF43A047.toInt(),
    0xFF1E88E5.toInt(),
)
