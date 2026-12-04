package hunoia.luno.ui.settings.action.gridpanel

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hunoia.luno.R
import hunoia.luno.config.model.GridPanelDefaults
import hunoia.luno.config.model.appearance.PanelAppearance
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.row.SurfacePlacementSliders
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlin.math.roundToInt

/** 面板外观透明度与模糊：调用方持有草稿，便于与边距共用同一份未落盘值。 */
@Composable
private fun LunoGroupScope.PanelAppearanceVisualSliders(
    draft: PanelAppearance,
    onDraftChange: (PanelAppearance) -> Unit,
    onCommit: () -> Unit,
) {
    val blurOffLabel = stringResource(R.string.grid_panel_blur_off)

    sliderRow(
        value = draft.cardAlpha,
        onValueChange = { value -> onDraftChange(draft.copy(cardAlpha = value.percentStep())) },
        onValueChangeFinished = onCommit,
        text = stringResource(R.string.grid_panel_card_alpha),
        valueDisplay = { "${(it * 100).roundToInt()}%" },
        valueRange = GridPanelDefaults.MinCardAlpha..GridPanelDefaults.MaxCardAlpha,
        steps = 0,
    )
    sliderRow(
        value = draft.blurRadiusDp,
        onValueChange = { value ->
            onDraftChange(draft.copy(blurRadiusDp = value.roundToInt().toFloat()))
        },
        onValueChangeFinished = onCommit,
        text = stringResource(R.string.grid_panel_blur_radius),
        valueDisplay = { v -> if (v <= 0f) blurOffLabel else "${v.roundToInt()}dp" },
        valueRange = GridPanelDefaults.MinBlurRadiusDp..GridPanelDefaults.MaxBlurRadiusDp,
        steps = 0,
    )
}

/** 外观 + 边距两组滑杆：全局 sheet、网格面板与单功能面板编辑页共用。 */
@Composable
private fun PanelAppearanceSliderGroups(
    draft: PanelAppearance,
    onDraftChange: (PanelAppearance) -> Unit,
    onCommit: (PanelAppearance) -> Unit,
    landscape: Boolean,
) {
    group(title = stringResource(R.string.panel_appearance_group_visual)) {
        PanelAppearanceVisualSliders(
            draft = draft,
            onDraftChange = onDraftChange,
            onCommit = { onCommit(draft) },
        )
    }
    group(title = stringResource(R.string.panel_appearance_group_placement)) {
        SurfacePlacementSliders(
            placement = draft.placement(landscape),
            onCommit = { next ->
                val updated = draft.withPlacement(landscape, next)
                onDraftChange(updated)
                onCommit(updated)
            },
        )
    }
}

/**
 * 单面板外观：「跟随全局」开关 + 自定义时的「外观 / 位置与边距」两组滑杆。
 * [appearance] 为 `null` = 跟随全局；关闭开关时调用方把当前全局值写成本面板覆盖。
 */
@Composable
internal fun PanelAppearanceControls(
    appearance: PanelAppearance?,
    global: PanelAppearance,
    landscape: Boolean,
    onFollowGlobalChange: (Boolean) -> Unit,
    onCommit: (PanelAppearance) -> Unit,
) {
    val following = appearance == null
    var draft by remember(appearance, global) { mutableStateOf(appearance ?: global) }
    group {
        switchRow(
            title = stringResource(R.string.panel_appearance_follow_global),
            subtitle = stringResource(
                if (following) {
                    R.string.panel_appearance_follow_global_hint
                } else {
                    R.string.panel_appearance_custom_hint
                },
            ),
            checked = following,
            onCheckedChange = onFollowGlobalChange,
        )
    }
    if (appearance != null) {
        PanelAppearanceSliderGroups(
            draft = draft,
            onDraftChange = { draft = it },
            onCommit = onCommit,
            landscape = landscape,
        )
    }
}

/** 全局面板外观设置内容：可滚动，供面板列表页顶部的 sheet 使用。 */
@Composable
internal fun PanelAppearanceConfigContent(
    appearance: PanelAppearance,
    onCommit: (PanelAppearance) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val landscape = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    // 两张组卡共用一份草稿：先调外观再调边距时，边距落盘不会把外观改动打回旧值。
    var draft by remember(appearance) { mutableStateOf(appearance) }
    // 高度交给 `LunoSheet` 的停靠点（§4.4）：内容自己夹 `heightIn` 会让短内容也撑到上限，
    // 单段 / 两段判定失效。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(top = SheetContentTopPadding, bottom = ContentBottom),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        PanelAppearanceSliderGroups(
            draft = draft,
            onDraftChange = { draft = it },
            onCommit = onCommit,
            landscape = landscape,
        )
    }
}

/** 百分比滑杆：连续拖动、按 1% 量化后落盘。 */
internal fun Float.percentStep(): Float = (this * 100f).roundToInt() / 100f
