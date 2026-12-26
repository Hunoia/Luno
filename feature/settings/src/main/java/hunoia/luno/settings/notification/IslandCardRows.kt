package hunoia.luno.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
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
    onPickColor: (NotificationColorTarget) -> Unit,
    highlight: IslandPreviewField? = null,
    placeholders: List<NotificationPlaceholder> = emptyList(),
    templateInsert: TemplateInsert? = null,
    onRequestInsert: (String, String) -> Unit = { _, _ -> },
    onConsumeInsert: () -> Unit = {},
) {
    fun mark(field: IslandPreviewField): String = if (highlight == field) "▶ " else ""
    item { shape ->
        CompactChoiceBlock(
            title = stringResource(R.string.island_card_icon),
            options = IslandCard.ICON_OPTIONS.map { iconLabel(it) },
            selectedIndex = IslandCard.ICON_OPTIONS.indexOf(card.icon).coerceAtLeast(0),
            shape = shape,
            onSelect = { index ->
                if (enabled) onCardChange(card.copy(icon = IslandCard.ICON_OPTIONS[index]))
            },
        )
    }
    inputRow(
        label = mark(IslandPreviewField.Title) + stringResource(R.string.island_card_title_template),
        value = card.titleTemplate,
        onValueChange = { if (enabled) onCardChange(card.copy(titleTemplate = it)) },
        placeholder = stringResource(R.string.island_card_title_template_placeholder),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_title", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_title" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    inputRow(
        label = mark(IslandPreviewField.Subtitle) + stringResource(R.string.island_card_subtitle_template),
        value = card.subtitleTemplate,
        onValueChange = { if (enabled) onCardChange(card.copy(subtitleTemplate = it)) },
        placeholder = stringResource(R.string.island_card_subtitle_template_placeholder),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_subtitle", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_subtitle" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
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
        onClick = { onPickColor(NotificationColorTarget.CardTitle) },
        onReset = { onCardChange(card.copy(titleColor = null)) },
    )
    colorRow(
        title = stringResource(R.string.island_card_content_color),
        color = card.contentColor,
        onClick = { onPickColor(NotificationColorTarget.CardContent) },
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
        value = card.hintTemplate,
        onValueChange = { onCardChange(card.copy(hintTemplate = it)) },
        placeholder = stringResource(R.string.island_card_hint_placeholder),
        subtitle = mark(IslandPreviewField.Hint) + stringResource(R.string.island_card_hint_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_hint", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_hint" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    inputRow(
        label = stringResource(R.string.island_card_hint_subtitle),
        value = card.hintSubtitleTemplate,
        onValueChange = { onCardChange(card.copy(hintSubtitleTemplate = it)) },
        placeholder = stringResource(R.string.island_card_hint_subtitle_placeholder),
        subtitle = stringResource(R.string.island_card_hint_subtitle_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_hint_subtitle", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_hint_subtitle" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    inputRow(
        label = stringResource(R.string.island_card_hint_content),
        value = card.hintContentTemplate,
        onValueChange = { onCardChange(card.copy(hintContentTemplate = it)) },
        placeholder = stringResource(R.string.island_card_hint_content_placeholder),
        subtitle = stringResource(R.string.island_card_hint_content_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_hint_content", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_hint_content" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    inputRow(
        label = stringResource(R.string.island_card_hint_sub_content),
        value = card.hintSubContentTemplate,
        onValueChange = { onCardChange(card.copy(hintSubContentTemplate = it)) },
        placeholder = stringResource(R.string.island_card_hint_sub_content_placeholder),
        subtitle = stringResource(R.string.island_card_hint_sub_content_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_hint_sub_content", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_hint_sub_content" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    colorRow(
        title = stringResource(R.string.island_card_hint_bg_color),
        color = card.hintBgColor,
        onClick = { onPickColor(NotificationColorTarget.HintBg) },
        onReset = { onCardChange(card.copy(hintBgColor = null)) },
    )
    inputRow(
        label = stringResource(R.string.island_card_sub_title),
        value = card.subTitleTemplate,
        onValueChange = { onCardChange(card.copy(subTitleTemplate = it)) },
        placeholder = stringResource(R.string.island_card_sub_title_placeholder),
        subtitle = stringResource(R.string.island_card_sub_title_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_sub_title", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_sub_title" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    inputRow(
        label = stringResource(R.string.island_card_extra_title),
        value = card.extraTitleTemplate,
        onValueChange = { onCardChange(card.copy(extraTitleTemplate = it)) },
        placeholder = stringResource(R.string.island_card_extra_title_placeholder),
        subtitle = stringResource(R.string.island_card_extra_title_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_extra_title", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_extra_title" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
    inputRow(
        label = stringResource(R.string.island_card_special_title),
        value = card.specialTitleTemplate,
        onValueChange = { onCardChange(card.copy(specialTitleTemplate = it)) },
        placeholder = stringResource(R.string.island_card_special_title_placeholder),
        subtitle = stringResource(R.string.island_card_special_title_hint),
        trailing = {
            PlaceholderMenuButton(placeholders) {
                onRequestInsert("card_special_title", it.templateToken)
            }
        },
        insertRequest = templateInsert?.takeIf { it.key == "card_special_title" }?.token,
        onInsertRequestConsumed = onConsumeInsert,
    )
}

@Composable
private fun iconLabel(icon: IslandCardIcon): String = when (icon) {
    IslandCardIcon.LEFT -> stringResource(R.string.island_card_icon_left)
    IslandCardIcon.RIGHT -> stringResource(R.string.island_card_icon_right)
    IslandCardIcon.NONE -> stringResource(R.string.island_card_icon_none)
}
