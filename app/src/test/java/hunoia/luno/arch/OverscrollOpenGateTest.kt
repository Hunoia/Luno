package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 边缘继续滑打开页面的门禁（ui-guidelines §3.2「边缘继续滑」条）。
 *
 * 四条判据：
 * 1. **容器单口**：`LunoPageList` / `LunoPageColumn` 都必须挂 `rememberOverscrollOpen`。
 *    以后新增第三个容器助手（或改这两个的实现）时漏挂不会报错，只会表现为「某页滑到边没反应」。
 * 2. **指示层必须画**：`LunoPage` 必须引用 `OverscrollHintLayer` —— 越界不再用振动，
 *    没有指示层就等于没有反馈，用户不知道松手会发生什么。
 * 3. **阈值单源**：`OverscrollOpenThreshold` / `OverscrollHintThreshold` 只在 `Dimension.kt` 定义。
 * 4. **页面不自建嵌套滚动连接**：越界手感只有一份实现。
 */
class OverscrollOpenGateTest {

    private val listFile = "ui/design/src/main/java/hunoia/luno/ui/component/page/LunoPageList.kt"
    private val pageFile = "ui/design/src/main/java/hunoia/luno/ui/component/page/LunoPage.kt"
    private val transitionsFile = "ui/design/src/main/java/hunoia/luno/ui/component/page/PageTransitions.kt"
    private val overscrollFile = "ui/design/src/main/java/hunoia/luno/ui/component/page/OverscrollOpen.kt"
    private val dimensionFile = "ui/design/src/main/java/hunoia/luno/ui/theme/Dimension.kt"

    /** 允许自建嵌套滚动连接的文件：页面骨架本身、面板闸门、快搜体。 */
    private val nestedScrollAllowed = setOf(
        overscrollFile,
        "ui/design/src/main/java/hunoia/luno/ui/component/TopBar.kt",
        "ui/design/src/main/java/hunoia/luno/ui/component/sheet/SheetModel.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/PanelFlingGate.kt",
        "feature/quickaccess/src/main/java/hunoia/luno/quickaccess/panel/QuickLaunchBody.kt",
    )

    @Test
    fun `两个内容容器都挂越界连接`() {
        val text = textOf(listFile)
        val problems = listOf("fun LunoPageList(", "fun LunoPageColumn(").mapNotNull { signature ->
            val body = bodyOf(text, signature) ?: return@mapNotNull "$signature 找不到函数体，门禁失效"
            if (body.contains("rememberOverscrollOpen(")) {
                null
            } else {
                "$signature 没挂 rememberOverscrollOpen：该容器的页面滑到边不会打开目标页"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `页面骨架画越界指示层`() {
        val text = textOf(pageFile)
        assertTrue(
            "$pageFile 没引用 OverscrollHintLayer：越界没有指示就等于没有反馈",
            text.contains("OverscrollHintLayer("),
        )
        // 指示层两个方向都要画：只画一侧等于只有一半反馈。
        assertTrue(
            "$pageFile 指示层没覆盖顶部 / 底部两个方向",
            text.contains("OverscrollEdge.Top") && text.contains("OverscrollEdge.Bottom"),
        )
    }

    @Test
    fun `纵向翻页复用横向参数`() {
        val text = textOf(transitionsFile)
        for (signature in listOf("fun tabSwitchEnterVertical(", "fun tabSwitchExitVertical(")) {
            // 表达式函数体的参数在 `=` 之后、lambda 之外，按「到下一个 fun 为止」取窗口。
            val start = text.indexOf(signature)
            if (start < 0) throw AssertionError("找不到 $signature，门禁失效")
            val end = text.indexOf("\nfun ", start + 1).let { if (it < 0) text.length else it }
            val body = text.substring(start, end)
            // 必须与横向同一份时长：纵向另起一套时长会让「翻页」和「越界」手感不同。
            assertTrue(
                "$signature 没用 MotionTabSwitch：纵向翻页必须复用横向的时长",
                body.contains("MotionTabSwitch"),
            )
            // 不得退回二级页那套让位 / 弹簧：让位比例不同就是两页同时可见、内容叠在一起。
            assertTrue(
                "$signature 用了 CoveredSlideFraction：整页位移不能带让位，否则两页内容会叠",
                !body.contains("CoveredSlideFraction"),
            )
            assertTrue(
                "$signature 用了 pageSlideSpec：纵向翻页走 MotionTabSwitch，不用二级页弹簧",
                !body.contains("pageSlideSpec"),
            )
        }
    }

    @Test
    fun `越界设置页走 withRule`() {
        // 去重 / 自指清空 / 必达页复验只有一份实现：页面自己拼规则列表就会写出重复页、
        // 把「目标 = 本页」存下来，或把主页 / 设置的唯一入口改没。
        val path = "feature/home/src/main/java/hunoia/luno/home/settings/OverscrollPageSettingsScreen.kt"
        val text = productionFiles.firstOrNull { it.repoPath() == path }?.codeText()
            ?: throw AssertionError("找不到 $path，门禁失效")
        assertTrue(
            "$path 没调用 withRule()：规则写回必须走模型层唯一实现（去重 + 自指清空 + 必达页守卫）",
            text.contains("withRule("),
        )
        assertTrue(
            "$path 自己拼了 OverscrollPageSettings：规则列表不能在这里手搓",
            !text.contains("OverscrollPageSettings("),
        )
    }

    @Test
    fun `越界阈值只在 Dimension 定义`() {
        val redefinitions = productionFiles
            .filter { it.repoPath() != dimensionFile }
            .filter { file ->
                Regex("""\bval\s+(OverscrollOpenThreshold|OverscrollHintThreshold)\b""")
                    .containsMatchIn(file.codeText())
            }
            .map { "${it.repoPath()} 重复定义越界阈值，阈值只能有 Dimension.kt 一份" }
        assertTrue(redefinitions.joinToString("\n"), redefinitions.isEmpty())
    }

    @Test
    fun `页面不自建嵌套滚动连接`() {
        // 只认「实现类」写法（`object : NestedScrollConnection` / `) : NestedScrollConnection {`），
        // 类型引用（`val nestedScrollConnection: NestedScrollConnection?`）不算；全限定名同样命中。
        val implementation = Regex(""":\s*[\w.]*NestedScrollConnection\s*\{""")
        val problems = productionFiles.mapNotNull { file ->
            val path = file.repoPath()
            if (path in nestedScrollAllowed) return@mapNotNull null
            if (implementation.containsMatchIn(file.codeText())) {
                "$path 自建了 NestedScrollConnection；页面滚动行为走 LunoPage / 容器助手，不各写一套"
            } else {
                null
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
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
