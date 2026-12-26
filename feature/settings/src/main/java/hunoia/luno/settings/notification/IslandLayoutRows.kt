package hunoia.luno.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSide
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.row.LunoGroupScope

/**
 * 收起态浮岛版式：左 / 右块各自独立配置（块内容 / 主行 / 副行 / 前置小标题模板），
 * 写入 [hunoia.luno.config.model.notification.NotificationIslandStyle.layout]。
 *
 * 只管收起态：展开后的大卡由 [islandCardRows] 的 `IslandCard` 渲染，两套字段互不覆盖。
 * 右块只有纯文本 / 图标 / 空（右块的「图标+文本」协议上不生效，不暴露假选项）；
 * 文本相关行只在该侧含文本时显示。
 */
@Composable
internal fun LunoGroupScope.islandLayoutRows(
    layout: IslandLayout,
    onLayoutChange: (IslandLayout) -> Unit,
    placeholders: List<NotificationPlaceholder>,
    templateInsert: TemplateInsert?,
    onRequestInsert: (String, String) -> Unit,
    onConsumeInsert: () -> Unit,
    highlighted: Boolean = false,
) {
    islandLayoutSideRows(
        side = layout.left,
        keyPrefix = "layout_left",
        slotTitle = stringResource(R.string.island_layout_left_slot),
        slotOptions = IslandLayout.LEFT_SLOT_OPTIONS,
        titleLabel = stringResource(R.string.island_layout_left_title_source),
        titlePlaceholder = stringResource(R.string.island_layout_left_title_placeholder),
        subtitleLabel = stringResource(R.string.island_layout_left_subtitle_source),
        subtitlePlaceholder = stringResource(R.string.island_layout_left_subtitle_placeholder),
        frontTitleLabel = stringResource(R.string.island_layout_left_front_title),
        frontTitlePlaceholder = stringResource(R.string.island_layout_left_front_title_placeholder),
        placeholders = placeholders,
        templateInsert = templateInsert,
        onRequestInsert = onRequestInsert,
        onConsumeInsert = onConsumeInsert,
        onSideChange = { onLayoutChange(layout.copy(left = it)) },
    )
    islandLayoutSideRows(
        side = layout.right,
        keyPrefix = "layout_right",
        slotTitle = stringResource(R.string.island_layout_right_slot),
        slotOptions = IslandLayout.RIGHT_SLOT_OPTIONS,
        titleLabel = stringResource(R.string.island_layout_right_title_source),
        titlePlaceholder = stringResource(R.string.island_layout_right_title_placeholder),
        subtitleLabel = stringResource(R.string.island_layout_right_subtitle_source),
        subtitlePlaceholder = stringResource(R.string.island_layout_right_subtitle_placeholder),
        frontTitleLabel = stringResource(R.string.island_layout_right_front_title),
        frontTitlePlaceholder = stringResource(R.string.island_layout_right_front_title_placeholder),
        placeholders = placeholders,
        templateInsert = templateInsert,
        onRequestInsert = onRequestInsert,
        onConsumeInsert = onConsumeInsert,
        onSideChange = { onLayoutChange(layout.copy(right = it)) },
    )
    switchRow(
        title = stringResource(R.string.island_layout_highlight),
        checked = layout.highlightColor,
        onCheckedChange = { onLayoutChange(layout.copy(highlightColor = it)) },
    )
}

@Composable
private fun LunoGroupScope.islandLayoutSideRows(
    side: IslandLayoutSide,
    keyPrefix: String,
    slotTitle: String,
    slotOptions: List<IslandLayoutSlot>,
    titleLabel: String,
    titlePlaceholder: String,
    subtitleLabel: String,
    subtitlePlaceholder: String,
    frontTitleLabel: String,
    frontTitlePlaceholder: String,
    placeholders: List<NotificationPlaceholder>,
    templateInsert: TemplateInsert?,
    onRequestInsert: (String, String) -> Unit,
    onConsumeInsert: () -> Unit,
    onSideChange: (IslandLayoutSide) -> Unit,
) {
    item { shape ->
        CompactChoiceBlock(
            title = slotTitle,
            options = slotOptions.map { slotLabel(it) },
            selectedIndex = slotOptions.indexOf(side.slot).coerceAtLeast(0),
            shape = shape,
            onSelect = { index ->
                onSideChange(side.copy(slot = slotOptions[index]))
            },
        )
    }
    if (side.slot == IslandLayoutSlot.ICON_TEXT || side.slot == IslandLayoutSlot.TEXT) {
        val titleKey = "${keyPrefix}_title"
        inputRow(
            label = titleLabel,
            value = side.titleTemplate,
            onValueChange = { onSideChange(side.copy(titleTemplate = it)) },
            placeholder = titlePlaceholder,
            trailing = {
                PlaceholderMenuButton(placeholders) {
                    onRequestInsert(titleKey, it.templateToken)
                }
            },
            insertRequest = templateInsert?.takeIf { it.key == titleKey }?.token,
            onInsertRequestConsumed = onConsumeInsert,
        )
        val subtitleKey = "${keyPrefix}_subtitle"
        inputRow(
            label = subtitleLabel,
            value = side.subtitleTemplate,
            onValueChange = { onSideChange(side.copy(subtitleTemplate = it)) },
            placeholder = subtitlePlaceholder,
            trailing = {
                PlaceholderMenuButton(placeholders) {
                    onRequestInsert(subtitleKey, it.templateToken)
                }
            },
            insertRequest = templateInsert?.takeIf { it.key == subtitleKey }?.token,
            onInsertRequestConsumed = onConsumeInsert,
        )
        val frontKey = "${keyPrefix}_front"
        inputRow(
            label = frontTitleLabel,
            value = side.frontTitleTemplate,
            onValueChange = { onSideChange(side.copy(frontTitleTemplate = it)) },
            placeholder = frontTitlePlaceholder,
            trailing = {
                PlaceholderMenuButton(placeholders) {
                    onRequestInsert(frontKey, it.templateToken)
                }
            },
            insertRequest = templateInsert?.takeIf { it.key == frontKey }?.token,
            onInsertRequestConsumed = onConsumeInsert,
        )
    }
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
