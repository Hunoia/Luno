package hunoia.luno.capability.notify

import android.content.Context
import hunoia.luno.config.model.notification.NotificationActionPalette
import hunoia.luno.config.model.notification.NotificationActionPlace
import hunoia.luno.config.model.notification.NotificationIslandStyle
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.config.model.notification.resolveActions
import hunoia.luno.core.domain.IslandHint
import hunoia.luno.core.domain.NotificationActionSpec
import hunoia.luno.core.domain.NotificationActionTarget
import hunoia.luno.core.domain.NotificationSpec

/** 解析后的按钮 + 它该落在哪一行。 */
internal data class PlacedAction(
    val action: NotificationActionSpec,
    val place: NotificationActionPlace,
)

/**
 * 预设按钮解析：来源（调用方 / 预设动作）→ 文案模板 → 图标 → 配色 → 收起行为，
 * 以及底部提示行（`hintInfo`）的组装。
 *
 * 调用方只声明动作语义；形态 / 样式 / 显隐 / 排序 / 图标 / 文案模板都在预设里。
 */
internal object NotificationActionResolver {

    fun resolve(
        context: Context,
        spec: NotificationSpec,
        style: NotificationStyle,
        tokens: Map<String, String>,
    ): List<PlacedAction> {
        // 强调色优先级与岛标题一致：预设覆盖 > 调用方（如习惯色）。
        val accent = style.accentColor ?: spec.accentColor
        return style.actions.resolveActions(spec.actions).mapNotNull { resolved ->
            val fallbackTitle = resolved.action.title.ifBlank {
                when (resolved.action.target) {
                    NotificationActionTarget.Dismiss ->
                        context.getString(R.string.notification_action_dismiss)

                    NotificationActionTarget.Collapse ->
                        context.getString(R.string.notification_action_collapse_island)

                    else -> context.getString(R.string.notification_action_default_title)
                }
            }
            val title = NotificationTextRenderer.render(
                resolved.titleTemplate,
                tokens,
                mapOf("actionTitle" to fallbackTitle),
            )
            if (title.isBlank()) return@mapNotNull null
            val colors = NotificationActionPalette.resolve(
                style = resolved.buttonStyle,
                backgroundColor = resolved.backgroundColor,
                textColor = resolved.textColor,
                accentColor = accent,
            )
            PlacedAction(
                action = resolved.action.copy(
                    title = title,
                    iconPath = resolved.iconPath,
                    collapseOnClick = resolved.collapseOnClick
                        ?: resolved.action.collapseOnClick
                        ?: style.actions.defaultCollapseOnClick,
                    bgColor = colors.background,
                    titleColor = colors.title,
                ),
                place = resolved.place,
            )
        }
    }

    /**
     * 底部提示行：有 HINT 槽位 / 副标题 / 标签底色才渲染。
     *
     * - 副标题非空 → 圆头图文按钮组件（`type=2`）：标题 + 副标题 + 两段前置文本；
     * - 否则 → 图文标签组件（`type=1`）：标签文字只用显式填写的 `hintContent`，
     *   留空不写标签（不能回退成动作标题，否则会和右侧动作按钮重复显示同一段文字）。
     */
    fun islandHint(
        context: Context,
        spec: NotificationSpec,
        style: NotificationStyle,
        tokens: Map<String, String>,
        island: NotificationIslandStyle,
    ): IslandHint? {
        val action = resolve(context, spec, style, tokens)
            .firstOrNull { it.place == NotificationActionPlace.HINT }
            ?.action
        val card = island.card
        if (
            action == null &&
            card.hintTemplate.isBlank() &&
            card.hintSubtitleTemplate.isBlank() &&
            card.hintContentTemplate.isBlank() &&
            card.hintBgColor == null
        ) {
            return null
        }
        val round = card.hintSubtitleTemplate.isNotBlank()
        return IslandHint(
            title = card.hintTemplate,
            subTitle = card.hintSubtitleTemplate,
            content = card.hintContentTemplate,
            subContent = card.hintSubContentTemplate,
            type = if (round) IslandHint.TYPE_ROUND_BUTTON else IslandHint.TYPE_TAG,
            bgColor = card.hintBgColor,
            action = action,
        )
    }
}
