package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import hunoia.luno.config.model.NotificationAlertSettings
import hunoia.luno.config.model.PaletteCategory
import hunoia.luno.config.model.alert.AlertFamily
import hunoia.luno.config.model.alert.AlertLayer
import hunoia.luno.config.model.alert.AlertLayerCategory
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertLimit
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.AlertParticleShape
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.AlertRandomPresetId
import hunoia.luno.config.model.alert.ParticleArea
import hunoia.luno.config.model.alert.ParticleHaloStyle
import hunoia.luno.config.model.alert.ParticlePath
import hunoia.luno.config.model.alert.RevealPattern
import hunoia.luno.config.model.alert.category
import hunoia.luno.config.model.alert.recordRecentPalette
import hunoia.luno.config.model.categoryOf
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.runtime.floatball.alert.engine.AlertPlanFactory
import hunoia.luno.ui.component.LunoSearchField
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoNavChevron
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt
import hunoia.luno.floatball.R as FloatBallR

/**
 * 到达提示 v4 设置页（单选）与预设库 / 编辑器共用的展示件、落盘与编辑状态。
 *
 * 预设 = 1–5 个层；层类别只用于分组与上限，宿主由层自己的 [AlertFamily] 决定。
 */

/** 预设播放冲突策略的展示名（预设编辑页 / 预设库）。 */
internal fun hunoia.luno.config.model.alert.AlertPlaybackPolicy.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.AlertPlaybackPolicy.Skip ->
        FloatBallR.string.float_ball_preset_policy_skip

    hunoia.luno.config.model.alert.AlertPlaybackPolicy.Replace ->
        FloatBallR.string.float_ball_preset_policy_replace

    hunoia.luno.config.model.alert.AlertPlaybackPolicy.Queue ->
        FloatBallR.string.float_ball_preset_policy_queue
}

/** 层类别的展示名（编辑器分组 / 预设卡片徽标）。 */
@Composable
internal fun AlertLayerCategory.titleRes(): Int = when (this) {
    AlertLayerCategory.Edge -> FloatBallR.string.float_ball_alert_category_edge
    AlertLayerCategory.Particle -> FloatBallR.string.float_ball_alert_category_particle
    AlertLayerCategory.Ball -> FloatBallR.string.float_ball_alert_category_ball
    AlertLayerCategory.Screen -> FloatBallR.string.float_ball_alert_category_screen
    AlertLayerCategory.Reveal -> FloatBallR.string.float_ball_alert_category_reveal
}

/** 非 Composable 场景（搜索 / Toast / 对话框）里的展示名。 */
internal fun AlertPreset.displayNameString(context: android.content.Context): String = name.ifBlank { id }

/** 预设展示名（选择页 / 预设库 / 编辑共用）。 */
@Composable
internal fun AlertPreset.displayName(): String = name.takeIf { it.isNotBlank() } ?: stringResource(FloatBallR.string.float_ball_preset_unnamed)

/** 预设总层数展示：0 层 = 待补素材的空草稿，1 层 = 素材，多层 = 组合。 */
@Composable
internal fun AlertPreset.layerSummary(): String = when (layers.size) {
    0 -> stringResource(FloatBallR.string.float_ball_preset_layers_zero)
    1 -> stringResource(FloatBallR.string.float_ball_preset_layers_one)
    else -> pluralStringResource(FloatBallR.plurals.float_ball_preset_layers_many, layers.size, layers.size)
}

/** 空预设不能试播：播放端会解析成空计划，这里给 UI 一个统一判断。 */
internal fun AlertPreset.isPlayable(): Boolean = layers.isNotEmpty()

/** 当前选中的预设（未选 / 已删 / 随机 → null）。 */
internal fun NotificationAlertSettings.selectedPreset(library: AlertLibrary): AlertPreset? {
    val id = presetId ?: return null
    if (id == AlertRandomPresetId) return null
    return AlertPlanFactory.presets(library)[id]
}

/** 当前选择是否能播：随机看库里有没有可播预设，具体 id 看是否命中。 */
internal fun NotificationAlertSettings.selectionPlayable(library: AlertLibrary): Boolean = if (presetId == AlertRandomPresetId) {
    library.pickerPresets().isNotEmpty()
} else {
    selectedPreset(library) != null
}

/** 可选预设：素材库里的单层 / 组合。 */
internal fun AlertLibrary.pickerPresets(): List<AlertPreset> = AlertPlanFactory.presetsForPicker(this)

/** 随机挑一个可播预设（FAB 试播 / 选择随机时取样本）。 */
internal fun AlertLibrary.randomPickerPreset(): AlertPreset? = AlertPlanFactory.randomPreset(this)

/**
 * 选择值 → 展示文案：随机 / 未选 / 预设缺失走各自的兜底。
 *
 * [noneLabel] 由调用方给（到达 / 动作 / 触钮对「不播」的解释不同）。
 */
internal fun AlertLibrary.presetSelectionLabel(
    id: String?,
    context: android.content.Context,
    noneLabel: String,
): String = when {
    id == AlertRandomPresetId -> context.getString(FloatBallR.string.float_ball_alert_preset_random)

    id == null -> noneLabel

    else -> presetById(id)?.displayNameString(context)
        ?: context.getString(FloatBallR.string.float_ball_alert_preset_missing)
}

/** 素材库里的全部预设（v5 没有内置素材了）。 */
internal fun AlertLibrary.userPresets(): List<AlertPreset> = presets

/**
 * 编辑 / 校验用查找：**包含空层预设**。
 *
 * 播放与选择器必须走 [pickerPresets]（过滤空层）；但删光层的预设仍是可编辑草稿，
 * 若这里也过滤，编辑页会拿到 null 立刻 `onGone()` 弹回，用户看到的就是“点击没反应”。
 */
internal fun AlertLibrary.presetById(id: String?): AlertPreset? {
    val presetId = id ?: return null
    return presets.firstOrNull { it.id == presetId }
}

// ---------------------------------------------------------------- 层展示

/** 层的兜底显示名：名称优先，否则「类别 · 族」。 */
@Composable
internal fun AlertLayer.displayName(): String {
    if (name.isNotBlank()) return name
    return "${stringResource(family.category.titleRes())} · ${stringResource(family.labelRes())}"
}

/** 渲染器族的展示名。 */
internal fun AlertFamily.labelRes(): Int = when (this) {
    AlertFamily.Edge -> FloatBallR.string.float_ball_layer_family_edge
    AlertFamily.Ring -> FloatBallR.string.float_ball_layer_family_ring
    AlertFamily.Capsule -> FloatBallR.string.float_ball_layer_family_capsule
    AlertFamily.Wash -> FloatBallR.string.float_ball_layer_family_wash
    AlertFamily.Particles -> FloatBallR.string.float_ball_layer_family_particles
    AlertFamily.Reveal -> FloatBallR.string.float_ball_layer_family_reveal
}

internal fun hunoia.luno.config.model.alert.EdgeShape.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.EdgeShape.Breathing -> FloatBallR.string.float_ball_layer_edge_breathing
    hunoia.luno.config.model.alert.EdgeShape.Sweep -> FloatBallR.string.float_ball_layer_edge_sweep
    hunoia.luno.config.model.alert.EdgeShape.Wave -> FloatBallR.string.float_ball_layer_edge_wave
    hunoia.luno.config.model.alert.EdgeShape.Lightning -> FloatBallR.string.float_ball_layer_edge_lightning
}

internal fun hunoia.luno.config.model.alert.CapsuleShape.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.CapsuleShape.Sweep -> FloatBallR.string.float_ball_layer_capsule_sweep
    hunoia.luno.config.model.alert.CapsuleShape.Pulse -> FloatBallR.string.float_ball_layer_capsule_pulse
    hunoia.luno.config.model.alert.CapsuleShape.Flip -> FloatBallR.string.float_ball_layer_capsule_flip
}

internal fun hunoia.luno.config.model.alert.ParticleDirection.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.ParticleDirection.Fixed -> FloatBallR.string.float_ball_layer_direction_fixed
    hunoia.luno.config.model.alert.ParticleDirection.Inward -> FloatBallR.string.float_ball_layer_direction_inward
    hunoia.luno.config.model.alert.ParticleDirection.Outward -> FloatBallR.string.float_ball_layer_direction_outward
    hunoia.luno.config.model.alert.ParticleDirection.Radial -> FloatBallR.string.float_ball_layer_direction_radial
}

internal fun hunoia.luno.config.model.alert.AlertRenderBackend.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.AlertRenderBackend.Auto -> FloatBallR.string.float_ball_layer_backend_auto
    hunoia.luno.config.model.alert.AlertRenderBackend.Shader -> FloatBallR.string.float_ball_layer_backend_shader
    hunoia.luno.config.model.alert.AlertRenderBackend.Cpu -> FloatBallR.string.float_ball_layer_backend_cpu
}

internal fun hunoia.luno.config.model.alert.BandPath.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.BandPath.Perimeter -> FloatBallR.string.float_ball_layer_path_perimeter
    hunoia.luno.config.model.alert.BandPath.Vertical -> FloatBallR.string.float_ball_layer_path_vertical
    hunoia.luno.config.model.alert.BandPath.Horizontal -> FloatBallR.string.float_ball_layer_path_horizontal
}

internal fun hunoia.luno.config.model.alert.ParticleEmission.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.ParticleEmission.Burst -> FloatBallR.string.float_ball_layer_emission_burst
    hunoia.luno.config.model.alert.ParticleEmission.Stream -> FloatBallR.string.float_ball_layer_emission_stream
}

internal fun hunoia.luno.config.model.alert.ParticleMotionMode.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.ParticleMotionMode.Free -> FloatBallR.string.float_ball_layer_motion_free
    hunoia.luno.config.model.alert.ParticleMotionMode.Path -> FloatBallR.string.float_ball_layer_motion_path_mode
}

internal fun hunoia.luno.config.model.alert.RingStyle.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.RingStyle.Nested -> FloatBallR.string.float_ball_layer_ring_nested
    hunoia.luno.config.model.alert.RingStyle.ThreeStroke -> FloatBallR.string.float_ball_layer_ring_three
    hunoia.luno.config.model.alert.RingStyle.Halo -> FloatBallR.string.float_ball_layer_ring_halo
}

internal fun hunoia.luno.config.model.alert.WashShape.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.WashShape.Flat -> FloatBallR.string.float_ball_layer_wash_flat
    hunoia.luno.config.model.alert.WashShape.Radial -> FloatBallR.string.float_ball_layer_wash_radial
    hunoia.luno.config.model.alert.WashShape.Ring -> FloatBallR.string.float_ball_layer_wash_ring
}

internal fun hunoia.luno.config.model.alert.CoverFamily.labelRes(): Int = when (this) {
    hunoia.luno.config.model.alert.CoverFamily.Radial -> FloatBallR.string.float_ball_cover_family_radial
    hunoia.luno.config.model.alert.CoverFamily.Wipe -> FloatBallR.string.float_ball_cover_family_wipe
    hunoia.luno.config.model.alert.CoverFamily.Bands -> FloatBallR.string.float_ball_cover_family_bands
    hunoia.luno.config.model.alert.CoverFamily.Tiles -> FloatBallR.string.float_ball_cover_family_tiles
    hunoia.luno.config.model.alert.CoverFamily.Shards -> FloatBallR.string.float_ball_cover_family_shards
}

internal fun hunoia.luno.config.model.IndicatorFamily.labelRes(): Int = when (this) {
    hunoia.luno.config.model.IndicatorFamily.Fluid ->
        FloatBallR.string.swipe_indicator_family_fluid

    hunoia.luno.config.model.IndicatorFamily.Wave ->
        FloatBallR.string.swipe_indicator_family_wave

    hunoia.luno.config.model.IndicatorFamily.Glow ->
        FloatBallR.string.swipe_indicator_family_glow

    hunoia.luno.config.model.IndicatorFamily.Ripple ->
        FloatBallR.string.swipe_indicator_family_ripple

    hunoia.luno.config.model.IndicatorFamily.Comet ->
        FloatBallR.string.swipe_indicator_family_comet
}

internal fun RevealPattern.labelRes(): Int = when (this) {
    RevealPattern.Text -> FloatBallR.string.float_ball_layer_reveal_text
    RevealPattern.Icon -> FloatBallR.string.float_ball_layer_reveal_icon
}

internal fun ParticleArea.labelRes(): Int = when (this) {
    ParticleArea.TopEdge -> FloatBallR.string.float_ball_layer_area_top
    ParticleArea.BottomEdge -> FloatBallR.string.float_ball_layer_area_bottom
    ParticleArea.ScreenRect -> FloatBallR.string.float_ball_layer_area_screen
    ParticleArea.EdgePerimeter -> FloatBallR.string.float_ball_layer_area_perimeter
    ParticleArea.Point -> FloatBallR.string.float_ball_layer_area_point
    ParticleArea.BallRing -> FloatBallR.string.float_ball_layer_area_ball
}

internal fun ParticlePath.labelRes(): Int = when (this) {
    ParticlePath.Bezier -> FloatBallR.string.float_ball_layer_path_bezier
    ParticlePath.Arc -> FloatBallR.string.float_ball_layer_path_arc
    ParticlePath.Sine -> FloatBallR.string.float_ball_layer_path_sine
    ParticlePath.ZigZag -> FloatBallR.string.float_ball_layer_path_zigzag
}

internal fun AlertParticleShape.labelRes(): Int = when (this) {
    AlertParticleShape.Dot -> FloatBallR.string.float_ball_layer_shape_dot
    AlertParticleShape.Square -> FloatBallR.string.float_ball_layer_shape_square
    AlertParticleShape.Triangle -> FloatBallR.string.float_ball_layer_shape_triangle
    AlertParticleShape.Star -> FloatBallR.string.float_ball_layer_shape_star
    AlertParticleShape.Hexagon -> FloatBallR.string.float_ball_layer_shape_hexagon
    AlertParticleShape.Ring -> FloatBallR.string.float_ball_layer_shape_ring
    AlertParticleShape.Hollow -> FloatBallR.string.float_ball_layer_shape_hollow
    AlertParticleShape.Line -> FloatBallR.string.float_ball_layer_shape_line
    AlertParticleShape.Heart -> FloatBallR.string.float_ball_layer_shape_heart
    AlertParticleShape.Petal -> FloatBallR.string.float_ball_layer_shape_petal
    AlertParticleShape.Snowflake -> FloatBallR.string.float_ball_layer_shape_snowflake
    AlertParticleShape.Leaf -> FloatBallR.string.float_ball_layer_shape_leaf
    AlertParticleShape.Emoji -> FloatBallR.string.float_ball_layer_shape_emoji
    AlertParticleShape.Text -> FloatBallR.string.float_ball_layer_shape_text
    AlertParticleShape.CustomImage -> FloatBallR.string.float_ball_layer_shape_image
    AlertParticleShape.AppIcon -> FloatBallR.string.float_ball_layer_shape_app
}

internal fun ParticleHaloStyle.labelRes(): Int = when (this) {
    ParticleHaloStyle.Off -> FloatBallR.string.float_ball_layer_halo_off
    ParticleHaloStyle.Soft -> FloatBallR.string.float_ball_layer_halo_soft
    ParticleHaloStyle.Shape -> FloatBallR.string.float_ball_layer_halo_shape
}

/**
 * 筛选器（预设选择 sheet / 预设库共用）：全部 + 五类，**单行横向滚动**。
 *
 * 这是“过滤器”而不是“设置值”，所以仍用 PressFilterChip（ui-guidelines §4.4）；
 * 单行不换行，36 个素材按类别收窄时不会把标题区撑成两排。
 */
@Composable
internal fun AlertCategoryFilter(
    selected: AlertLayerCategory?,
    onSelect: (AlertLayerCategory?) -> Unit,
) {
    androidx.compose.foundation.lazy.LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = FilterRowVerticalPadding),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(CardInnerSpacing),
    ) {
        item(key = "all") {
            hunoia.luno.ui.component.PressFilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = {
                    androidx.compose.material3.Text(
                        stringResource(FloatBallR.string.float_ball_alert_filter_all),
                    )
                },
            )
        }
        AlertLayerCategory.entries.forEach { category ->
            item(key = category.name) {
                hunoia.luno.ui.component.PressFilterChip(
                    selected = selected == category,
                    onClick = { onSelect(category) },
                    label = {
                        androidx.compose.material3.Text(stringResource(category.titleRes()))
                    },
                )
            }
        }
    }
}

/** 调色板选择 sheet 的筛选档。 */
private enum class PaletteSheetFilter {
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

/**
 * 调色板单选：点行弹底部 sheet（搜索 + 收藏 / 最近 / 分类筛选 + 单列大卡）。
 * 点卡直接应用并关闭（同时记最近）；[onInspect] 非空时卡片右侧有 ⓘ 进查看页。
 * 预设级（组合调色板）/ 层级（颜色）共用；外观页主题色板选择也走这里
 * （[includeRainbow] = false 过滤彩虹、[followLabel] 换语义）。
 */
@Composable
fun AlertPaletteRow(
    title: String,
    library: AlertLibrary,
    selectedId: String?,
    followLabel: String,
    shape: Shape,
    onSelect: (String?) -> Unit,
    /** 是否列出彩虹色板（主题选择排除：彩虹没有单 seed）。 */
    includeRainbow: Boolean = true,
    /** 查看页入口；null = 不显示 ⓘ（默认，保持 sheet 轻量）。 */
    onInspect: ((String) -> Unit)? = null,
) {
    val allPalettes = if (includeRainbow) {
        library.paletteChoices()
    } else {
        library.paletteChoices().filterNot { it.rainbow }
    }
    val index = allPalettes.indexOfFirst { it.id == selectedId }
    var showSheet by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PaletteSheetFilter.All) }
    val currentName = if (index < 0) followLabel else allPalettes[index].name
    val scope = rememberCoroutineScope()
    val categoryLabels = mapOf(
        PaletteCategory.Terminal to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_terminal),
        PaletteCategory.ChineseTraditional to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_chinese),
        PaletteCategory.Museum to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_museum),
        PaletteCategory.Nature to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_nature),
        PaletteCategory.Mood to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_mood),
        PaletteCategory.Rainbow to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_rainbow),
        PaletteCategory.Custom to stringResource(FloatBallR.string.float_ball_capsule_alert_palette_custom),
    )

    fun categoryLabel(palette: hunoia.luno.config.model.alert.AlertPalette): String = categoryLabels.getValue(categoryOf(palette))

    fun matchesFilter(palette: hunoia.luno.config.model.alert.AlertPalette): Boolean = when (filter) {
        PaletteSheetFilter.All -> true
        PaletteSheetFilter.Favorites -> palette.id in library.favoritePaletteIds
        PaletteSheetFilter.Recent -> palette.id in library.recentPaletteIds
        PaletteSheetFilter.Custom -> categoryOf(palette) == PaletteCategory.Custom
        PaletteSheetFilter.Terminal -> categoryOf(palette) == PaletteCategory.Terminal
        PaletteSheetFilter.ChineseTraditional -> categoryOf(palette) == PaletteCategory.ChineseTraditional
        PaletteSheetFilter.Museum -> categoryOf(palette) == PaletteCategory.Museum
        PaletteSheetFilter.Nature -> categoryOf(palette) == PaletteCategory.Nature
        PaletteSheetFilter.Mood -> categoryOf(palette) == PaletteCategory.Mood
        PaletteSheetFilter.Rainbow -> categoryOf(palette) == PaletteCategory.Rainbow
    }

    fun matchesQuery(palette: hunoia.luno.config.model.alert.AlertPalette): Boolean {
        if (query.isBlank()) return true
        val value = query.trim()
        return palette.name.contains(value, ignoreCase = true) ||
            categoryLabel(palette).contains(value, ignoreCase = true)
    }

    fun use(id: String?) {
        showSheet = false
        onSelect(id)
        if (id != null) {
            scope.launch {
                persistLibraryNow { it.recordRecentPalette(id) }
                TuneConfig.syncActionSnapshot()
            }
        }
    }

    val palettes = allPalettes
        .filter { matchesFilter(it) && matchesQuery(it) }
        .sortedBy { if (categoryOf(it) == PaletteCategory.Custom) 0 else 1 }

    LunoSettingsRow(
        title = title,
        subtitle = currentName,
        shape = shape,
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(RowTrailingGap),
            ) {
                if (index >= 0) {
                    PaletteSwatchStrip(allPalettes[index])
                }
                LunoNavChevron()
            }
        },
        onClick = { showSheet = true },
    )

    if (showSheet) {
        val sheetScroll = rememberScrollState()
        LunoSheet(
            onDismissRequest = { showSheet = false },
            title = title,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(sheetScroll)
                    .padding(top = SheetContentTopPadding, bottom = PageGutter),
                verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MinInteractiveSize)
                        .clip(hunoia.luno.ui.theme.CapsuleShape)
                        .background(cardSurfaceColor()),
                ) {
                    LunoSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_search),
                        modifier = Modifier.fillMaxHeight(),
                    )
                }
                val filters = if (includeRainbow) {
                    PaletteSheetFilter.entries.toList()
                } else {
                    PaletteSheetFilter.entries.filterNot { it == PaletteSheetFilter.Rainbow }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                    items(filters, key = { it.name }) { option ->
                        PressFilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = {
                                Text(
                                    when (option) {
                                        PaletteSheetFilter.All -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_filter_all)
                                        PaletteSheetFilter.Favorites -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_filter_favorites)
                                        PaletteSheetFilter.Recent -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_filter_recent)
                                        PaletteSheetFilter.Custom -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_custom)
                                        PaletteSheetFilter.Terminal -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_terminal)
                                        PaletteSheetFilter.ChineseTraditional -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_chinese)
                                        PaletteSheetFilter.Museum -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_museum)
                                        PaletteSheetFilter.Nature -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_nature)
                                        PaletteSheetFilter.Mood -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_mood)
                                        PaletteSheetFilter.Rainbow -> stringResource(FloatBallR.string.float_ball_capsule_alert_palette_category_rainbow)
                                    },
                                )
                            },
                        )
                    }
                }
                FollowPaletteCard(
                    label = followLabel,
                    selected = index < 0,
                    onClick = { use(null) },
                )
                if (palettes.isEmpty()) {
                    Text(
                        text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_empty_search),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                palettes.forEach { palette ->
                    PaletteCard(
                        palette = palette,
                        selected = palette.id == selectedId,
                        trailing = onInspect?.let { inspect ->
                            {
                                PressIconButton(
                                    onClick = {
                                        showSheet = false
                                        inspect(palette.id)
                                    },
                                ) {
                                    Icon(
                                        imageVector = LunoIcons.Info.vector,
                                        contentDescription = stringResource(
                                            FloatBallR.string.float_ball_capsule_alert_palette_view,
                                        ),
                                    )
                                }
                            }
                        },
                        onClick = { use(palette.id) },
                    )
                }
            }
        }
    }
}

/** 选择 sheet 里的「跟随」卡：无色条（跟随语义），选中用高亮底色（与 [PaletteCard] 同口径，不描边）。 */
@Composable
private fun FollowPaletteCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LargeShape)
            .background(if (selected) scheme.primaryContainer else cardSurfaceColor())
            .pressClickable(onClick = onClick, role = Role.RadioButton)
            .padding(CardInnerSpacing),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 预设卡片上的类别集合（按顺序去重）。 */
internal fun AlertPreset.categories(): List<AlertLayerCategory> = layers.map { it.family.category }.distinct()

// ---------------------------------------------------------------- 落盘

/**
 * 设置页的落盘助手（**仅持久化**，不做同屏刷新）：只改 `notificationCapsule.alert` 子树。
 *
 * 页面持有本地即显状态（用户操作立即反映到 UI），这里只把同一 transform 写回配置；
 * 同屏刷新由页内本地状态负责，不依赖配置流「活跃推送」。
 */
internal suspend fun persistAlertNow(
    transform: (NotificationAlertSettings) -> NotificationAlertSettings,
) {
    TuneConfig.updateAction { current ->
        val capsule = current.floatBall.notificationCapsule
        current.copy(
            floatBall = current.floatBall.copy(
                notificationCapsule = capsule.copy(alert = transform(capsule.alert)),
            ),
        )
    }
}

/** [persistAlertNow] 的页面便捷写法（页面留在前台时用；要立刻导航走请用 `persistAlertNow`）。 */
internal fun persistAlert(
    scope: CoroutineScope,
    transform: (NotificationAlertSettings) -> NotificationAlertSettings,
) {
    scope.launch { persistAlertNow(transform) }
}

/** 素材库落盘（调色板 / 用户预设）：与 `alert` 子树平级，v4 重置不动这里。 */
internal suspend fun persistLibraryNow(
    transform: (AlertLibrary) -> AlertLibrary,
) {
    TuneConfig.updateAction { current ->
        val capsule = current.floatBall.notificationCapsule
        current.copy(
            floatBall = current.floatBall.copy(
                notificationCapsule = capsule.copy(alertLibrary = transform(capsule.alertLibrary)),
            ),
        )
    }
}

internal fun persistLibrary(
    scope: CoroutineScope,
    transform: (AlertLibrary) -> AlertLibrary,
) {
    scope.launch { persistLibraryNow(transform) }
}

/**
 * 设置页 / 预设库 / 编辑器共用的编辑态：本地即显 + 异步落盘。
 *
 * 不直接读配置流的原因见 `persistAlert` 的注释：MultiProcessDataStore 写盘后不保证
 * 通知活跃订阅者，同屏切换预设 / 覆盖会换不出来。resume 时再从真实配置同步一次。
 */
@Stable
internal class AlertEditorState internal constructor(private val scope: CoroutineScope) {

    var alert: NotificationAlertSettings by mutableStateOf(
        TuneConfig.latestAction().floatBall.notificationCapsule.alert,
    )
        private set

    var library: AlertLibrary by mutableStateOf(
        TuneConfig.latestAction().floatBall.notificationCapsule.alertLibrary,
    )
        private set

    fun update(transform: (NotificationAlertSettings) -> NotificationAlertSettings) {
        alert = transform(alert)
        persistAlert(scope, transform)
    }

    fun updateLibrary(transform: (AlertLibrary) -> AlertLibrary) {
        library = transform(library)
        persistLibrary(scope, transform)
    }

    /**
     * 结构改动（新建 / 删除 / 加层 / 改名）走这条：本地即显 → 等写盘 → 对齐兜底缓存。
     *
     * 调用方在同一协程里 await 后再导航，避免「返回上一页读到旧素材库」。
     */
    suspend fun commitLibrary(transform: (AlertLibrary) -> AlertLibrary) {
        val next = transform(library)
        library = next
        persistLibraryNow { transform(it) }
        TuneConfig.syncActionSnapshot()
    }

    /** 单选预设等 alert 子树的提交：同上，写完再导航。 */
    suspend fun commitAlert(transform: (NotificationAlertSettings) -> NotificationAlertSettings) {
        val next = transform(alert)
        alert = next
        persistAlertNow { transform(it) }
        TuneConfig.syncActionSnapshot()
    }

    fun refresh() {
        val capsule = TuneConfig.latestAction().floatBall.notificationCapsule
        alert = capsule.alert
        library = capsule.alertLibrary
    }
}

/**
 * 编辑入口的落地 id：自定义直接返回自身；内置先复制成自定义，再返回新 id。
 *
 * 复制走 [AlertEditorState.commitLibrary]，写完再返回，避免编辑页读到旧素材库。
 */
internal suspend fun AlertEditorState.paletteEditTargetId(palette: AlertPalette): String {
    if (categoryOf(palette) == PaletteCategory.Custom) return palette.id
    val copy = palette.copy(id = "custom_${UUID.randomUUID()}")
    commitLibrary { it.copy(palettes = it.palettes + copy) }
    return copy.id
}

@Composable
internal fun rememberAlertEditor(): AlertEditorState {
    val scope = rememberCoroutineScope()
    val editor = remember { AlertEditorState(scope) }
    LifecycleResumeEffect(Unit) {
        editor.refresh()
        onPauseOrDispose { }
    }
    return editor
}

/** 删除调色板时顺手摘掉滑动指示预设里的引用；颜色快照保留，下次绘制回退。 */
internal suspend fun clearIndicatorPaletteRefs(paletteId: String) {
    TuneConfig.updateGesture { current ->
        current.copy(swipeIndicator = current.swipeIndicator.withoutPalette(paletteId))
    }
}

/**
 * 二级页的旋钮滑杆：拖动只改本地预览，松手一次性落盘（滑杆交互口径）。
 */
@Composable
internal fun AlertKnobSlider(
    label: String,
    value: Int,
    range: IntRange,
    display: @Composable (Float) -> String,
    shape: Shape,
    onCommit: (Int) -> Unit,
) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    hunoia.luno.ui.component.input.LunoTextSlider(
        value = local,
        onValueChange = { local = it },
        onValueChangeFinished = { onCommit(local.roundToInt()) },
        text = label,
        valueDisplay = display,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        shape = shape,
    )
}

/** 预设卡片上的调色板色点：预设级调色板优先，否则取层的逐色引用。 */
@Composable
internal fun AlertPreset.swatchColors(library: AlertLibrary, fallback: Color): List<Color> {
    val paletteId = paletteId
    if (paletteId != null) {
        library.palettes.firstOrNull { it.id == paletteId }?.let { palette ->
            if (palette.colors.isNotEmpty()) {
                return palette.colors.map { Color(it) }
            }
        }
    }
    val colors = layers.firstOrNull { it.color.colors.isNotEmpty() }?.color?.colors
        ?: layers.firstNotNullOfOrNull { layer ->
            layer.color.paletteId?.let { id ->
                library.palettes.firstOrNull { it.id == id }?.colors
            }
        }
    return (colors ?: emptyList()).map { Color(it) }.ifEmpty { listOf(fallback) }
}

/** 编辑器里给新层用的稳定 id（时间戳 + 计数，避免同一预设内重复）。 */
internal fun newLayerId(seed: Long = System.nanoTime()): String = "layer_$seed"

/** 上限原因 → 提示文案（添加层 / 组合编辑器共用）。 */
internal fun AlertLimit.reasonRes(): Int = when (this) {
    AlertLimit.TooManyEnabledLayers -> FloatBallR.string.float_ball_preset_limit_layers
    AlertLimit.TooManyStoredLayers -> FloatBallR.string.float_ball_preset_limit_stored
    AlertLimit.TooManyInCategory -> FloatBallR.string.float_ball_preset_limit_category
    AlertLimit.TooManyCapsuleLayers -> FloatBallR.string.float_ball_preset_limit_capsule
    AlertLimit.TooManyScreenLayers -> FloatBallR.string.float_ball_preset_limit_screen
    AlertLimit.TooManyRevealLayers -> FloatBallR.string.float_ball_preset_limit_reveal
    AlertLimit.EmptyPreset -> FloatBallR.string.float_ball_preset_no_layer
    AlertLimit.MissingParams -> FloatBallR.string.float_ball_preset_limit_params
}
