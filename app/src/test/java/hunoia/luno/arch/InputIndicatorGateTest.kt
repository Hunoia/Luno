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
        val problems = productionFiles
            .filter { Regex("""\bBasicTextField\(""").containsMatchIn(it.codeText()) }
            .filter { !it.codeText().contains("cursorBrush = lunoCursorBrush()") }
            .map { "${it.repoPath()} 有 BasicTextField 但没引用 lunoCursorBrush()" }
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
            .filter { "raw {" in it.codeText() }
            .filter { Regex("""\.imePadding\(\)""").containsMatchIn(it.codeText()) }
            .map {
                "${it.repoPath()} 自持滚动页面手写 imePadding()，改用 Modifier.pageImePadding()" +
                    "（输入弹窗打开时要冻结背后页面）"
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
