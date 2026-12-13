package hunoia.luno.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.settings.R
import hunoia.luno.ui.component.row.LunoGroupScope

/**
 * 展开态大卡五行（图标位置 / 展开主行 / 展开副行 / 分割线 / 底部提示），写入
 * [hunoia.luno.config.model.notification.NotificationIslandStyle.card]。
 *
 * 只管展开态：收起态浮岛由 [islandLayoutRows] 的 `IslandLayout` 渲染，两套字段互不覆盖。
 * 只暴露实测生效的槽位（2026-12 真机）：卡片正文来自 `iconTextInfo` / `baseInfo`。
 */
@Composable
internal fun LunoGroupScope.islandCardRows(
    card: IslandCard,
    enabled: Boolean,
    onCardChange: (IslandCard) -> Unit,
    onPickColor: (NotificationCardColor) -> Unit,
    highlight: IslandPreviewField? = null,
) {
    fun mark(field: IslandPreviewField): String = if (highlight == field) "▶ " else ""
    dropdownRow(
        title = stringResource(R.string.island_card_icon),
        subtitle = stringResource(R.string.island_card_icon_hint),
        options = IslandCard.ICON_OPTIONS.map { iconLabel(it) },
        selectedIndex = IslandCard.ICON_OPTIONS.indexOf(card.icon).coerceAtLeast(0),
        enabled = enabled,
        onSelect = { index -> onCardChange(card.copy(icon = IslandCard.ICON_OPTIONS[index])) },
    )
    dropdownRow(
        title = stringResource(R.string.island_card_title_source),
        subtitle = mark(IslandPreviewField.Title) + stringResource(R.string.island_card_title_source_hint),
        options = IslandCard.TITLE_SOURCE_OPTIONS.map { sourceLabel(it) },
        selectedIndex = IslandCard.TITLE_SOURCE_OPTIONS.indexOf(card.titleSource).coerceAtLeast(0),
        enabled = enabled,
        onSelect = { index ->
            onCardChange(card.copy(titleSource = IslandCard.TITLE_SOURCE_OPTIONS[index]))
        },
    )
    dropdownRow(
        title = stringResource(R.string.island_card_subtitle_source),
        subtitle = mark(IslandPreviewField.Subtitle) + stringResource(R.string.island_card_subtitle_source_hint),
        options = IslandCard.SUBTITLE_SOURCE_OPTIONS.map { sourceLabel(it) },
        selectedIndex = IslandCard.SUBTITLE_SOURCE_OPTIONS.indexOf(card.subtitleSource).coerceAtLeast(0),
        enabled = enabled,
        onSelect = { index ->
            onCardChange(card.copy(subtitleSource = IslandCard.SUBTITLE_SOURCE_OPTIONS[index]))
        },
    )
    switchRow(
        title = stringResource(R.string.island_card_divider),
        subtitle = mark(IslandPreviewField.Divider) + stringResource(R.string.island_card_divider_hint),
        checked = card.divider,
        enabled = enabled,
        onCheckedChange = { onCardChange(card.copy(divider = it)) },
    )
    if (card.divider) {
        switchRow(
            title = stringResource(R.string.island_card_content_divider),
            subtitle = stringResource(R.string.island_card_content_divider_hint),
            checked = card.contentDivider,
            enabled = enabled,
            onCheckedChange = { onCardChange(card.copy(contentDivider = it)) },
        )
    }
    colorRow(
        title = stringResource(R.string.island_card_title_color),
        color = card.titleColor,
        onClick = { onPickColor(NotificationCardColor.Title) },
        onReset = { onCardChange(card.copy(titleColor = null)) },
    )
    colorRow(
        title = stringResource(R.string.island_card_content_color),
        color = card.contentColor,
        onClick = { onPickColor(NotificationCardColor.Content) },
        onReset = { onCardChange(card.copy(contentColor = null)) },
    )
    switchRow(
        title = stringResource(R.string.island_card_narrow_font),
        subtitle = stringResource(R.string.island_card_narrow_font_hint),
        checked = card.narrowFont,
        enabled = enabled,
        onCheckedChange = { onCardChange(card.copy(narrowFont = it)) },
    )
    inputRow(
        label = stringResource(R.string.island_card_hint),
        value = card.hint,
        onValueChange = { onCardChange(card.copy(hint = it)) },
        placeholder = stringResource(R.string.island_card_hint_placeholder),
        subtitle = mark(IslandPreviewField.Hint) + stringResource(R.string.island_card_hint_hint),
    )
    inputRow(
        label = stringResource(R.string.island_card_hint_subtitle),
        value = card.hintSubtitle,
        onValueChange = { onCardChange(card.copy(hintSubtitle = it)) },
        placeholder = stringResource(R.string.island_card_hint_subtitle_placeholder),
        subtitle = stringResource(R.string.island_card_hint_subtitle_hint),
    )
    inputRow(
        label = stringResource(R.string.island_card_hint_content),
        value = card.hintContent,
        onValueChange = { onCardChange(card.copy(hintContent = it)) },
        placeholder = stringResource(R.string.island_card_hint_content_placeholder),
        subtitle = stringResource(R.string.island_card_hint_content_hint),
    )
    inputRow(
        label = stringResource(R.string.island_card_hint_sub_content),
        value = card.hintSubContent,
        onValueChange = { onCardChange(card.copy(hintSubContent = it)) },
        placeholder = stringResource(R.string.island_card_hint_sub_content_placeholder),
        subtitle = stringResource(R.string.island_card_hint_sub_content_hint),
    )
}

/** 预设里可单独取色的卡片文字行。 */
internal enum class NotificationCardColor { Title, Content }

@Composable
private fun iconLabel(icon: IslandCardIcon): String = when (icon) {
    IslandCardIcon.LEFT -> stringResource(R.string.island_card_icon_left)
    IslandCardIcon.RIGHT -> stringResource(R.string.island_card_icon_right)
    IslandCardIcon.NONE -> stringResource(R.string.island_card_icon_none)
}

@Composable
private fun sourceLabel(source: IslandTextSource): String = when (source) {
    IslandTextSource.CAPSULE -> stringResource(R.string.island_card_source_capsule)
    IslandTextSource.TITLE -> stringResource(R.string.island_card_source_title)
    IslandTextSource.TEXT -> stringResource(R.string.island_card_source_text)
    IslandTextSource.NONE -> stringResource(R.string.island_card_source_none)
}
