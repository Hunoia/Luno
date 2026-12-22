package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Sheet 顶栏结构门禁（ui-guidelines §4.4「sheet 动作区在顶部」）。
 *
 * 规则（结构断言，不判意图）：
 * 1. `LunoSheet` 的**公开参数集合固定**——调用方不得自带标题栏 / 标题槽 / 关闭按钮槽，
 *    顶栏（含标题、✕、动作组）是组件内建的；
 * 2. sheet chrome **只有一份实现**——别处不得再写一套 sheet 顶栏（两套 chrome = 两套外观）；
 * 3. 关闭 ✕ **落在组件内的顶栏实现里**（`SheetTopBar`），不在调用点各自画。
 *
 * 标题真正居中、胶囊模糊、整条毛玻璃这些视觉规则目前没有自动门禁（见 ui-guidelines §4.4 的
 * 「部分」标注）；本门禁只锁「结构上只有一条路」这件事。
 */
class SheetTopBarGateTest {
    private val sheetFile = "ui/design/src/main/java/hunoia/luno/ui/component/sheet/LunoSheet.kt"

    /** `LunoSheet` 的公开参数白名单：新增槽位 = 调用方又能自带 chrome，先改门禁再说。 */
    private val allowedParams = setOf(
        "onDismissRequest",
        "modifier",
        "showDragHandle",
        "initialDetent",
        "horizontalPadding",
        "title",
        "actions",
        "paneTitle",
        "bottomBar",
        "content",
    )

    /** sheet chrome 的实现名：只允许在 sheet 组件文件里出现一次。 */
    private val chromeNames = setOf("SheetTopBar", "SheetToolbarRow")

    @Test
    fun `sheet 公开参数集合固定，调用方不得自带顶栏`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())
        val sheet = productionFiles.firstOrNull { it.repoPath() == sheetFile }
        assertTrue("找不到 $sheetFile", sheet != null)
        val lunoSheet = sheet!!.functions().firstOrNull { it.name == "LunoSheet" }
        assertTrue("$sheetFile 里没有 LunoSheet", lunoSheet != null)

        val actual = lunoSheet!!.parameters.map { it.name }.toSet()
        assertEquals(
            "LunoSheet 的公开参数变了（新增槽位会让调用方绕过内建顶栏）：$actual",
            allowedParams,
            actual,
        )
    }

    @Test
    fun `sheet chrome 只有一份实现`() {
        val duplicates = productionFiles
            .filter { it.repoPath() != sheetFile }
            .flatMap { file ->
                file.functions()
                    .filter { it.name in chromeNames }
                    .map { "${file.repoPath()} 又定义了一份 ${it.name}" }
            }
        assertTrue(duplicates.joinToString("\n"), duplicates.isEmpty())
    }

    @Test
    fun `关闭按钮由内建顶栏提供`() {
        val file = productionFiles.firstOrNull { it.repoPath() == sheetFile }
        assertTrue("找不到 $sheetFile", file != null)
        val topBar = file!!.functions().firstOrNull { it.name == "SheetTopBar" }
        assertTrue("$sheetFile 里没有 SheetTopBar", topBar != null)
        // 关闭 ✕ 必须落在组件自己的顶栏实现里（内建），而不是散在调用点各画一枚。
        assertTrue(
            "内建顶栏 SheetTopBar 里没有关闭按钮",
            "LunoIcons.Close" in topBar!!.text,
        )
    }

    /**
     * 每张 sheet 右侧顶栏动作 **≤2、尽量 1**（ui-guidelines §4.4）：保存 / 确认优先放顶栏，
     * 复制等内容级操作放正文。
     *
     * 结构断言：遍历源码里每个 `LunoSheet(...)` 调用，取它的 `actions = { … }` 块，数其中
     * 直接调用的按钮 composable；>2 即失败。不解析函数定义本身。
     */
    @Test
    fun `每张 sheet 顶栏动作不超过 2 个`() {
        val root = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle.kts").isFile }
        assertTrue("找不到仓库根（向上没有 settings.gradle.kts）", root != null)

        val buttonRegex = Regex(
            """\b(?:ConfirmDestructiveIconButton|PressIconButton|LunoIconButton|PressTextButton|PressButton)\s*\(""",
        )
        val violations = mutableListOf<String>()
        var sheetCalls = 0

        root!!.walkTopDown()
            .onEnter { it.name != "build" && it.name != ".git" }
            .filter {
                it.isFile && it.extension == "kt" &&
                    it.path.contains("${File.separator}src${File.separator}main${File.separator}")
            }
            .forEach { file ->
                val text = file.readText()
                for (m in Regex("""\bLunoSheet\s*\(""").findAll(text)) {
                    val before = text.substring(maxOf(0, m.range.first - 8), m.range.first)
                    if (Regex("""fun\s+$""").containsMatchIn(before)) continue // 跳过函数定义
                    sheetCalls++
                    val open = m.range.last // 指向 '('
                    val close = matchBracket(text, open, '(', ')') ?: continue
                    val call = text.substring(open, close + 1)
                    val am = Regex("""\bactions\s*=\s*\{""").find(call) ?: continue
                    val ab = call.indexOf('{', am.range.first)
                    val ae = matchBracket(call, ab, '{', '}') ?: continue
                    val block = call.substring(ab, ae + 1)
                    val count = buttonRegex.findAll(block).count()
                    if (count > 2) {
                        val line = text.substring(0, m.range.first).count { it == '\n' } + 1
                        violations += "${file.relativeTo(root).path}:$line 顶栏有 $count 个动作"
                    }
                }
            }

        assertTrue("没有解析到任何 LunoSheet 调用，文件遍历失效", sheetCalls > 0)
        assertTrue(
            "sheet 顶栏动作超过 2 个（ui-guidelines §4.4：≤2、尽量 1，复制等内容级操作放正文）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    /**
     * sheet 悬浮底栏要比页面动作底栏矮（ui-guidelines §4.4）。
     *
     * 直接读源码里的 `val … = N.dp` 字面量比较，**不在单测里引用 theme token**——形状库字节码
     * 版本高于单测 JVM，一 import 就 `UnsupportedClassVersionError`（见 DockDimension 拆分说明）。
     */
    @Test
    fun `sheet 悬浮底栏比页面底栏矮`() {
        val root = repoRoot()
        fun tokenDp(file: String, name: String): Float {
            val text = File(root, file).readText()
            val m = Regex("""val\s+$name\s*=\s*([0-9.]+)\.dp""").find(text)
            assertTrue("在 $file 里找不到 val $name = N.dp", m != null)
            return m!!.groupValues[1].toFloat()
        }
        val sheet = tokenDp("ui/design/src/main/java/hunoia/luno/ui/theme/SheetDimension.kt", "SheetBottomBarHeight")
        val page = tokenDp("ui/design/src/main/java/hunoia/luno/ui/theme/ActionBarDimension.kt", "ActionBarHeight")
        assertTrue("SheetBottomBarHeight($sheet) 应小于页面 ActionBarHeight($page)", sheet < page)
    }

    private fun repoRoot(): File = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").isFile }

    /** 找 [s] 中从 [start]（指向开括号）起的配对闭括号下标；找不到返回 null。跳过注释与字符串。 */
    private fun matchBracket(s: String, start: Int, open: Char, close: Char): Int? {
        var depth = 0
        var i = start
        while (i < s.length) {
            val c = s[i]
            if (c == '/' && i + 1 < s.length && s[i + 1] == '/') {
                while (i < s.length && s[i] != '\n') i++
                continue
            }
            if (c == '/' && i + 1 < s.length && s[i + 1] == '*') {
                val end = s.indexOf("*/", i + 2)
                i = if (end < 0) s.length else end + 2
                continue
            }
            if (c == '"' || c == '\'') {
                i = skipLiteral(s, i)
                continue
            }
            when (c) {
                open -> depth++

                close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return null
    }

    private fun skipLiteral(s: String, start: Int): Int {
        val quote = s[start]
        if (quote == '"' && s.startsWith("\"\"\"", start)) {
            val end = s.indexOf("\"\"\"", start + 3)
            return if (end < 0) s.length else end + 3
        }
        var i = start + 1
        while (i < s.length) {
            if (s[i] == '\\') {
                i += 2
                continue
            }
            if (s[i] == quote) return i + 1
            i++
        }
        return s.length
    }
}
