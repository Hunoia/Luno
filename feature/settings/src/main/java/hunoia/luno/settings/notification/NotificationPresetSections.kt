package hunoia.luno.settings.notification

import androidx.annotation.StringRes
import hunoia.luno.config.model.notification.NotificationKind
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.settings.R

/**
 * 预设编辑页的分区 id（顺序即页面顺序）。
 *
 * 分组可见性统一由 [NotificationPresetSections] 声明，所有分区保持展开，
 * 页面不再散落 `if (!style.usesToast)` 之类的判断（参考 HyperIsland 的 ConfigSectionRegistry）。
 */
internal enum class NotificationPresetSectionId {
    Name,
    Mode,
    Icon,
    Behavior,
    Live,
    Aggregation,
    IslandBasic,
    IslandLayout,
    IslandSmall,
    IslandColor,
    IslandExperiments,
}

internal data class NotificationPresetSectionSpec(
    val id: NotificationPresetSectionId,
    @StringRes val titleRes: Int,
    val visible: (NotificationStyle, List<NotificationKind>, IslandFormId) -> Boolean,
)

internal object NotificationPresetSections {

    val all: List<NotificationPresetSectionSpec> = listOf(
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.Name,
            titleRes = R.string.notification_preset_name,
            visible = { _, _, _ -> true },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.Mode,
            titleRes = R.string.notification_display_mode_group,
            visible = { _, _, _ -> true },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.Icon,
            titleRes = R.string.notification_style_icon_group,
            visible = { style, _, _ -> !style.usesToast },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.Behavior,
            titleRes = R.string.notification_display_behavior_group,
            visible = { style, _, _ -> !style.usesToast },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.Live,
            titleRes = R.string.notification_live_group,
            visible = { style, _, _ ->
                style.mode == NotificationMode.LIVE || style.mode == NotificationMode.ISLAND
            },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.Aggregation,
            titleRes = R.string.notification_aggregation_group,
            visible = { style, _, _ -> !style.usesToast },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.IslandBasic,
            titleRes = R.string.notification_display_island_group,
            visible = { style, _, _ -> style.usesIsland },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.IslandLayout,
            titleRes = R.string.island_layout_group,
            visible = { style, _, _ -> style.usesIsland },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.IslandSmall,
            titleRes = R.string.island_small_group,
            visible = { style, _, _ -> style.usesIsland },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.IslandColor,
            titleRes = R.string.notification_display_color_group,
            visible = { style, _, _ -> style.usesIsland },
        ),
        NotificationPresetSectionSpec(
            id = NotificationPresetSectionId.IslandExperiments,
            titleRes = R.string.notification_island_experiments_group,
            visible = { style, _, _ -> style.usesIsland },
        ),
    )

    fun visible(
        style: NotificationStyle,
        channelKinds: List<NotificationKind>,
        form: IslandFormId = IslandFormTemplates.detect(style),
    ): List<NotificationPresetSectionSpec> = all.filter { it.visible(style, channelKinds, form) }
}

/** 该形态是否开放按钮 / 预设动作编辑（纯信息与纯进度形态不显示按钮分区）。 */
internal fun IslandFormId.supportsActions(): Boolean = when (this) {
    IslandFormId.Action, IslandFormId.HintAction, IslandFormId.Custom -> true
    IslandFormId.Info, IslandFormId.Progress -> false
}
