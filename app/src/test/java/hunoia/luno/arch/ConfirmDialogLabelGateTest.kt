package hunoia.luno.arch

import hunoia.luno.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 确认弹层按钮文案门禁（ui-guidelines §4.4）。
 *
 * 规则：确认按钮默认「确认」，需要更明确时用 ≤2 字语义动词（删除 / 保存 / 补卡）；
 * 取消恒为「取消」，调用点不得覆盖。按钮超过两字会在底部两列等宽按钮里换行，
 * 把按钮撑成两行——完整语义放标题与正文。
 */
class ConfirmDialogLabelGateTest {
    private val confirmDialogFile =
        "ui/design/src/main/java/hunoia/luno/ui/component/sheet/ConfirmDialog.kt"

    private val confirmAssignment = Regex("""confirmLabel\s*=""")
    private val dismissAssignment = Regex("""dismissLabel\s*=""")

    @Test
    fun `confirm dialog buttons stay short and cancel is fixed`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())
        val values = defaultStringValues()
        val problems = mutableListOf<String>()

        productionFiles
            .filter { it.repoPath() != confirmDialogFile }
            .forEach { file ->
                val code = file.codeText()
                fun location(index: Int): String = "${file.repoPath()}:${code.take(index).count { it == '\n' } + 1}"

                dismissAssignment.findAll(code).forEach { match ->
                    problems += "${location(match.range.first)} 覆盖了取消按钮文案；取消恒为「取消」"
                }

                confirmAssignment.findAll(code).forEach { match ->
                    val names = stringResourceArguments(code, match.range.first)
                    if (names.isNullOrEmpty()) {
                        problems += "${location(match.range.first)} confirmLabel 必须用 stringResource(R.string.…)"
                        return@forEach
                    }
                    names.forEach { name ->
                        val text = values[name]
                        when {
                            text == null -> problems += "${location(match.range.first)} 找不到字符串资源 $name"

                            text.length > 2 ->
                                problems +=
                                    "${location(match.range.first)} 确认按钮「$text」超过 2 字；完整语义放标题 / 正文"
                        }
                    }
                }
            }

        assertTrue(problems.joinToString("\n"), problems.isEmpty())

        val designStrings = resValuesXml()
            .first { it.path.replace('\\', '/').endsWith("/ui/design/src/main/res/values/strings.xml") }
        val designValues = parseStringResources(designStrings.readText())
        assertEquals("确认", designValues["confirm"])
        assertEquals("取消", designValues["cancel"])
    }

    /**
     * 取 `confirmLabel = stringResource(...)` 里的全部 `R.string.xxx` 引用。
     *
     * 允许条件分支（`if (checked) R.string.a else R.string.b`）与 `R` 前缀别名；
     * 不是 `stringResource(...)` 调用返回 null。参数里可能再有 `if (...)`，按括号深度配对。
     */
    private fun stringResourceArguments(code: String, assignmentStart: Int): List<String>? {
        var index = code.indexOf('=', assignmentStart) + 1
        if (index <= 0) return null
        while (index < code.length && code[index].isWhitespace()) index++
        val call = "stringResource"
        if (!code.startsWith(call, index)) return null
        index += call.length
        while (index < code.length && code[index].isWhitespace()) index++
        if (index >= code.length || code[index] != '(') return null

        val open = index
        var depth = 0
        var inString = false
        var cursor = open
        while (cursor < code.length) {
            val char = code[cursor]
            if (inString) {
                when {
                    char == '\\' -> cursor++
                    char == '"' -> inString = false
                }
            } else {
                when (char) {
                    '"' -> inString = true

                    '(' -> depth++

                    ')' -> {
                        depth--
                        if (depth == 0) {
                            val argument = code.substring(open + 1, cursor)
                            return Regex("""R\.string\.([A-Za-z0-9_]+)""")
                                .findAll(argument)
                                .map { it.groupValues[1] }
                                .toList()
                        }
                    }
                }
            }
            cursor++
        }
        return null
    }

    private fun defaultStringValues(): Map<String, String> = resValuesXml()
        .filter { it.parentFile?.name == "values" }
        .flatMap { parseStringResources(it.readText()).entries }
        .associate { it.key to it.value }

    private fun parseStringResources(xml: String): Map<String, String> = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        .findAll(xml)
        .associate { it.groupValues[1] to it.groupValues[2].replace(Regex("<[^>]+>"), "") }

    private fun resValuesXml(): List<File> = File("..")
        .walkTopDown()
        .onEnter { dir -> dir.name !in setOf("build", ".git", ".gradle", "node_modules") }
        .filter { file ->
            file.isFile && file.name.endsWith(".xml") &&
                "/src/main/res/" in file.path.replace('\\', '/') &&
                file.parentFile?.name?.startsWith("values") == true
        }.toList()
}
