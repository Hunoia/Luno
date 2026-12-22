package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 必达页约束门禁（ui-guidelines §4.2）。
 *
 * 主页与设置必须始终可达：在底栏里，或能从底栏页沿越界入口走到。判据只有一份
 * （`core:domain` 的 `reachableTabs` / `unreachableRequiredTabs`），两个设置页的每条写盘
 * 路径都必须复验（底栏：`unreachableRequiredTabs`；越界入口：`withRule`），否则 UI 可以
 * 手搓配置绕过约束。
 *
 * 判据按**结构**取：`TuneConfig.updateAdvanced { … }` 的函数体（括号配对切出）里必须出现
 * 守卫调用；这两个页面里每一处 `homeDockTabs =` / `overscrollPage =` 赋值都必须落在这些
 * 函数体内 —— 新开一条写盘路径而不走守卫，门禁就红。
 */
class HomeReachabilityGateTest {

    /** 按调用 / 声明定位文件，不锁死路径：正常拆分 / 移动页面不应触发门禁失败。 */
    private fun homeFile(description: String, predicate: (String) -> Boolean): String = productionFiles.firstOrNull { it.repoPath().startsWith("feature/home/") && predicate(it.codeText()) }?.repoPath()
        ?: throw AssertionError("找不到 $description，门禁失效")

    private val dockScreen: String by lazy {
        homeFile("底栏编排设置页") { "homeDockTabs =" in it && "unreachableRequiredTabs(" in it }
    }
    private val overscrollScreen: String by lazy {
        homeFile("越界入口设置页") { "overscrollPage =" in it && "withRule(" in it }
    }
    private val settingsScreen: String by lazy {
        homeFile("功能设置页（无入口页入口）") { "pagesWithoutEntry" in it && "onOpenPage(" in it }
    }
    private val homeScreen: String by lazy {
        homeFile("主页外壳（传入无入口页）") { "pagesWithoutEntry(" in it && "onOpenPage =" in it }
    }

    /** 判据与守卫只允许在 `core/domain` 里定义，别处再写一份就是两套语义。 */
    @Test
    fun `可达性判据只有一份实现`() {
        val names = setOf("reachableTabs", "unreachableRequiredTabs", "withoutTab", "withRule", "pagesWithoutEntry")
        val problems = productionFiles.flatMap { file ->
            file.functions()
                .filter { it.name in names }
                .map { "${file.repoPath()} 又定义了一份 ${it.name}" }
                .filterNot {
                    val p = file.repoPath()
                    p.startsWith("core/domain/") || p.startsWith("core/config/")
                }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `底栏编排写回前复验必达页`() {
        assertGuarded(
            screen = dockScreen,
            helper = "unreachableRequiredTabs(",
            writePattern = "homeDockTabs =",
        )
    }

    @Test
    fun `越界入口经 withRule 写回`() {
        assertGuarded(
            screen = overscrollScreen,
            helper = "withRule(",
            writePattern = "overscrollPage =",
        )
    }

    /**
     * 打不开的一级页必须在设置页「功能」组有一行入口。
     *
     * 判据：`pagesWithoutEntry` 的循环体里必须同时出现 `row(` 与 `onOpenPage(` ——
     * 只列出不给出入口等于没做；外壳侧必须调用领域判据并把 `onOpenPage` 传下去。
     */
    @Test
    fun `无入口页在设置页有入口`() {
        val text = productionFiles.firstOrNull { it.repoPath() == settingsScreen }?.codeText()
            ?: throw AssertionError("找不到 $settingsScreen，门禁失效")
        val block = entryBlock(text)
            ?: throw AssertionError("$settingsScreen 没有 pagesWithoutEntry 的遍历块，门禁失效")
        val body = text.substring(block)
        assertTrue(
            "$settingsScreen 的 pagesWithoutEntry 块里没有 row(：无入口页没有列出来",
            body.contains("row("),
        )
        assertTrue(
            "$settingsScreen 的 pagesWithoutEntry 块里没有 onOpenPage(：列出来了但点不动",
            body.contains("onOpenPage("),
        )

        val home = productionFiles.firstOrNull { it.repoPath() == homeScreen }?.codeText()
            ?: throw AssertionError("找不到 $homeScreen，门禁失效")
        assertTrue(
            "$homeScreen 没调用 pagesWithoutEntry(：入口列表的判据必须来自领域层",
            home.contains("pagesWithoutEntry("),
        )
        assertTrue(
            "$homeScreen 没把 onOpenPage 传给设置页：入口列出来点不动",
            home.contains("onOpenPage =") && home.contains("onOpenPage = { selectTab("),
        )
    }

    /**
     * 无入口页的遍历块：`pagesWithoutEntry` 之后的遍历头（`.forEach {` 或 `for (…) {`）
     * 对应的那个花括号块。只取这一个 —— 后面的兄弟块（别的 `.forEach`）不算，
     * 否则判据会被无关代码顶真。
     */
    private fun entryBlock(text: String): IntRange? {
        val index = text.indexOf("pagesWithoutEntry")
        if (index < 0) return null
        val forEach = text.indexOf(".forEach", index)
        val forLoop = text.indexOf("for (", index)
        val head = listOfNotNull(forEach.takeIf { it >= 0 }, forLoop.takeIf { it >= 0 }).minOrNull()
            ?: return null
        val open = text.indexOf('{', head)
        if (open < 0) return null
        // 遍历头与块之间不该再有花括号（那说明找错了对象）。
        val between = text.substring(head, open)
        if (between.contains('{') || between.contains('}')) return null
        val end = matchBrace(text, open) ?: return null
        return open..end
    }

    /**
     * 每个 `updateAdvanced { … }` 函数体都要调守卫；目标字段的每次赋值都要落在某个
     * 函数体里。两条合起来才排除「另开一条写盘路径」。
     */
    private fun assertGuarded(screen: String, helper: String, writePattern: String) {
        val text = productionFiles.firstOrNull { it.repoPath() == screen }?.codeText()
            ?: throw AssertionError("找不到 $screen，门禁失效")
        val blocks = updateBlocks(text)
        assertTrue("$screen 没有 TuneConfig.updateAdvanced 块，门禁失效", blocks.isNotEmpty())
        val unguarded = mutableListOf<String>()
        blocks.forEachIndexed { index, range ->
            if (!text.substring(range).contains(helper)) {
                unguarded += "$screen 第 ${index + 1} 个 updateAdvanced 块没有走 $helper"
            }
        }
        assertTrue(unguarded.joinToString("\n"), unguarded.isEmpty())

        val escaped = mutableListOf<String>()
        var index = text.indexOf(writePattern)
        while (index >= 0) {
            if (blocks.none { index in it }) {
                val line = text.substring(0, index).count { it == '\n' } + 1
                escaped += "$screen:$line 写 $writePattern 没落在 updateAdvanced 块里，绕过了必达页守卫"
            }
            index = text.indexOf(writePattern, index + 1)
        }
        assertTrue(escaped.joinToString("\n"), escaped.isEmpty())
    }

    /** `updateAdvanced { … }` 的函数体（花括号内部，含两端）。 */
    private fun updateBlocks(text: String): List<IntRange> {
        val needle = "updateAdvanced"
        val blocks = mutableListOf<IntRange>()
        var index = text.indexOf(needle)
        while (index >= 0) {
            val open = text.indexOf('{', index)
            if (open < 0) break
            // 参数与 `{` 之间不该再有别的语句；跨太远就是误配，直接失败。
            if (open - index > 80) throw AssertionError("updateAdvanced 与函数体花括号相隔过远，门禁无法判定")
            val end = matchBrace(text, open)
                ?: throw AssertionError("updateAdvanced 函数体花括号配不上，门禁失效")
            blocks += open..end
            index = text.indexOf(needle, end + 1)
        }
        return blocks
    }

    /** 从 [open]（指向 `{`）起找配对的 `}`；跳过字符串、字符字面量与注释。 */
    private fun matchBrace(text: String, open: Int): Int? {
        if (open >= text.length || text[open] != '{') return null
        var depth = 0
        var index = open
        while (index < text.length) {
            val ch = text[index]
            if (ch == '/' && index + 1 < text.length && text[index + 1] == '/') {
                while (index < text.length && text[index] != '\n') index++
                continue
            }
            if (ch == '/' && index + 1 < text.length && text[index + 1] == '*') {
                val end = text.indexOf("*/", index + 2)
                index = if (end < 0) text.length else end + 2
                continue
            }
            if (ch == '"' || ch == '\'') {
                index = skipLiteral(text, index)
                continue
            }
            when (ch) {
                '{' -> depth += 1

                '}' -> {
                    depth -= 1
                    if (depth == 0) return index
                }
            }
            index += 1
        }
        return null
    }

    private fun skipLiteral(text: String, start: Int): Int {
        val quote = text[start]
        if (quote == '"' && text.startsWith("\"\"\"", start)) {
            val end = text.indexOf("\"\"\"", start + 3)
            return if (end < 0) text.length else end + 3
        }
        var index = start + 1
        while (index < text.length) {
            if (text[index] == '\\') {
                index += 2
                continue
            }
            if (text[index] == quote) return index + 1
            index += 1
        }
        return text.length
    }
}
