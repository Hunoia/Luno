package hunoia.luno.settings.notification

import androidx.annotation.StringRes
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationActionSlot
import hunoia.luno.config.model.notification.NotificationActionSource
import hunoia.luno.config.model.notification.NotificationActionStyle
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.settings.R
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * 岛的形态模板（只决定结构：islandProperty / 按钮槽位 / 进度组件）。
 *
 * 文案、颜色、图标、按钮文字等「内容」仍由用户在模板下自定义；所有模板只写入现有
 * `NotificationStyle` 字段，不引入新的持久化字段。
 */
internal enum class IslandFormId {
    Info,
    Action,
    HintAction,
    Progress,
    Custom,
}

internal data class IslandFormSpec(
    val id: IslandFormId,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val icon: LunoIcon,
)

internal object IslandFormTemplates {

    val all: List<IslandFormSpec> = listOf(
        IslandFormSpec(
            id = IslandFormId.Info,
            titleRes = R.string.island_form_info,
            descriptionRes = R.string.island_form_info_hint,
            icon = LunoIcons.Info,
        ),
        IslandFormSpec(
            id = IslandFormId.Action,
            titleRes = R.string.island_form_action,
            descriptionRes = R.string.island_form_action_hint,
            icon = LunoIcons.TouchApp,
        ),
        IslandFormSpec(
            id = IslandFormId.HintAction,
            titleRes = R.string.island_form_hint_action,
            descriptionRes = R.string.island_form_hint_action_hint,
            icon = LunoIcons.Message,
        ),
        IslandFormSpec(
            id = IslandFormId.Progress,
            titleRes = R.string.island_form_progress,
            descriptionRes = R.string.island_form_progress_hint,
            icon = LunoIcons.Speed,
        ),
        IslandFormSpec(
            id = IslandFormId.Custom,
            titleRes = R.string.island_form_custom,
            descriptionRes = R.string.island_form_custom_hint,
            icon = LunoIcons.Tune,
        ),
    )

    fun iconOf(id: IslandFormId): LunoIcon = all.firstOrNull { it.id == id }?.icon ?: LunoIcons.Tune

    /** 从现有样式推断形态；非超级岛 / 无法归类时视为自由组合。 */
    fun detect(style: NotificationStyle): IslandFormId {
        if (!style.usesIsland) return IslandFormId.Custom
        val visible = style.actionSlots().filter { it.visible }
        return when {
            style.island.progress.mode != IslandProgressMode.OFF && visible.isEmpty() -> IslandFormId.Progress
            visible.isEmpty() && style.island.islandProperty == IslandPropertyMode.INFO -> IslandFormId.Info
            visible.any { it.place == NotificationActionPlace.HINT } -> IslandFormId.HintAction
            visible.isNotEmpty() -> IslandFormId.Action
            style.island.islandProperty == IslandPropertyMode.INFO -> IslandFormId.Info
            else -> IslandFormId.Custom
        }
    }

    /**
     * 套用形态：只改结构字段（模式 / islandProperty / 按钮槽位 / 进度策略），
     * 保留用户已填的文案、颜色、图标等内容。
     */
    fun apply(id: IslandFormId, style: NotificationStyle): NotificationStyle = when (id) {
        IslandFormId.Custom -> style

        IslandFormId.Info ->
            style
                .copy(mode = NotificationMode.ISLAND)
                .withIslandStructure(
                    property = IslandPropertyMode.INFO,
                    progressMode = IslandProgressMode.OFF,
                    slots = hiddenSlots(),
                )

        IslandFormId.Action ->
            style
                .copy(mode = NotificationMode.ISLAND)
                .withIslandStructure(
                    property = IslandPropertyMode.ACTION,
                    progressMode = IslandProgressMode.OFF,
                    slots = listOf(
                        rowSlot(NotificationActionSource.CALLER_FIRST),
                        rowSlot(NotificationActionSource.CALLER_SECOND),
                    ),
                )

        IslandFormId.HintAction ->
            style
                .copy(mode = NotificationMode.ISLAND)
                .withIslandStructure(
                    property = IslandPropertyMode.ACTION,
                    progressMode = IslandProgressMode.OFF,
                    slots = listOf(
                        NotificationActionSlot(
                            source = NotificationActionSource.CALLER_FIRST,
                            place = NotificationActionPlace.HINT,
                            visible = true,
                        ),
                        NotificationActionSlot(
                            source = NotificationActionSource.CALLER_SECOND,
                            visible = false,
                        ),
                    ),
                )

        IslandFormId.Progress ->
            style
                .copy(mode = NotificationMode.ISLAND)
                .withIslandStructure(
                    property = IslandPropertyMode.INFO,
                    progressMode = IslandProgressMode.FOLLOW,
                    slots = hiddenSlots(),
                )
    }

    /** 新建预设时的初始样式（超级岛 + 形态结构）。 */
    fun initialStyle(id: IslandFormId): NotificationStyle = apply(id, NotificationStyle(mode = NotificationMode.ISLAND))

    private fun hiddenSlots(): List<NotificationActionSlot> = NotificationActionStyle.DEFAULT_SLOTS.map {
        it.copy(visible = false)
    }

    private fun rowSlot(source: NotificationActionSource): NotificationActionSlot = NotificationActionSlot(
        source = source,
        place = NotificationActionPlace.ROW,
        visible = true,
    )

    private fun NotificationStyle.withIslandStructure(
        property: IslandPropertyMode,
        progressMode: IslandProgressMode,
        slots: List<NotificationActionSlot>,
    ): NotificationStyle = copy(
        island = island.copy(
            islandProperty = property,
            progress = island.progress.copy(mode = progressMode),
        ),
        actions = actions.copy(slots = slots),
    )
}
