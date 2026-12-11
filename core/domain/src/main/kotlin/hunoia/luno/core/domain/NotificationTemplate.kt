package hunoia.luno.core.domain

/**
 * 通知文案模板渲染（纯函数，JVM 单测覆盖）。
 *
 * 占位约定：
 * - 调用方提供的 token 替换成值；
 * - 调用方**没提供**的 token 直接删除，不把 `{name}` 这种字面量露给用户——
 *   预设可能被多个通知类型引用，模板里混入别的类型的占位是常态；
 * - 渲染结果 trim；为空则回退直给文案。
 */
object NotificationTemplate {

    /** 占位 token：`{name}` / `{value}` / `{count}` / `{1}` 这类字母或数字开头的 token。 */
    private val TOKEN = Regex("""\{([A-Za-z0-9][A-Za-z0-9_]*)\}""")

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
        val rendered = TOKEN.replace(template) { match ->
            placeholders[match.groupValues[1]].orEmpty()
        }.trim()
        return rendered.ifBlank { fallback }
    }

    /** 模板里调用方没提供的 token（去重）；调用方只用来记日志 / 调试。 */
    fun unresolvedTokens(
        template: String,
        placeholders: Map<String, String>,
    ): List<String> {
        if (template.isBlank()) return emptyList()
        return TOKEN.findAll(template)
            .map { it.groupValues[1] }
            .filterNot { it in placeholders }
            .distinct()
            .toList()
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
