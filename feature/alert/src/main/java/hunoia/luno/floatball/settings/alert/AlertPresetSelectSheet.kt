package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.alert.AlertLayerCategory
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.config.model.alert.AlertRandomPresetId
import hunoia.luno.ui.component.LunoSearchField
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.SegmentedRows
import hunoia.luno.ui.component.row.segmentedRows
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.floatball.R as FloatBallR

/**
 * 预设选择 sheet：搜索 + 单行可滚动类别筛选 + 单选（选中即落盘并关闭）。
 *
 * 到达提示 / 动作动效 / 触钮动效共用；[noneSubtitle] 解释「不用动效」在本页的含义，
 * [randomSubtitle] 解释「随机」在本消费方是每次播放 / 触发 / 按下时挑一个。
 */
@Composable
internal fun AlertPresetSelectSheet(
    library: AlertLibrary,
    currentId: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
    noneSubtitle: String = stringResource(FloatBallR.string.float_ball_alert_preset_none_subtitle),
    randomSubtitle: String = stringResource(FloatBallR.string.float_ball_alert_preset_random_hint),
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<AlertLayerCategory?>(null) }

    val all = library.pickerPresets()
    val nameOf: (AlertPreset) -> String = { it.displayNameString(context) }
    val filtered = all.filter { preset ->
        (category == null || category in preset.categories()) &&
            (query.isBlank() || nameOf(preset).contains(query.trim(), ignoreCase = true))
    }
    val mine = filtered

    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(FloatBallR.string.float_ball_alert_preset_picker),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding)
                .height(MinInteractiveSize),
            shape = CapsuleShape,
            color = cardSurfaceColor(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                LunoSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(FloatBallR.string.float_ball_alert_preset_search),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        AlertCategoryFilter(selected = category, onSelect = { category = it })
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap),
        ) {
            val rows = segmentedRows {
                item { shape ->
                    PresetChoiceRow(
                        title = stringResource(FloatBallR.string.float_ball_alert_preset_none),
                        subtitle = noneSubtitle,
                        selected = currentId == null,
                        shape = shape,
                        onClick = { onSelect(null) },
                    )
                }
                item { shape ->
                    PresetChoiceRow(
                        title = stringResource(FloatBallR.string.float_ball_alert_preset_random),
                        subtitle = if (all.isEmpty()) {
                            stringResource(FloatBallR.string.float_ball_alert_preset_random_empty)
                        } else {
                            randomSubtitle
                        },
                        selected = currentId == AlertRandomPresetId,
                        enabled = all.isNotEmpty(),
                        shape = shape,
                        onClick = { onSelect(AlertRandomPresetId) },
                    )
                }
                mine.forEach { preset ->
                    item { shape ->
                        PresetChoiceRow(
                            title = preset.displayName(),
                            subtitle = "${preset.layerSummary()}  ${preset.categorySummary()}",
                            selected = preset.id == currentId,
                            shape = shape,
                            onClick = { onSelect(preset.id) },
                        )
                    }
                }
            }
            SegmentedRows(rows)
        }
    }
}

@Composable
private fun PresetChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    LunoSettingsRow(
        title = title,
        subtitle = subtitle,
        shape = shape,
        enabled = enabled,
        trailing = if (selected) {
            { Icon(LunoIcons.Check.vector, contentDescription = null) }
        } else {
            null
        },
        onClick = onClick,
    )
}
