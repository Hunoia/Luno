package hunoia.luno.annotate.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.annotate.R
import hunoia.luno.annotate.model.AnnotateDocument
import hunoia.luno.annotate.model.AnnotateState
import hunoia.luno.annotate.model.RemoveMode
import hunoia.luno.annotate.model.ToolKind
import hunoia.luno.config.model.data.AnnotateToolStyle
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SegmentedGap

/**
 * 消除模式（REMOVE）的样式卡内容：次级模式（物体 / 克隆）+ 对应滑杆与提示。
 * 从 `AnnotateToolbar` 拆出以控制文件体量与 raw-dp 预算。
 */
@Composable
internal fun RemovePanelContent(
    state: AnnotateState,
    document: AnnotateDocument,
    style: AnnotateToolStyle,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SegmentedGap),
    ) {
        CompactIconButton(
            icon = LunoIcons.AutoFixOff,
            label = stringResource(R.string.annotate_remove_object),
            selected = state.removeMode == RemoveMode.OBJECT,
            onClick = { document.setRemoveMode(RemoveMode.OBJECT) },
        )
        CompactIconButton(
            icon = LunoIcons.ContentCopy,
            label = stringResource(R.string.annotate_remove_clone),
            selected = state.removeMode == RemoveMode.CLONE,
            onClick = { document.setRemoveMode(RemoveMode.CLONE) },
        )
        if (state.removeMode == RemoveMode.CLONE) {
            CompactIconButton(
                icon = LunoIcons.LayersClear,
                label = stringResource(R.string.annotate_remove_clear_source),
                enabled = state.cloneSource != null,
                onClick = { document.setCloneSource(null) },
            )
        }
    }
    when (state.removeMode) {
        RemoveMode.OBJECT -> {
            // 物体 / 线条消除：容差只影响「单击泛洪选物」，笔宽影响涂抹覆盖。
            SizeSlider(
                label = stringResource(R.string.annotate_bg_erase_tolerance),
                value = style.magicTolerance.toFloat(),
                valueRange = 0f..100f,
                onValueChange = {
                    document.updateStyle(
                        ToolKind.BACKGROUND_ERASER,
                        style.copy(magicTolerance = it.toInt()),
                    )
                },
            )
            SizeSlider(
                label = stringResource(R.string.annotate_bg_erase_width),
                value = style.strokeWidth,
                valueRange = ToolKind.BACKGROUND_ERASER.sizeRange(),
                onValueChange = {
                    document.updateStyle(ToolKind.BACKGROUND_ERASER, style.copy(strokeWidth = it))
                },
            )
            Text(
                text = stringResource(R.string.annotate_remove_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = RowLeadingGap, vertical = RowTrailingGap),
            )
        }

        RemoveMode.CLONE -> {
            SizeSlider(
                label = stringResource(R.string.annotate_bg_erase_width),
                value = style.strokeWidth,
                valueRange = ToolKind.BACKGROUND_ERASER.sizeRange(),
                onValueChange = {
                    document.updateStyle(ToolKind.BACKGROUND_ERASER, style.copy(strokeWidth = it))
                },
            )
            Text(
                text = stringResource(R.string.annotate_remove_clone_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = RowLeadingGap, vertical = RowTrailingGap),
            )
        }
    }
}
