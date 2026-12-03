package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点击跳转必须过节流闸门（ui-guidelines §3.2）。
 *
 * 页面过渡期间旧页仍在组合里、仍可点，连点会连续 `navigate` 两次，同一个二级页被压两层。
 *
 * 判据：`SideGestureApp` 里每个 `navController.navigate(` 都必须带尾随 `{ … }` 选项块。
 * 点击路径一律走 `guardedNavigate(...)`（裸单参调用），所以「裸 `navigate` 且无选项块」就是
 * 绕过守卫的信号；程序化一次性请求（跨进程 pending、通知点击）天然带 `launchSingleTop`，
 * 不需要维护白名单。
 */
class NavGuardGateTest {

    private val appNav = "app/src/main/java/hunoia/luno/ui/SideGestureApp.kt"

    @Test
    fun `点击跳转不直连 navController`() {
        val text = productionFiles.firstOrNull { it.repoPath() == appNav }?.codeText()
            ?: throw AssertionError("找不到 $appNav，门禁失效")
        val needle = "navController.navigate("
        val problems = mutableListOf<String>()
        var index = text.indexOf(needle)
        while (index >= 0) {
            val argsEnd = matchParen(text, index + needle.length - 1)
                ?: throw AssertionError("$appNav 的 navigate 参数表括号配不上，门禁失效")
            val rest = text.substring(argsEnd + 1).trimStart()
            if (!rest.startsWith("{")) {
                val line = text.substring(0, index).count { it == '\n' } + 1
                problems += "$appNav:$line 裸调 navController.navigate；点击跳转要走 guardedNavigate(...)，" +
                    "否则连点会压两层页面"
            }
            index = text.indexOf(needle, argsEnd + 1)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `节流守卫确实被用上`() {
        val text = productionFiles.firstOrNull { it.repoPath() == appNav }?.codeText()
            ?: throw AssertionError("找不到 $appNav，门禁失效")
        assertTrue(
            "$appNav 没有引用 rememberGuardedNavigate：守卫被绕开后上一条判据会静默通过",
            text.contains("rememberGuardedNavigate("),
        )
        assertTrue(
            "$appNav 没有实际使用 guardedNavigate(...)：守卫建了但没接上",
            text.contains("guardedNavigate("),
        )
    }

    /** 从 [open]（指向 `(`）起找配对的 `)`；跳过字符串与字符字面量。 */
    private fun matchParen(text: String, open: Int): Int? {
        if (open >= text.length || text[open] != '(') return null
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

                    '(' -> depth += 1

                    ')' -> {
                        depth -= 1
                        if (depth == 0) return index
                    }
                }
            }
            index += 1
        }
        return null
    }
}
