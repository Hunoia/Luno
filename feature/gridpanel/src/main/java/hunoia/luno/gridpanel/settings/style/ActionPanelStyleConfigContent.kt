package hunoia.luno.gridpanel.settings.style

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hunoia.luno.config.defaults.GestureSettingsDefaults
import hunoia.luno.config.model.data.ArcStyle
import hunoia.luno.ui.component.row.SurfacePlacementSliders
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlin.math.roundToInt
import hunoia.luno.gridpanel.R as GestureR

/**
 * 动作面板样式与手感：图标大小 / 图标间距 / 弧线铺开程度 / 最大角度 / 长按判定时间 / 屏幕边距。
 * 全局一份，在动作设置里改。按「尺寸 / 展开 / 边距 / 手感」四组呈现；内容可滚动。
 */
@Composable
fun ActionPanelStyleConfigContent(
    currentStyle: ArcStyle,
    actionPanelVibrate: Boolean,
    actionPanelLongPressMs: Long,
    onStyleChanged: (ArcStyle) -> Unit,
    onActionPanelVibrateChanged: (Boolean) -> Unit,
    onActionPanelLongPressChanged: (Long) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
) {
    val style = currentStyle
    val density = LocalDensity.current
    var itemSizeDp by remember(style.itemSize) { mutableFloatStateOf(with(density) { style.itemSize.toDp().value }) }
    var appIconScale by remember(style.appIconScale) { mutableFloatStateOf(style.appIconScale) }
    var itemGapDp by remember(style.itemGapPx) { mutableFloatStateOf(with(density) { style.itemGapPx.toDp().value }) }
    var spreadSpacing by remember(style.spreadSpacing) { mutableFloatStateOf(style.spreadSpacing) }
    var maxAngleDegrees by remember(style.maxAngleDegrees) { mutableFloatStateOf(style.maxAngleDegrees) }
    var longPressMs by remember(actionPanelLongPressMs) {
        mutableFloatStateOf(actionPanelLongPressMs.toFloat())
    }

    // 高度交给 `LunoSheet` 的两段式停靠点（medium / large），内容不再自己夹 `heightIn`
    // ——自己夹会把「撑到中段上限 = 长内容」的判定破掉，两段式退化成单段（§4.4）。
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(top = SheetContentTopPadding, bottom = ContentBottom),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        group(title = stringResource(GestureR.string.action_panel_style_group_size)) {
            sliderRow(
                value = itemSizeDp,
                onValueChange = { itemSizeDp = it },
                onValueChangeFinished = {
                    onStyleChanged(style.copy(itemSize = with(density) { itemSizeDp.dp.roundToPx() }))
                },
                text = stringResource(GestureR.string.action_panel_item_size),
                valueDisplay = { "${it.roundToInt()}dp" },
                valueRange = 40f..64f,
            )
            sliderRow(
                value = appIconScale,
                onValueChange = { appIconScale = it },
                onValueChangeFinished = {
                    onStyleChanged(style.copy(appIconScale = appIconScale))
                },
                text = stringResource(GestureR.string.action_panel_app_icon_size),
                valueDisplay = { "${(it * 100).roundToInt()}%" },
                valueRange = 0.6f..1.2f,
            )
            sliderRow(
                value = itemGapDp,
                onValueChange = { itemGapDp = it },
                onValueChangeFinished = {
                    onStyleChanged(style.copy(itemGapPx = with(density) { itemGapDp.dp.roundToPx() }))
                },
                text = stringResource(GestureR.string.action_panel_item_gap),
                valueDisplay = { "${it.roundToInt()}dp" },
                valueRange = 0f..24f,
            )
        }
        group(title = stringResource(GestureR.string.action_panel_style_group_spread)) {
            sliderRow(
                value = spreadSpacing,
                onValueChange = { spreadSpacing = it },
                onValueChangeFinished = {
                    onStyleChanged(style.copy(spreadSpacing = spreadSpacing))
                },
                text = stringResource(GestureR.string.action_panel_spread_spacing),
                valueDisplay = { "${(it * 100).roundToInt()}%" },
                valueRange = 0.85f..1.35f,
            )
            sliderRow(
                value = maxAngleDegrees,
                onValueChange = { maxAngleDegrees = it },
                onValueChangeFinished = {
                    onStyleChanged(style.copy(maxAngleDegrees = maxAngleDegrees))
                },
                text = stringResource(GestureR.string.action_panel_max_angle),
                valueDisplay = { "${it.roundToInt()}°" },
                valueRange = 90f..360f,
            )
        }
        group(title = stringResource(GestureR.string.action_panel_style_group_placement)) {
            // 扇菜单离屏幕左右 / 上下的最小边距，与网格面板、快捷启动同一套滑杆。
            SurfacePlacementSliders(
                placement = style.placement,
                onCommit = { next -> onStyleChanged(style.copy(placement = next)) },
            )
        }
        group(title = stringResource(GestureR.string.action_panel_style_group_gesture)) {
            // 长按判定：按住多久算长按（也是「长按变体是面板时无需抬手」的点火时间）。
            sliderRow(
                value = longPressMs,
                onValueChange = { longPressMs = it },
                onValueChangeFinished = {
                    onActionPanelLongPressChanged(
                        longPressMs.roundToInt().toLong().coerceIn(
                            GestureSettingsDefaults.MinActionPanelLongPressMs,
                            GestureSettingsDefaults.MaxActionPanelLongPressMs,
                        ),
                    )
                },
                text = stringResource(GestureR.string.action_panel_long_press),
                valueDisplay = { "${it.roundToInt()}ms" },
                valueRange = GestureSettingsDefaults.MinActionPanelLongPressMs.toFloat()..GestureSettingsDefaults.MaxActionPanelLongPressMs.toFloat(),
            )
            switchRow(
                icon = LunoIcons.Vibration,
                title = stringResource(GestureR.string.action_panel_vibration),
                checked = actionPanelVibrate,
                onCheckedChange = onActionPanelVibrateChanged,
            )
        }
    }
}
