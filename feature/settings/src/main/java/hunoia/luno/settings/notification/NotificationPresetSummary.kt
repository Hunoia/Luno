package hunoia.luno.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.config.model.notification.NotificationDisplaySettings
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.settings.R

/**
 * 预设列表行的摘要工具（设置页用）。
 *
 * 只描述「摘要里显示什么」，不参与编辑；样式细节以预设编辑页为准。
 */

/** 引用计数：全局 / 各类型（包含 Toast）各算一处；识别规则引用由调用方另加。 */
internal fun usageCount(display: NotificationDisplaySettings, id: String): Int = (if (display.globalPresetId == id) 1 else 0) +
    display.kindPresetIds.count { it.value == id } +
    if (
        display.kindPresetIds[NotificationKind.PROMPT] == null &&
        display.presetFor(NotificationKind.PROMPT).id == id
    ) {
        1
    } else {
        0
    }

/**
 * 预设行摘要：按模式只显示真正生效的部分。
 *
 * 标准不再显示岛卡版式，实时显示胶囊长度，超级岛才显示图标位置与文本行。
 */
@Composable
internal fun presetLayoutSummary(style: NotificationStyle): String = when (style.mode) {
    NotificationMode.STANDARD -> if (style.icon.isNullOrBlank()) {
        stringResource(R.string.notification_preset_summary_icon_default)
    } else {
        stringResource(R.string.notification_preset_summary_icon_custom)
    }

    NotificationMode.LIVE -> stringResource(
        R.string.notification_preset_summary_live,
        capsuleCharsLabel(style.capsuleMaxChars),
    )

    NotificationMode.ISLAND -> islandLayoutSummary(style)

    NotificationMode.TOAST -> stringResource(R.string.notification_preset_summary_toast)
}

@Composable
private fun islandLayoutSummary(style: NotificationStyle): String {
    val card = style.island.card
    val icon = stringResource(
        when (card.icon) {
            IslandCardIcon.LEFT -> R.string.notification_preset_layout_icon_left
            IslandCardIcon.RIGHT -> R.string.notification_preset_layout_icon_right
            IslandCardIcon.NONE -> R.string.notification_preset_layout_icon_none
        },
    )
    val lines = if (card.subtitleSource == IslandTextSource.NONE) {
        stringResource(R.string.notification_preset_layout_single)
    } else {
        stringResource(
            R.string.notification_preset_layout_lines,
            sourceShortLabel(card.titleSource),
            sourceShortLabel(card.subtitleSource),
        )
    }
    return stringResource(R.string.notification_preset_layout_summary, icon, lines)
}

@Composable
private fun capsuleCharsLabel(chars: Int?): String = when {
    chars == null -> stringResource(R.string.notification_style_capsule_chars_default)
    chars <= 0 -> stringResource(R.string.notification_style_capsule_chars_none)
    else -> pluralStringResource(R.plurals.notification_style_capsule_chars_value, chars, chars)
}

/** 文本来源的短标签（摘要里用，不是下拉项）。 */
@Composable
private fun sourceShortLabel(source: IslandTextSource): String = stringResource(
    when (source) {
        IslandTextSource.CAPSULE -> R.string.island_card_source_capsule
        IslandTextSource.TITLE -> R.string.island_card_source_title
        IslandTextSource.TEXT -> R.string.island_card_source_text
        IslandTextSource.NONE -> R.string.island_card_source_none
    },
)
