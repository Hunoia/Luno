package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.AlertPalette
import hunoia.luno.config.model.BuiltinAlertPalettes
import hunoia.luno.config.model.PaletteCategory
import hunoia.luno.config.model.categoryOf
import hunoia.luno.config.model.toggleFavoritePalette
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.LunoSearchField
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.launch
import java.util.UUID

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
 * 到达提示·调色板库：搜索 + 分类筛选 + 单列大卡（photoo 同款）。
 *
 * 卡片只放收藏 / 分享；点卡进查看页（编辑、删除、设为主题都在查看页），新建走底栏
 * 「空白新建 / 从照片」两个入口。
 */
@Composable
fun AlertPaletteManagerScreen(
    onBack: () -> Unit,
    onViewPalette: (String) -> Unit,
    onPhotoPalette: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val editor = rememberAlertEditor()
    var creating by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PaletteFilter.All) }
    var exportTarget by remember { mutableStateOf<AlertPalette?>(null) }
    val defaultName = stringResource(R.string.float_ball_capsule_alert_palette_default_name)
    val duplicatedHint = stringResource(R.string.float_ball_capsule_alert_palette_duplicate_done)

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
            showToast(duplicatedHint)
            creating = false
            onViewPalette(newPalette.id)
        }
    }

    fun toggleFavorite(palette: AlertPalette) {
        scope.launch {
            persistLibraryNow { it.toggleFavoritePalette(palette.id) }
            editor.refresh()
            TuneConfig.syncActionSnapshot()
        }
    }

    val categoryLabels = mapOf(
        PaletteFilter.Terminal to stringResource(R.string.float_ball_capsule_alert_palette_category_terminal),
        PaletteFilter.ChineseTraditional to stringResource(R.string.float_ball_capsule_alert_palette_category_chinese),
        PaletteFilter.Museum to stringResource(R.string.float_ball_capsule_alert_palette_category_museum),
        PaletteFilter.Nature to stringResource(R.string.float_ball_capsule_alert_palette_category_nature),
        PaletteFilter.Mood to stringResource(R.string.float_ball_capsule_alert_palette_category_mood),
        PaletteFilter.Rainbow to stringResource(R.string.float_ball_capsule_alert_palette_category_rainbow),
    )
    val customLabel = stringResource(R.string.float_ball_capsule_alert_palette_custom)

    fun categoryLabel(palette: AlertPalette): String = when (categoryOf(palette)) {
        PaletteCategory.Terminal -> categoryLabels.getValue(PaletteFilter.Terminal)
        PaletteCategory.ChineseTraditional -> categoryLabels.getValue(PaletteFilter.ChineseTraditional)
        PaletteCategory.Museum -> categoryLabels.getValue(PaletteFilter.Museum)
        PaletteCategory.Nature -> categoryLabels.getValue(PaletteFilter.Nature)
        PaletteCategory.Mood -> categoryLabels.getValue(PaletteFilter.Mood)
        PaletteCategory.Rainbow -> categoryLabels.getValue(PaletteFilter.Rainbow)
        PaletteCategory.Custom -> customLabel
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
            categoryLabel(palette).contains(text, ignoreCase = true)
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
                add(LibraryEntry.Header(stringResource(R.string.float_ball_capsule_alert_palette_custom)))
                custom.forEach { add(LibraryEntry.Palette(it)) }
            }
            if (builtin.isNotEmpty()) {
                add(LibraryEntry.Header(stringResource(R.string.float_ball_capsule_alert_palette_builtin)))
                builtin.forEach { add(LibraryEntry.Palette(it)) }
            }
        } else {
            ordered.forEach { add(LibraryEntry.Palette(it)) }
        }
    }

    LunoPage(
        title = stringResource(R.string.float_ball_capsule_alert_palette_manage),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = ::createNew,
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.float_ball_capsule_alert_palette_new),
                )
                LunoActionBarItem(
                    onClick = onPhotoPalette,
                    icon = Icons.Default.Image,
                    contentDescription = stringResource(R.string.float_ball_capsule_alert_palette_from_photo),
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "search") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(MinInteractiveSize)
                            .clip(CapsuleShape)
                            .background(trackSurfaceColor()),
                    ) {
                        LunoSearchField(
                            query = query,
                            onQueryChange = { query = it },
                            placeholder = stringResource(R.string.float_ball_capsule_alert_palette_search),
                            modifier = Modifier.fillMaxHeight(),
                        )
                    }
                }
                item(key = "filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        items(PaletteFilter.entries.toList(), key = { it.name }) { option ->
                            PressFilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = {
                                    Text(
                                        when (option) {
                                            PaletteFilter.All -> stringResource(R.string.float_ball_capsule_alert_palette_filter_all)
                                            PaletteFilter.Favorites -> stringResource(R.string.float_ball_capsule_alert_palette_filter_favorites)
                                            PaletteFilter.Recent -> stringResource(R.string.float_ball_capsule_alert_palette_filter_recent)
                                            PaletteFilter.Custom -> stringResource(R.string.float_ball_capsule_alert_palette_custom)
                                            PaletteFilter.Terminal -> categoryLabels.getValue(PaletteFilter.Terminal)
                                            PaletteFilter.ChineseTraditional -> categoryLabels.getValue(PaletteFilter.ChineseTraditional)
                                            PaletteFilter.Museum -> categoryLabels.getValue(PaletteFilter.Museum)
                                            PaletteFilter.Nature -> categoryLabels.getValue(PaletteFilter.Nature)
                                            PaletteFilter.Mood -> categoryLabels.getValue(PaletteFilter.Mood)
                                            PaletteFilter.Rainbow -> categoryLabels.getValue(PaletteFilter.Rainbow)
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
                            text = stringResource(R.string.float_ball_capsule_alert_palette_empty_search),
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
                            PaletteCard(
                                palette = palette,
                                subtitle = if (palette.rainbow) {
                                    categoryLabel(palette)
                                } else {
                                    "${categoryLabel(palette)} · ${paletteNameSubtitle(palette)}"
                                },
                                trailing = {
                                    androidx.compose.foundation.layout.Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                                    ) {
                                        PaletteFavoriteButton(
                                            favorite = palette.id in library.favoritePaletteIds,
                                            onClick = { toggleFavorite(palette) },
                                        )
                                        PressIconButton(onClick = { exportTarget = palette }) {
                                            Icon(
                                                imageVector = Icons.Default.Share,
                                                contentDescription = stringResource(
                                                    R.string.float_ball_capsule_alert_palette_export_title,
                                                ),
                                            )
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
}

/** 卡片副信息：N 色 + 模式（彩虹不数色）。 */
@Composable
private fun paletteNameSubtitle(palette: AlertPalette): String {
    if (palette.rainbow) return stringResource(R.string.float_ball_capsule_alert_palette_category_rainbow)
    val mode = if (palette.hardBands) {
        stringResource(R.string.float_ball_capsule_alert_palette_hard_bands)
    } else {
        stringResource(R.string.float_ball_capsule_alert_palette_gradient)
    }
    val count = stringResource(
        R.string.float_ball_capsule_alert_palette_color_count,
        palette.colors.size,
    )
    return "$count · $mode"
}

/** 空白新建的 5 色默认（比原来 3 色更接近一套完整色卡）。 */
private val DefaultPaletteColors = listOf(
    0xFFE53935.toInt(),
    0xFFFB8C00.toInt(),
    0xFFFDD835.toInt(),
    0xFF43A047.toInt(),
    0xFF1E88E5.toInt(),
)
