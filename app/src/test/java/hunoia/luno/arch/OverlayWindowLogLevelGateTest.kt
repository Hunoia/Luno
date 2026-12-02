package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 窗口挂载 / 摘除失败的日志级别门禁（architecture §7「Surface 与展示」）。
 *
 * `LunoLog.e` 会**无条件**写进 `IncidentLog` 并弹「Luno 运行故障」通知（不受日志开关与级别
 * 影响）。而浮层挂窗 / 摘窗失败绝大多数是**预期竞态**：悬浮窗权限被撤、无障碍服务重绑、
 * 重装后 `TYPE_ACCESSIBILITY_OVERLAY` 的 token 立刻作废。用 ERROR 的后果是每次
 * `install -r` 必弹一条故障通知——用户报的正是这个。
 *
 * 判据两条：
 * 1. 文案命中「窗口挂摘失败」的日志调用不得是 `.e(` / `.wtf(`；
 * 2. 三个收口函数（`safeAddView` / `safeUpdateViewLayout` / `removeWindow`）体内不得出现
 *    `.e(` —— 它们是竞态的唯一出口，出口不升 ERROR，散落调用点就无从漏过。
 */
class OverlayWindowLogLevelGateTest {

    /** 判据 1：窗口挂摘失败的文案特征。 */
    private val messagePattern = Regex(
        """(addView|updateViewLayout|removeView|removeWindow)\s+failed|window\s+unavailable""",
        RegexOption.IGNORE_CASE,
    )

    /** ERROR / ASSERT 级调用。 */
    private val errorCallPattern = Regex("""\.(e|wtf)\s*\(""")

    /** 判据 2：竞态收口函数所在文件。 */
    private val gateways = mapOf(
        "core/runtime/src/main/java/hunoia/luno/runtime/overlay/OverlayWindows.kt" to
            listOf("safeAddView", "safeUpdateViewLayout"),
        "core/bridge/src/main/java/hunoia/luno/bridge/ui/WindowManager.kt" to
            listOf("removeWindow", "removeWindows"),
    )

    @Test
    fun `窗口挂摘失败不用 ERROR 级`() {
        val problems = productionFiles.flatMap { file ->
            file.codeText().lines().mapIndexedNotNull { index, line ->
                val hit = messagePattern.containsMatchIn(line) && errorCallPattern.containsMatchIn(line)
                if (hit) {
                    "${file.repoPath()}:${index + 1} 窗口挂摘失败用了 ERROR，会进故障记录并弹通知；" +
                        "预期竞态用 WARN（detached / stale token 用 DEBUG）"
                } else {
                    null
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `竞态收口函数不升 ERROR`() {
        val problems = gateways.flatMap { (path, functions) ->
            val file = productionFiles.firstOrNull { it.repoPath() == path }
                ?: return@flatMap listOf("找不到 $path，门禁失效")
            val text = file.codeText()
            functions.mapNotNull { name ->
                val start = Regex("""fun\s+(?:[\w.]+\.)?\Q$name\E\s*\(""").find(text)?.range?.first
                    ?: return@mapNotNull "$path 找不到 $name，门禁失效"
                val bodyOpen = text.indexOf('{', start).takeIf { it >= 0 }
                    ?: return@mapNotNull "$path:$name 找不到函数体，门禁失效"
                val bodyEnd = matchBrace(text, bodyOpen)
                    ?: return@mapNotNull "$path:$name 函数体括号配不上，门禁失效"
                val body = text.substring(bodyOpen, bodyEnd)
                if (errorCallPattern.containsMatchIn(body)) {
                    "$path:$name 体内出现 ERROR 级日志；竞态出口只允许 WARN / DEBUG"
                } else {
                    null
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `判据能识别正反例`() {
        assertTrue(messagePattern.containsMatchIn("""Log.e(TAG, "ball addView failed (overlay permission)")"""))
        assertTrue(messagePattern.containsMatchIn("""Log.e(TAG, "capsule window unavailable")"""))
        assertTrue(messagePattern.containsMatchIn("""Log.e(TAG, "removeWindow failed: ${'$'}{it.message}")"""))
        // 真故障文案不命中：保留 ERROR 是对的。
        assertTrue(!messagePattern.containsMatchIn("""Log.e(TAG, "attach failed after addView, rolling back", t)"""))
        assertTrue(!messagePattern.containsMatchIn("""Log.e(TAG, "shader ${'$'}name compile FAILED", it)"""))
    }

    /** 从 [open]（指向 `{`）起找配对的 `}`；跳过字符串与字符字面量。 */
    private fun matchBrace(text: String, open: Int): Int? {
        if (open >= text.length || text[open] != '{') return null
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

                    '{' -> depth += 1

                    '}' -> {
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
