package hunoia.luno.ui.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.R
import hunoia.luno.config.model.IslandLayout
import hunoia.luno.config.model.IslandLayoutSlot
import hunoia.luno.config.model.IslandTextSource
import hunoia.luno.ui.component.row.LunoGroupScope

/**
 * 收起态浮岛版式四行下拉（左块 / 右块 / 收起主行 / 收起副行），写入
 * [hunoia.luno.config.model.NotificationIslandStyle.layout]。
 *
 * 只管收起态：展开后的大卡由 [islandCardRows] 的 `IslandCard` 渲染，两套字段互不覆盖。
 * 右块只有纯文本 / 图标 / 空（右块的「图标+文本」协议上不生效，不暴露假选项）。
 */
@Composable
fun LunoGroupScope.islandLayoutRows(
    layout: IslandLayout,
    onLayoutChange: (IslandLayout) -> Unit,
) {
    dropdownRow(
        title = stringResource(R.string.island_layout_left_slot),
        subtitle = stringResource(R.string.island_layout_slot_hint),
        options = IslandLayout.LEFT_SLOT_OPTIONS.map { slotLabel(it) },
        selectedIndex = IslandLayout.LEFT_SLOT_OPTIONS.indexOf(layout.left).coerceAtLeast(0),
        onSelect = { index ->
            onLayoutChange(layout.copy(left = IslandLayout.LEFT_SLOT_OPTIONS[index]))
        },
    )
    dropdownRow(
        title = stringResource(R.string.island_layout_right_slot),
        subtitle = stringResource(R.string.island_layout_slot_hint),
        options = IslandLayout.RIGHT_SLOT_OPTIONS.map { slotLabel(it) },
        selectedIndex = IslandLayout.RIGHT_SLOT_OPTIONS.indexOf(layout.right).coerceAtLeast(0),
        onSelect = { index ->
            onLayoutChange(layout.copy(right = IslandLayout.RIGHT_SLOT_OPTIONS[index]))
        },
    )
    dropdownRow(
        title = stringResource(R.string.island_layout_title_source),
        subtitle = stringResource(R.string.island_layout_title_source_hint),
        options = IslandLayout.TITLE_SOURCE_OPTIONS.map { sourceLabel(it) },
        selectedIndex = IslandLayout.TITLE_SOURCE_OPTIONS.indexOf(layout.titleSource).coerceAtLeast(0),
        onSelect = { index ->
            onLayoutChange(layout.copy(titleSource = IslandLayout.TITLE_SOURCE_OPTIONS[index]))
        },
    )
    dropdownRow(
        title = stringResource(R.string.island_layout_subtitle_source),
        subtitle = stringResource(R.string.island_layout_subtitle_source_hint),
        options = IslandLayout.SUBTITLE_SOURCE_OPTIONS.map { sourceLabel(it) },
        selectedIndex = IslandLayout.SUBTITLE_SOURCE_OPTIONS.indexOf(layout.subtitleSource).coerceAtLeast(0),
        onSelect = { index ->
            onLayoutChange(layout.copy(subtitleSource = IslandLayout.SUBTITLE_SOURCE_OPTIONS[index]))
        },
    )
}

@Composable
private fun slotLabel(slot: IslandLayoutSlot): String = stringResource(
    when (slot) {
        IslandLayoutSlot.ICON -> R.string.island_layout_slot_icon
        IslandLayoutSlot.ICON_TEXT -> R.string.island_layout_slot_icon_text
        IslandLayoutSlot.TEXT -> R.string.island_layout_slot_text
        IslandLayoutSlot.NONE -> R.string.island_layout_slot_none
    },
)

@Composable
private fun sourceLabel(source: IslandTextSource): String = stringResource(
    when (source) {
        IslandTextSource.CAPSULE -> R.string.island_card_source_capsule
        IslandTextSource.TITLE -> R.string.island_card_source_title
        IslandTextSource.TEXT -> R.string.island_card_source_text
        IslandTextSource.NONE -> R.string.island_card_source_none
    },
)
