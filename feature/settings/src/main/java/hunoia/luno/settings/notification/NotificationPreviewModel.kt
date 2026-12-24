package hunoia.luno.settings.notification

import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.config.model.notification.NotificationActionButtonStyle
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationActionSource
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.notification.PresetActionKind
import hunoia.luno.core.domain.NotificationTemplate

/** 预览里的一个按钮：已套模板的文案 + 位置 + 呈现样式。 */
internal data class PreviewAction(
    val title: String,
    val place: NotificationActionPlace,
    val buttonStyle: NotificationActionButtonStyle,
    val backgroundColor: Int?,
    val textColor: Int?,
    val iconPath: String? = null,
)

/**
 * 预览用的渲染结果：把当前预设样式 + 试发参数套上模板后的真实文案 / 结构。
 *
 * 纯函数（不碰 Android / Compose），预览 UI 与测试共用，避免预览和实际投递走两套逻辑。
 */
internal data class NotificationPreviewModel(
    val mode: NotificationModeLabel,
    val title: String,
    val text: String,
    val capsule: String,
    val ticker: String,
    val cardTitle: String,
    val cardSubtitle: String,
    val cardExtras: List<String>,
    val hintTitle: String,
    val hintSubtitle: String,
    val hintContent: String,
    val hintSubContent: String,
    val hintBgColor: Int?,
    val rowActions: List<PreviewAction>,
    val hintAction: PreviewAction?,
    val progressPercent: Int?,
    val hasProgress: Boolean,
    val isInfoOnly: Boolean,
    val hasDivider: Boolean,
    val cardIcon: IslandCardIcon,
) {
    enum class NotificationModeLabel { Standard, Live, Island, Toast }
}

internal object NotificationPreviewModelFactory {

    fun build(
        style: NotificationStyle,
        payload: NotificationTestPayload,
        dismissActionLabel: String = "",
        collapseActionLabel: String = "",
    ): NotificationPreviewModel {
        val placeholders = payload.placeholderMap
        val title = NotificationTemplate.render(style.titleTemplate, payload.title, placeholders)
        val text = NotificationTemplate.render(style.textTemplate, payload.text, placeholders)
        val capsuleMaxChars = style.capsuleMaxChars ?: payload.kind.defaultCapsuleMaxChars
        val capsule = NotificationTemplate.capsule(
            style.capsuleTemplate,
            payload.capsule,
            text,
            capsuleMaxChars,
            placeholders,
        )
        val ticker = NotificationTemplate.render(
            style.island.tickerTemplate,
            capsule,
            placeholders,
        )
        val card = style.island.card
        val cardTitle = when (card.titleSource) {
            IslandTextSource.CAPSULE -> capsule
            IslandTextSource.TITLE -> title
            IslandTextSource.TEXT -> text
            IslandTextSource.NONE -> ""
        }
        val cardSubtitle = when (card.subtitleSource) {
            IslandTextSource.CAPSULE -> capsule
            IslandTextSource.TITLE -> title
            IslandTextSource.TEXT -> text
            IslandTextSource.NONE -> ""
        }
        val extras = listOf(
            card.subTitleTemplate,
            card.extraTitleTemplate,
            card.specialTitleTemplate,
        ).map { NotificationTemplate.render(it, "", placeholders) }.filter { it.isNotBlank() }

        val callerActions = payload.actions.filter { it.title.isNotBlank() }
        val presetActions = style.presetActions()
        val slots = style.actionSlots()
        val resolved = buildList {
            slots.forEach { slot ->
                if (!slot.visible) return@forEach
                val source = when (slot.source) {
                    NotificationActionSource.CALLER_FIRST -> callerActions.getOrNull(0)
                    NotificationActionSource.CALLER_SECOND -> callerActions.getOrNull(1)
                    NotificationActionSource.PRESET_FIRST -> null
                    NotificationActionSource.PRESET_SECOND -> null
                }
                val fallbackTitle = source?.title ?: presetActionTitle(style, slot.source, dismissActionLabel, collapseActionLabel)
                val actionTitle = NotificationTemplate.render(slot.titleTemplate, fallbackTitle, placeholders)
                if (actionTitle.isBlank()) return@forEach
                val presetIcon = when (slot.source) {
                    NotificationActionSource.PRESET_FIRST -> presetActions.getOrNull(0)?.iconPath
                    NotificationActionSource.PRESET_SECOND -> presetActions.getOrNull(1)?.iconPath
                    else -> null
                }
                add(
                    PreviewAction(
                        title = actionTitle,
                        place = slot.place,
                        buttonStyle = slot.buttonStyle,
                        backgroundColor = slot.backgroundColor,
                        textColor = slot.textColor,
                        iconPath = slot.iconPath ?: presetIcon,
                    ),
                )
            }
        }
        val rowActions = resolved.filter { it.place == NotificationActionPlace.ROW }.take(2)
        val hintAction = resolved.firstOrNull { it.place == NotificationActionPlace.HINT }
        val hintTitle = card.hint
        val hintSubtitle = card.hintSubtitle
        val hintContent = card.hintContent
        val hintSubContent = card.hintSubContent

        val progressPercent = when (style.island.progress.mode) {
            IslandProgressMode.FIXED -> style.island.progress.fixedPercent.coerceIn(0, 100)

            IslandProgressMode.FOLLOW -> if (payload.progressEnabled && payload.progressTarget > 0) {
                (payload.progressCount.coerceIn(0, payload.progressTarget) * 100) / payload.progressTarget
            } else {
                null
            }

            IslandProgressMode.OFF -> null
        }
        val visibleSlots = slots.count { it.visible }
        return NotificationPreviewModel(
            mode = when (style.mode) {
                hunoia.luno.config.model.notification.NotificationMode.STANDARD ->
                    NotificationPreviewModel.NotificationModeLabel.Standard

                hunoia.luno.config.model.notification.NotificationMode.LIVE ->
                    NotificationPreviewModel.NotificationModeLabel.Live

                hunoia.luno.config.model.notification.NotificationMode.ISLAND ->
                    NotificationPreviewModel.NotificationModeLabel.Island

                hunoia.luno.config.model.notification.NotificationMode.TOAST ->
                    NotificationPreviewModel.NotificationModeLabel.Toast
            },
            title = title,
            text = text,
            capsule = capsule,
            ticker = ticker,
            cardTitle = cardTitle,
            cardSubtitle = cardSubtitle,
            cardExtras = extras,
            hintTitle = hintTitle,
            hintSubtitle = hintSubtitle,
            hintContent = hintContent,
            hintSubContent = hintSubContent,
            hintBgColor = card.hintBgColor,
            rowActions = rowActions,
            hintAction = hintAction,
            progressPercent = progressPercent,
            hasProgress = style.island.progress.mode != IslandProgressMode.OFF,
            isInfoOnly = visibleSlots == 0 && style.island.islandProperty !=
                hunoia.luno.config.model.notification.IslandPropertyMode.ACTION,
            hasDivider = card.divider,
            cardIcon = card.icon,
        )
    }

    private fun presetActionTitle(
        style: NotificationStyle,
        source: NotificationActionSource,
        dismissActionLabel: String,
        collapseActionLabel: String,
    ): String {
        val index = when (source) {
            NotificationActionSource.PRESET_FIRST -> 0
            NotificationActionSource.PRESET_SECOND -> 1
            else -> return ""
        }
        val preset = style.presetActions().getOrNull(index) ?: return ""
        return preset.title.ifBlank {
            when (preset.kind) {
                PresetActionKind.DISMISS -> dismissActionLabel
                PresetActionKind.COLLAPSE -> collapseActionLabel
            }
        }
    }
}
