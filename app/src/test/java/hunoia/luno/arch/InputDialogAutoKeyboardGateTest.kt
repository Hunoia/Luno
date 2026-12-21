package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 输入弹窗自动拉起键盘门禁（ui-guidelines §3.2-7「进场 gate」「Dialog 宿主 gate 进场」）。
 *
 * 背景：随记添加弹窗曾写 `imeAutoShow = !isNote`，随记形态把自动弹键盘关掉；且随记输入框没挂
 * `FocusRequester` / `FocusWhenWindowReady`，即使打开 `imeAutoShow` 也没有输入框拿到焦点，
 * 系统 `show(ime)` 弹不出键盘（「是没走 luno 弹窗吗」→ 其实走了 `AnchoredDialog`，问题在焦点）。
 *
 * 两条结构断言（不判断意图，只看调用形态）：
 *
 * 1. `imeAutoShow =` / `startOnIme =` 的值必须是字面量 `true` —— 禁止条件式关闭
 *    （`!isNote`、变量等），否则某些形态会静默不弹键盘。
 * 2. 函数内若出现 `imeAutoShow = true` / `startOnIme = true` 的
 *    `AnchoredDialog` / `AnchoredDialogContent`，则同一函数内必须有 `FocusWhenWindowReady(`，
 *    且该函数内**每个** `LunoDialogField(` 都传了 `focusRequester =`——否则输入框拿不到编辑会话，
 *    `ShowImeOnOpen` 拉不起键盘。
 *
 * 只覆盖「主动 opt-in 自动弹键盘」的弹窗；未 opt-in 的输入弹层（分类 / 图标选择等）不在此门禁范围。
 * 模板实现 `AnchoredDialog.kt` 自身会转发 `startOnIme = imeAutoShow`，是唯一豁免文件。
 */
class InputDialogAutoKeyboardGateTest {

    private data class SourceFile(val path: String, val text: String)

    private data class FunctionBody(val file: SourceFile, val name: String, val body: String)

    /** 弹窗 / IME 模板实现处：`startOnIme = imeAutoShow` 之类的参数转发是合法实现，不是违规。 */
    private val exemptFiles = setOf(
        "ui/design/src/main/java/hunoia/luno/ui/component/sheet/AnchoredDialog.kt",
    )

    private val files: List<SourceFile> = productionFiles
        .map { SourceFile(it.repoPath(), it.codeText()) }
        .filter {
            (
                it.path.startsWith("app/src/main/") ||
                    it.path.startsWith("feature/") ||
                    it.path.startsWith("ui/design/")
                ) &&
                it.path !in exemptFiles
        }

    private val optInValuePattern = Regex("""\b(?:imeAutoShow|startOnIme)\s*=\s*([^\n,)]+)""")
    private val optInTruePattern = Regex("""\b(?:imeAutoShow|startOnIme)\s*=\s*true""")
    private val dialogCallPattern = Regex("""\b(?:AnchoredDialog|AnchoredDialogContent)\s*\(""")
    private val dialogFieldPattern = Regex("""\bLunoDialogField\s*\(""")
    private val focusWhenWindowReadyPattern = Regex("""\bFocusWhenWindowReady\s*\(""")
    private val focusRequesterArgPattern = Regex("""\bfocusRequester\s*=""")

    private val functionPattern = Regex(
        """\bfun\s+(?:<[^>{}]*>\s*)?(?:[A-Za-z_][A-Za-z0-9_<>?, ]*\.)?([A-Za-z_][A-Za-z0-9_]*)\s*\(""",
    )

    @Test
    fun `opt in to auto keyboard must be the literal true`() {
        val problems = files.flatMap { file ->
            optInValuePattern.findAll(file.text).mapNotNull { match ->
                val value = match.groupValues[1].trim()
                if (value == "true") {
                    null
                } else {
                    "${file.path} 的 `${match.value.trim()}` 不是字面量 true：" +
                        "自动弹键盘不能条件式关闭（如 !isNote），否则某些形态会静默不弹键盘"
                }
            }.toList()
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `auto keyboard dialogs must wire input focus`() {
        val problems = mutableListOf<String>()
        files.forEach { file ->
            extractFunctions(file).forEach { function ->
                val body = function.body
                if (!optInTruePattern.containsMatchIn(body)) return@forEach
                if (!dialogCallPattern.containsMatchIn(body)) return@forEach
                if (!focusWhenWindowReadyPattern.containsMatchIn(body)) {
                    problems += "${file.path} 函数 ${function.name} 的弹窗开了自动弹键盘，" +
                        "但同函数没有 FocusWhenWindowReady()：输入框拿不到编辑会话，键盘不弹"
                }
                callArguments(body, dialogFieldPattern).forEach { args ->
                    if (!focusRequesterArgPattern.containsMatchIn(args)) {
                        problems += "${file.path} 函数 ${function.name} 的 LunoDialogField 没传 focusRequester：" +
                            "自动弹键盘的弹窗里每个输入框都要挂 focusRequester"
                    }
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** 取出 `pattern`（如 `LunoDialogField(`）命中的每个调用的参数子串（括号平衡、跳过字符串字面量）。 */
    private fun callArguments(text: String, pattern: Regex): List<String> {
        val result = mutableListOf<String>()
        pattern.findAll(text).forEach { match ->
            val openParen = match.range.last
            val closeParen = matchingDelimiter(text, openParen, '(', ')')
            if (closeParen > openParen) {
                result += text.substring(openParen + 1, closeParen)
            }
        }
        return result
    }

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
