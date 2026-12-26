package hunoia.luno.capability.notify

import hunoia.luno.core.domain.NotificationContent
import hunoia.luno.core.domain.NotificationTemplate

/**
 * 通知文案模板的占位解析。
 *
 * 所有呈现面共用一份 token 表：
 * - 内置直给内容：`{title}` / `{body}` / `{capsule}`，直接取调用方 [NotificationContent]；
 * - 再叠加调用方声明的业务占位；**同名时调用方占位优先**（保留业务语义）；
 * - 动作 / 进度等上下文额外 token 由 [extra] 传入（如 `{actionTitle}` / `{percent}`）。
 *
 * 模板为空或渲染结果为空 = 该文案隐藏，不回退任何值。
 */
internal object NotificationTextRenderer {

    fun tokens(
        content: NotificationContent,
        capsuleMaxChars: Int,
    ): Map<String, String> = buildMap {
        put("title", content.title)
        put("body", content.text)
        put("capsule", NotificationTemplate.truncate(content.capsuleText, capsuleMaxChars))
        putAll(content.placeholders)
    }

    fun render(
        template: String,
        tokens: Map<String, String>,
        extra: Map<String, String> = emptyMap(),
    ): String {
        if (template.isBlank()) return ""
        val merged = buildMap {
            putAll(extra)
            putAll(tokens)
        }
        return NotificationTemplate.render(template, "", merged)
    }
}
