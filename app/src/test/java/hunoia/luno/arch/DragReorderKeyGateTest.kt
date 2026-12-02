package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拖拽排序行组合 key 门禁（ui-guidelines §3.2 行 DSL）。
 *
 * 拖拽换位是「改草稿顺序 → 重组」：如果可拖拽行把条目 id 绑成组合 key，Compose 会把节点
 * 搬到新位置、`pointerInput` 协程随之取消重建，长按拖动在第一次换位当场中断（表现是
 * 「拖一点就弹回」）。规则是 `customRow { }` / `item { }` 不传 key，让 key 跟随位置。
 *
 * 判据按**行内块**匹配而不是文件级：同一页面完全可以既有可拖拽组、又有普通 keyed 组，
 * 文件级判断会逼人拆文件。块 = `customRow(` / `item(` 的参数表 + 紧随的函数体，用括号
 * 配对切出来；配不上直接失败，避免以后改写法后门禁静默失效。
 */
class DragReorderKeyGateTest {

    private val callPattern = Regex("""(?<![\w.])(customRow|item)\s*\(""")

    /** 参数表里出现 `key =` 即视为「绑了 key」；`key = null` 不算。 */
    private val keyArgPattern = Regex("""\bkey\s*=\s*(?!null\b)\S""")

    @Test
    fun `可拖拽排序行不绑条目 id 作 key`() {
        val problems = productionFiles.flatMap { file ->
            val text = file.codeText()
            callPattern.findAll(text).mapNotNull { match ->
                val open = match.range.last
                // `fun item(` / `fun customRow(` 是 DSL 声明本身，不是调用点。
                if (text.substring(maxOf(0, match.range.first - 4), match.range.first) == "fun ") {
                    return@mapNotNull null
                }
                val argsEnd = matchParen(text, open) ?: return@mapNotNull problem(
                    file.repoPath(),
                    text,
                    open,
                    "调用参数表括号配不上，门禁无法判定",
                )
                val args = text.substring(open + 1, argsEnd)
                if (!keyArgPattern.containsMatchIn(args)) return@mapNotNull null
                val bodyOpen = skipWhitespace(text, argsEnd + 1)
                if (bodyOpen >= text.length || text[bodyOpen] != '{') return@mapNotNull null
                val bodyEnd = matchBrace(text, bodyOpen) ?: return@mapNotNull problem(
                    file.repoPath(),
                    text,
                    open,
                    "调用函数体括号配不上，门禁无法判定",
                )
                val body = text.substring(bodyOpen, bodyEnd)
                if (!body.contains("dragReorderPlacement(")) return@mapNotNull null
                problem(
                    file.repoPath(),
                    text,
                    open,
                    "可拖拽行绑了 key，换位会重建手势节点、长按拖动中断；改成 `customRow { }` 不传 key",
                )
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `门禁自身能识别正反例`() {
        // 防止判据被改坏：正向（绑 key + 拖拽）必须命中，反向（无 key / 有 key 但不拖拽）必须放过。
        val bad = "section { customRow(key = \"x\") { shape -> LunoRow(Modifier.dragReorderPlacement(s, i)) } }"
        val okNoKey = "section { customRow { shape -> LunoRow(Modifier.dragReorderPlacement(s, i)) } }"
        val okNoDrag = "section { customRow(key = \"x\") { shape -> LunoRow(Modifier.padding(4.dp)) } }"
        val multiline = "item(key = \"a\")\n{\n  Row(Modifier.dragReorderPlacement(s, i))\n}"
        assertTrue(scan(bad).isNotEmpty())
        assertTrue(scan(okNoKey).isEmpty())
        assertTrue(scan(okNoDrag).isEmpty())
        // 换行不影响判定：`item(key = …)` 后面跟换行再跟函数体也要能识别。
        assertTrue(scan(multiline).isNotEmpty())
    }

    private fun scan(text: String): List<String> = callPattern.findAll(text).mapNotNull { match ->
        val open = match.range.last
        val argsEnd = matchParen(text, open) ?: return@mapNotNull "unbalanced args"
        val args = text.substring(open + 1, argsEnd)
        if (!keyArgPattern.containsMatchIn(args)) return@mapNotNull null
        val bodyOpen = skipWhitespace(text, argsEnd + 1)
        if (bodyOpen >= text.length || text[bodyOpen] != '{') return@mapNotNull null
        val bodyEnd = matchBrace(text, bodyOpen) ?: return@mapNotNull "unbalanced body"
        val body = text.substring(bodyOpen, bodyEnd)
        if (body.contains("dragReorderPlacement(")) "keyed draggable row" else null
    }.toList()

    private fun skipWhitespace(
        text: String,
        from: Int,
    ): Int {
        var index = from
        while (index < text.length && text[index].isWhitespace()) index += 1
        return index
    }

    /** 从 [open]（指向 `(`）起找配对的 `)`；跳过字符串与字符字面量。返回下标或 null。 */
    private fun matchParen(text: String, open: Int): Int? = matchDelimited(text, open, '(', ')')

    /** 从 [open]（指向 `{`）起找配对的 `}`；跳过字符串与字符字面量。返回下标或 null。 */
    private fun matchBrace(text: String, open: Int): Int? = matchDelimited(text, open, '{', '}')

    private fun matchDelimited(
        text: String,
        open: Int,
        openChar: Char,
        closeChar: Char,
    ): Int? {
        if (open >= text.length || text[open] != openChar) return null
        var depth = 0
        var index = open
        var quote: Char? = null
        while (index < text.length) {
            val ch = text[index]
            if (quote != null) {
                if (ch == '\\') {
                    index += 2
                    continue
                }
                if (ch == quote) quote = null
            } else {
                when (ch) {
                    '"', '\'' -> quote = ch

                    openChar -> depth += 1

                    closeChar -> {
                        depth -= 1
                        if (depth == 0) return index
                    }
                }
            }
            index += 1
        }
        return null
    }

    private fun problem(
        path: String,
        text: String,
        offset: Int,
        message: String,
    ): String = "$path:${text.substring(0, offset).count { it == '\n' } + 1} $message"
}
