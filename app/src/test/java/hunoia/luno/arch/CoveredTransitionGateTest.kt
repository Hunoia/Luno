package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 覆盖式二级页转场的门禁（ui-guidelines §5.1「覆盖式二级页 push / pop」条）。
 *
 * 三条判据：
 * 1. **实现单口**：「被盖页原地不动」只有 PageTransitions.kt 的 `pageCoverExit` /
 *    `pageCoverPopEnter` 一份，助手之外不得出现裸 `Transition.None` 接线。
 * 2. **覆盖边单点**：目前只有 Home → LedgerAssets 这一条边（记账左滑进资产），
 *    接线必须按 `hasRoute<LedgerAssets>` 条件分流，非覆盖 push 保持标准后撤。
 *    新增覆盖边 = 先扩 PageTransitions 的语义、在本测试登记白名单、再在 §5.1 补行。
 * 3. **阈值单源**：`LedgerSwipeToAssetsThreshold` 只在 Dimension.kt 定义。
 */
class CoveredTransitionGateTest {

    private val transitionsFile = "ui/design/src/main/java/hunoia/luno/ui/component/page/PageTransitions.kt"
    private val navFile = "app/src/main/java/hunoia/luno/ui/NavGraphHelpers.kt"
    private val dimensionFile = "ui/design/src/main/java/hunoia/luno/ui/theme/Dimension.kt"

    /** 允许调用覆盖转场助手的文件：助手定义处 + 当前唯一覆盖边的接线处。 */
    private val coverCallSites = setOf(transitionsFile, navFile)

    @Test
    fun `覆盖转场助手原地不动`() {
        // 表达式函数体没有花括号，按「到下一个 fun 为止」取窗口（同 OverscrollOpenGateTest 口径）。
        val text = textOf(transitionsFile)
        for (signature in listOf("fun pageCoverExit(", "fun pageCoverPopEnter(")) {
            val start = text.indexOf(signature)
            if (start < 0) throw AssertionError("找不到 $signature，门禁失效")
            val end = text.indexOf("\nfun ", start + 1).let { if (it < 0) text.length else it }
            val body = text.substring(start, end)
            val expected = if (signature.startsWith("fun pageCoverExit")) "ExitTransition.None" else "EnterTransition.None"
            assertTrue(
                "$signature 没有原地不动（$expected）：覆盖式转场必须下层不位移",
                body.contains(expected),
            )
        }
    }

    @Test
    fun `覆盖助手调用单点`() {
        val offenders = productionFiles
            .filter { it.repoPath() !in coverCallSites }
            .filter { file ->
                file.codeText().contains("pageCoverExit(") ||
                    file.codeText().contains("pageCoverPopEnter(")
            }
            .map { "${it.repoPath()} 调用了覆盖转场助手：覆盖边要先在本测试 coverCallSites 登记" }
        assertTrue(offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test
    fun `Home 到资产页按覆盖分流`() {
        val text = textOf(navFile)
        val start = text.indexOf("fun NavGraphBuilder.homeDestination(")
        if (start < 0) throw AssertionError("找不到 homeDestination(，门禁失效")
        val end = text.indexOf("\ninternal fun ", start + 1)
            .let { if (it < 0) text.length else it }
        val body = text.substring(start, end)
        // 接线必须按路由分流：LedgerAssets 走覆盖，其余仍走标准后撤。
        for (token in listOf(
            "hasRoute<hunoia.luno.ui.navigation.LedgerAssets>",
            "pageCoverExit()",
            "pageCoverPopEnter()",
            "pagePushExit(pageDirection)",
            "pagePopEnter(pageDirection)",
        )) {
            assertTrue("$navFile 的 homeDestination 缺少 $token，覆盖边断了", body.contains(token))
        }
        // 主页目的地必须走这个助手，不得绕开它自己接转场。
        val appFile = "app/src/main/java/hunoia/luno/ui/SideGestureApp.kt"
        val appText = textOf(appFile)
        assertTrue(
            "$appFile 主页没走 homeDestination：覆盖边接线被绕开",
            appText.contains("homeDestination(pageDirection)"),
        )
    }

    @Test
    fun `目的地转场接线不写裸 None`() {
        // 只限定 NavHost 目的地转场接线的四个参数名；组件级 AnimatedVisibility 的
        // exit/enter 与页面转场无关，不在本条范围内。
        val wiring = listOf(
            "enterTransition =",
            "exitTransition =",
            "popEnterTransition =",
            "popExitTransition =",
        )
        val problems = productionFiles.mapNotNull { file ->
            val code = file.codeText()
            if (wiring.any { it in code } && Regex("""\b(Enter|Exit)Transition\.None\b""").containsMatchIn(code)) {
                "${file.repoPath()} 在转场接线上写了裸 Transition.None：原地不动走 pageCoverExit / pageCoverPopEnter"
            } else {
                null
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `左滑阈值只在 Dimension 定义`() {
        val redefinitions = productionFiles
            .filter { it.repoPath() != dimensionFile }
            .filter { file ->
                Regex("""\bval\s+LedgerSwipeToAssetsThreshold\b""").containsMatchIn(file.codeText())
            }
            .map { "${it.repoPath()} 重复定义左滑阈值，阈值只能有 Dimension.kt 一份" }
        assertTrue(redefinitions.joinToString("\n"), redefinitions.isEmpty())
    }

    private fun textOf(path: String): String {
        val file = productionFiles.firstOrNull { it.repoPath() == path }
            ?: throw AssertionError("找不到 $path，门禁失效")
        return file.codeText()
    }

    private fun bodyOf(text: String, signature: String): String? {
        val start = text.indexOf(signature)
        if (start < 0) return null
        val bodyOpen = text.indexOf('{', start)
        if (bodyOpen < 0) return null
        val bodyEnd = matchBrace(text, bodyOpen) ?: return null
        return text.substring(bodyOpen, bodyEnd)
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
