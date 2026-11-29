package hunoia.luno.core.domain

/**
 * 通知文案模板渲染（纯函数，JVM 单测覆盖）。
 *
 * 约定与识别器一致：未知占位**原样保留**，不是静默删掉——用户写错占位时能在通知里看到，
 * 而不是得到一条空文案。
 */
object NotificationTemplate {

    /**
     * 渲染 [template]；模板为空（或渲染后为空）时用 [fallback]。
     *
     * [placeholders] 的键不带花括号，如 `name` → `{name}`。
     */
    fun render(
        template: String,
        fallback: String,
        placeholders: Map<String, String>,
    ): String {
        if (template.isBlank()) return fallback
        var rendered = template
        for ((key, value) in placeholders) {
            rendered = rendered.replace("{$key}", value)
        }
        return rendered.ifBlank { fallback }
    }

    /** 胶囊 / 状态栏短文案截断；[maxChars] ≤ 0 = 不截断。 */
    fun truncate(
        text: String,
        maxChars: Int,
    ): String = if (maxChars <= 0) text else text.take(maxChars)

    /**
     * 胶囊文案：模板 → 直给值 → 正文截断。三道回退与识别通知的既有语义一致。
     */
    fun capsule(
        template: String,
        capsuleText: String,
        text: String,
        maxChars: Int,
        placeholders: Map<String, String>,
    ): String {
        val base = if (capsuleText.isNotBlank()) capsuleText else text
        val rendered = render(template, base, placeholders)
        return truncate(rendered, maxChars)
    }
}
