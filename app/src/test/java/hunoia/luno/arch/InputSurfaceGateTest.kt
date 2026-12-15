package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 输入形态门禁（ui-guidelines §4.1）：输入组件自带的卡片底不得再叠一层页面容器底。
 *
 * - `LunoDialogField` 是弹窗 / 浮层的填充式输入框（自带 `cardSurfaceColor()` 底），
 *   不得渲染在 `LunoGroupItem` / `LunoGroup` / `section` / `group` 等页面卡片容器里；
 *   直接写或经辅助 Composable 间接写都算（沿 Composable 调用关系传播）。
 * - `LunoInputRow` / `LunoCardInput` 自带 `LunoGroupItem`，不得再被显式 `LunoGroupItem`
 *   包一层，否则同样出现「卡里套卡」的双层背景。
 *
 * 只扫 `app` 与 `feature` 的生产 UI 源码；`ui:design` 是组件自身实现处，不在范围内。
 */
class InputSurfaceGateTest {
    private data class SourceFile(
        val path: String,
        val text: String,
        val packageName: String,
        val imports: List<String>,
    )

    private data class FunctionBody(val file: SourceFile, val name: String, val body: String)

    private data class Block(
        val path: String,
        val line: Int,
        val container: String,
        val body: String,
    )

    private val dialogField = "LunoDialogField"
    private val pageInputs = listOf("LunoInputRow", "LunoCardInput")
    private val pageContainers = setOf("LunoGroupItem", "LunoGroup", "LunoGroupRows", "section", "group")
    private val containerPattern = Regex("""\b(LunoGroupItem|LunoGroup|LunoGroupRows|section|group)\b""")
    private val functionPattern = Regex(
        """\bfun\s+(?:<[^>{}]*>\s*)?(?:[A-Za-z_][A-Za-z0-9_<>?, ]*\.)?([A-Za-z_][A-Za-z0-9_]*)\s*\(""",
    )

    private val packagePattern = Regex("""(?m)^\s*package\s+([A-Za-z0-9_.]+)""")
    private val importPattern = Regex("""(?m)^\s*import\s+([A-Za-z0-9_.*]+)""")

    private val files: List<SourceFile> = productionFiles
        .map { file ->
            val text = file.codeText()
            SourceFile(
                path = file.repoPath(),
                text = text,
                packageName = packagePattern.find(text)?.groupValues?.get(1).orEmpty(),
                imports = importPattern.findAll(text).map { it.groupValues[1] }.toList(),
            )
        }
        .filter { it.path.startsWith("app/src/main/") || it.path.startsWith("feature/") }

    @Test
    fun `dialog fields are not rendered inside page cards`() {
        val functions = files.flatMap { extractFunctions(it) }
        val dialogUsers = transitiveUsers(functions, listOf(dialogField))
        val problems = mutableListOf<String>()
        files.forEach { file ->
            extractBlocks(file).forEach { block ->
                if (block.container !in pageContainers) return@forEach
                val helper = resolveHelperCall(block.body, file, dialogUsers)
                if (calls(block.body, dialogField)) {
                    problems += "${block.path}:${block.line} ${block.container} 内直接使用 $dialogField：" +
                        "弹窗填充底会与页面卡片底叠成双层，页内输入改用 LunoInputRow / LunoCardInput"
                } else if (helper != null) {
                    problems += "${block.path}:${block.line} ${block.container} 内经 $helper 使用了 $dialogField：" +
                        "弹窗填充底会与页面卡片底叠成双层，页内输入改用 LunoInputRow / LunoCardInput"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `page inputs are not wrapped in another group item`() {
        val functions = files.flatMap { extractFunctions(it) }
        val pageInputUsers = transitiveUsers(functions, pageInputs)
        val problems = mutableListOf<String>()
        files.forEach { file ->
            extractBlocks(file).forEach { block ->
                if (block.container != "LunoGroupItem") return@forEach
                val direct = pageInputs.firstOrNull { calls(block.body, it) }
                val helper = resolveHelperCall(block.body, file, pageInputUsers)
                if (direct != null) {
                    problems += "${block.path}:${block.line} LunoGroupItem 内直接使用 $direct：" +
                        "$direct 自带组卡底，再包一层会形成双层背景"
                } else if (helper != null) {
                    problems += "${block.path}:${block.line} LunoGroupItem 内经 $helper 使用了页内输入行：" +
                        "页内输入行自带组卡底，再包一层会形成双层背景"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun transitiveUsers(
        functions: List<FunctionBody>,
        seeds: List<String>,
    ): Set<Pair<String, String>> {
        val users = functions
            .filter { function -> seeds.any { calls(function.body, it) } }
            .mapTo(mutableSetOf()) { it.file.packageName to it.name }
        var changed = true
        while (changed) {
            changed = false
            functions.forEach { function ->
                val key = function.file.packageName to function.name
                if (key in users) return@forEach
                if (resolveHelperCall(function.body, function.file, users) != null) {
                    users += key
                    changed = true
                }
            }
        }
        return users
    }

    /** 在函数体内按「同包 + import」解析出实际调用的已标记辅助函数名；未命中返回 null。 */
    private fun resolveHelperCall(
        body: String,
        file: SourceFile,
        marked: Set<Pair<String, String>>,
    ): String? {
        if (marked.isEmpty()) return null
        callPattern.findAll(body).forEach { match ->
            val name = match.groupValues[1]
            if ((file.packageName to name) in marked) return name
            file.imports.forEach { imported ->
                if (imported.endsWith(".$name")) {
                    val packageName = imported.removeSuffix(".$name")
                    if ((packageName to name) in marked) return name
                } else if (imported.endsWith(".*")) {
                    val packageName = imported.removeSuffix(".*")
                    if ((packageName to name) in marked) return name
                }
            }
        }
        return null
    }

    private val callPattern = Regex("""(?<![A-Za-z0-9_])([A-Za-z_][A-Za-z0-9_]*)\s*[({]""")

    private fun calls(body: String, name: String): Boolean = Regex("""(?<![A-Za-z0-9_])${Regex.escape(name)}\s*[({]""").containsMatchIn(body)

    private fun extractFunctions(file: SourceFile): List<FunctionBody> {
        val text = file.text
        val result = mutableListOf<FunctionBody>()
        functionPattern.findAll(text).forEach { match ->
            val openParen = match.range.last
            val closeParen = matchingDelimiter(text, openParen, '(', ')')
            if (closeParen < 0) return@forEach
            var i = closeParen + 1
            while (i < text.length && text[i] != '{' && text[i] != '=' && text[i] != '\n') i++
            if (i >= text.length) return@forEach
            when (text[i]) {
                '{' -> {
                    val end = matchingDelimiter(text, i, '{', '}')
                    if (end > i) {
                        result += FunctionBody(file, match.groupValues[1], text.substring(i + 1, end))
                    }
                }

                '=' -> {
                    val end = expressionBodyEnd(text, i + 1)
                    result += FunctionBody(file, match.groupValues[1], text.substring(i + 1, end))
                }
            }
        }
        return result
    }

    private fun extractBlocks(file: SourceFile): List<Block> {
        val text = file.text
        val result = mutableListOf<Block>()
        containerPattern.findAll(text).forEach { match ->
            val before = text.substring(0, match.range.first).trimEnd()
            if (before.endsWith("fun") || before.endsWith("fun ")) return@forEach
            var i = match.range.last + 1
            while (i < text.length && text[i].isWhitespace()) i++
            if (i >= text.length) return@forEach
            if (text[i] == '(') {
                val close = matchingDelimiter(text, i, '(', ')')
                if (close < 0) return@forEach
                i = close + 1
                while (i < text.length && text[i].isWhitespace()) i++
            }
            if (i >= text.length || text[i] != '{') return@forEach
            val close = matchingDelimiter(text, i, '{', '}')
            if (close <= i) return@forEach
            val line = text.substring(0, match.range.first).count { it == '\n' } + 1
            result += Block(file.path, line, match.groupValues[1], text.substring(i + 1, close))
        }
        return result
    }

    private fun expressionBodyEnd(text: String, start: Int): Int {
        var i = start
        var parens = 0
        var brackets = 0
        var braces = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '"' || c == '\'') {
                i = skipLiteral(text, i)
                continue
            }
            when (c) {
                '(' -> parens++

                ')' -> parens--

                '[' -> brackets++

                ']' -> brackets--

                '{' -> braces++

                '}' -> if (braces > 0) braces-- else return i

                '\n' -> if (parens <= 0 && brackets <= 0 && braces <= 0) {
                    val before = text.substring(start, i).trim()
                    if (before.isNotEmpty() && !before.endsWith("=") && !before.endsWith("+") &&
                        !before.endsWith("&&") && !before.endsWith("||") && !before.endsWith(",")
                    ) {
                        return i
                    }
                }
            }
            i++
        }
        return text.length
    }

    private fun matchingDelimiter(text: String, openIndex: Int, open: Char, close: Char): Int {
        var depth = 0
        var i = openIndex
        while (i < text.length) {
            val c = text[i]
            if (c == '"' || c == '\'') {
                i = skipLiteral(text, i)
                continue
            }
            if (c == open) {
                depth++
            } else if (c == close) {
                depth--
                if (depth == 0) return i
            }
            i++
        }
        return -1
    }

    private fun skipLiteral(text: String, start: Int): Int {
        val quote = text[start]
        if (quote == '"' && text.startsWith("\"\"\"", start)) {
            val end = text.indexOf("\"\"\"", start + 3)
            return if (end < 0) text.length else end + 3
        }
        var i = start + 1
        while (i < text.length) {
            val c = text[i]
            if (c == '\\') {
                i += 2
                continue
            }
            i++
            if (c == quote) return i
        }
        return text.length
    }
}
