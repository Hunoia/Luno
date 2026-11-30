package hunoia.luno.ui.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.R
import hunoia.luno.config.model.IslandCard
import hunoia.luno.config.model.IslandCardIcon
import hunoia.luno.config.model.IslandTextSource
import hunoia.luno.ui.component.row.LunoGroupScope

/**
 * 展开态大卡五行（图标位置 / 展开主行 / 展开副行 / 分割线 / 底部提示），写入
 * [hunoia.luno.config.model.NotificationIslandStyle.card]。
 *
 * 只管展开态：收起态浮岛由 [islandLayoutRows] 的 `IslandLayout` 渲染，两套字段互不覆盖。
 * 只暴露实测生效的槽位（2026-12 真机）：卡片正文来自 `iconTextInfo` / `baseInfo`。
 */
@Composable
fun LunoGroupScope.islandCardRows(
    card: IslandCard,
    enabled: Boolean,
    onCardChange: (IslandCard) -> Unit,
) {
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
        subtitle = stringResource(R.string.island_card_title_source_hint),
        options = IslandCard.TITLE_SOURCE_OPTIONS.map { sourceLabel(it) },
        selectedIndex = IslandCard.TITLE_SOURCE_OPTIONS.indexOf(card.titleSource).coerceAtLeast(0),
        enabled = enabled,
        onSelect = { index ->
            onCardChange(card.copy(titleSource = IslandCard.TITLE_SOURCE_OPTIONS[index]))
        },
    )
    dropdownRow(
        title = stringResource(R.string.island_card_subtitle_source),
        subtitle = stringResource(R.string.island_card_subtitle_source_hint),
        options = IslandCard.SUBTITLE_SOURCE_OPTIONS.map { sourceLabel(it) },
        selectedIndex = IslandCard.SUBTITLE_SOURCE_OPTIONS.indexOf(card.subtitleSource).coerceAtLeast(0),
        enabled = enabled,
        onSelect = { index ->
            onCardChange(card.copy(subtitleSource = IslandCard.SUBTITLE_SOURCE_OPTIONS[index]))
        },
    )
    switchRow(
        title = stringResource(R.string.island_card_divider),
        subtitle = stringResource(R.string.island_card_divider_hint),
        checked = card.divider,
        enabled = enabled,
        onCheckedChange = { onCardChange(card.copy(divider = it)) },
    )
    inputRow(
        label = stringResource(R.string.island_card_hint),
        value = card.hint,
        onValueChange = { onCardChange(card.copy(hint = it)) },
        placeholder = stringResource(R.string.island_card_hint_placeholder),
        subtitle = stringResource(R.string.island_card_hint_hint),
    )
}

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
