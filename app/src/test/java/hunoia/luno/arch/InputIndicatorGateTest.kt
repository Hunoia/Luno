package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 输入指示单口门禁（ui-guidelines §1 第 9 条「门禁优先」、§4.1「输入指示」）。
 *
 * - 光标（caret）只有 [CursorToken] 一份实现，`BasicTextField` 站点必须引用它，
 *   不得再写 `SolidColor(...)`（散写就会各自漂移，此前十六进制色输入框漏设、
 *   暗色主题下光标是默认黑）。
 * - 选区（手柄 + 选区底）由 `AppTheme` 经 `LocalTextSelectionColors` 下发一次，
 *   页面不得自建 `TextSelectionColors`。
 * - 「键盘收起清焦点」这一交互只有 [FocusToken] 一份实现，宿主调用它，
 *   不得自己摸 `FocusManager.clearFocus()`。
 * - 「弹层打开时拉起键盘」只有 `ShowImeOnOpen` 一份实现：不得用窗口的
 *   `SOFT_INPUT_STATE_ALWAYS_VISIBLE`（跳过 IME 入场动画），也不得在别处直接
 *   `WindowInsetsControllerCompat(...).show(ime)`。
 * - 「输入弹窗打开期间冻结页面 IME 让位」只有 `Modifier.pageImePadding()` 一份实现：
 *   自持滚动的 `raw { }` 页面不得自己写 `imePadding()`（漏读 `ModalImeFreeze` 会让背后列表闪动）。
 */
class InputIndicatorGateTest {

    /** 光标画笔的唯一实现文件。 */
    private val cursorToken = "ui/design/src/main/java/hunoia/luno/ui/theme/InputIndicator.kt"

    /** 键盘收起清焦点的唯一实现文件。 */
    private val focusToken = "ui/design/src/main/java/hunoia/luno/ui/component/input/ImeFocus.kt"

    /** 打开弹层时显式拉起 IME 的唯一实现文件。 */
    private val imeShowToken = "ui/design/src/main/java/hunoia/luno/ui/component/input/ImeFocus.kt"

    @Test
    fun `cursor brush is only built in the token file`() {
        val problems = productionFiles
            .filter { it.repoPath() != cursorToken }
            .flatMap { file ->
                file.codeText().lines().mapIndexedNotNull { index, line ->
                    if (Regex("""cursor(Brush|Color)\s*=\s*SolidColor\(""").containsMatchIn(line)) {
                        "${file.repoPath()}:${index + 1} 光标色就地写 SolidColor，改用 lunoCursorBrush()（M3 站点用 cursorColor = colorScheme.primary）"
                    } else {
                        null
                    }
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `basic text fields use the cursor token`() {
        // 逐个 BasicTextField 调用检查参数块，而不是文件级 contains：
        // 一个文件里多个输入框时，只要有一个漏设光标就不能被另一个带过。
        val problems = productionFiles.flatMap { file ->
            val code = file.codeText()
            Regex("""\bBasicTextField\s*\(""").findAll(code).mapNotNull { match ->
                val open = match.range.last
                val close = matchingParen(code, open) ?: return@mapNotNull "${file.repoPath()} BasicTextField 括号配不上，门禁失效"
                val args = code.substring(open, close + 1)
                if ("cursorBrush = lunoCursorBrush()" in args) {
                    null
                } else {
                    val line = code.take(match.range.first).count { it == '\n' } + 1
                    "${file.repoPath()}:$line BasicTextField 没引用 lunoCursorBrush()"
                }
            }.toList()
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `selection colors are provided by the theme only`() {
        val theme = productionFiles.singleOrNull { it.repoPath().endsWith("theme/GeneratorTheme.kt") }
        assertTrue("找不到 GeneratorTheme.kt", theme != null)
        assertTrue(
            "AppTheme 没有下发 LocalTextSelectionColors（§4.1 输入指示）",
            theme!!.codeText().contains("LocalTextSelectionColors provides lunoSelectionColors()"),
        )
        val problems = productionFiles
            .filter { it.repoPath() != cursorToken }
            .filter { Regex("""\bTextSelectionColors\(""").containsMatchIn(it.codeText()) }
            .map { "${it.repoPath()} 就地构造 TextSelectionColors，选区色由 AppTheme 统一下发" }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `ime show on open has a single implementation`() {
        val problems = productionFiles.flatMap { file ->
            file.codeText().lines().mapIndexedNotNull { index, line ->
                when {
                    "SOFT_INPUT_STATE_ALWAYS_VISIBLE" in line ->
                        "${file.repoPath()}:${index + 1} 用 ALWAYS_VISIBLE 拉起键盘会跳过 IME 入场动画，改用 ShowImeOnOpen()"

                    file.repoPath() != imeShowToken && "WindowInsetsControllerCompat(" in line ->
                        "${file.repoPath()}:${index + 1} 显式 show(ime) 只在 ShowImeOnOpen() 一处实现"

                    else -> null
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `clear focus on ime hidden has a single implementation`() {
        val problems = productionFiles
            .filter { it.repoPath() != focusToken }
            .flatMap { file ->
                file.codeText().lines().mapIndexedNotNull { index, line ->
                    if (Regex("""FocusManager\b""").containsMatchIn(line) || Regex("""\.clearFocus\(""").containsMatchIn(line)) {
                        "${file.repoPath()}:${index + 1} 自己清焦点，改用 ClearFocusOnImeHidden()"
                    } else {
                        null
                    }
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `raw pages use the freeze-aware ime padding`() {
        val problems = productionFiles
            .filter { file -> hasRawBlockWithImePadding(file.codeText()) }
            .map {
                "${it.repoPath()} 自持滚动页面手写 imePadding()，改用 Modifier.pageImePadding()" +
                    "（输入弹窗打开时要冻结背后页面）"
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** 只在 `raw { ... }` 块体内找 `.imePadding()`；同文件其它位置的合法用法不算违规。 */
    private fun hasRawBlockWithImePadding(code: String): Boolean = Regex("""\braw\s*\{""").findAll(code).any { match ->
        val end = matchingBrace(code, match.range.last) ?: return@any false
        ".imePadding()" in code.substring(match.range.last, end + 1)
    }

    /** 从 `{` 起匹配配对的 `}`；跳过字符串 / 字符字面量。 */
    private fun matchingBrace(text: String, open: Int): Int? = matchingDelimiter(text, open, '{', '}')

    /** 从 `(` 起匹配配对的 `)`；跳过字符串 / 字符字面量。 */
    private fun matchingParen(text: String, open: Int): Int? = matchingDelimiter(text, open, '(', ')')

    private fun matchingDelimiter(text: String, open: Int, openChar: Char, closeChar: Char): Int? {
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

                    openChar -> depth++

                    closeChar -> {
                        depth--
                        if (depth == 0) return index
                    }
                }
            }
            index++
        }
        return null
    }
}
