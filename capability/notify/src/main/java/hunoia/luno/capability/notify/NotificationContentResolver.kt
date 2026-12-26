package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.NotificationSpec
import hunoia.luno.core.domain.NotificationTemplate

/** 一条通知渲染后的文案与超时结果（门面 / 岛 / 通知栏共用同一份解析）。 */
internal data class ResolvedNotificationContent(
    val title: String,
    val text: String,
    val bigText: String,
    val capsule: String,
    val capsuleMaxChars: Int,
    val subText: String,
    val toastText: String,
    val liveCriticalText: String,
    val timeoutSeconds: Int,
)

/**
 * 通知文案解析：模板渲染、胶囊截断、超时换算。
 *
 * 纯 JVM 逻辑（不碰 Android）；调用方提供占位表，门面不按通知类型写业务分支。
 * 所有模板结果为空即不显示（不做旧式 fallback）。
 */
internal object NotificationContentResolver {

    fun resolve(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): ResolvedNotificationContent {
        val capsuleMaxChars = style.capsuleMaxChars ?: spec.kind.defaultCapsuleMaxChars
        val tokens = NotificationTextRenderer.tokens(spec.content, capsuleMaxChars)
        val title = NotificationTextRenderer.render(style.shade.titleTemplate, tokens)
        val text = NotificationTextRenderer.render(style.shade.textTemplate, tokens)
        val bigText = if (style.shade.textTemplate.isNotBlank()) {
            spec.content.bigText ?: text
        } else {
            ""
        }
        val subText = NotificationTextRenderer.render(style.shade.subTextTemplate, tokens)
        val toastText = NotificationTextRenderer.render(style.toastTextTemplate, tokens)
        val liveCriticalText = NotificationTextRenderer.render(
            style.live.shortCriticalTextTemplate,
            tokens,
        )
        return ResolvedNotificationContent(
            title = title,
            text = text,
            bigText = bigText,
            capsule = NotificationTemplate.truncate(spec.content.capsuleText, capsuleMaxChars),
            capsuleMaxChars = capsuleMaxChars,
            subText = subText,
            toastText = toastText,
            liveCriticalText = liveCriticalText,
            timeoutSeconds = resolveTimeoutSeconds(spec, style),
        )
    }

    /** 超时解析：调用方显式值 → 预设值 → 一次性通知兜底。 */
    fun resolveTimeoutSeconds(
        spec: NotificationSpec,
        style: NotificationStyle,
    ): Int {
        val configured = spec.timeoutSeconds ?: style.timeoutSeconds
        if (configured > 0) return configured
        return if (spec.ongoing) 0 else spec.oneShotTimeoutFallbackSeconds
    }

    /** 模板渲染统一入口（岛 / 提示 / 动作文案都走这里）。 */
    fun render(
        template: String,
        fallback: String,
        placeholders: Map<String, String>,
    ): String = NotificationTemplate.render(template, fallback, placeholders)
}
