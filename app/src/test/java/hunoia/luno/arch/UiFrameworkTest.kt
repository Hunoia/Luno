package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * UI 框架门禁：页面只允许走 `LunoPage` + 内容助手，形状 / 间距只允许走 token。
 *
 * 迁移期用 `ui-framework-baseline.txt` 记录存量违规（按 规则|文件 计数），双向棘轮：
 * 实测高于基线 = 新增违规；低于基线 = 基线过期，必须重新生成后才算收窄。新文件没有任何豁免。
 *
 * `raw-dp` 的作用域比其余规则宽一档（[isStrictDp]）：记录域已完成调用点清零，裸 dp 只允许
 * 出现在文件顶部的具名常量声明行里（[dpDeclarationLine]）。该豁免只对记录域生效——其它模块
 * 仍按「任何数值都算」的老口径收窄，避免顺手放宽它们的基线。其余规则仍只覆盖页面级 UI。
 *
 * 基线只由本测试生成，不另维护脚本：
 * `./gradlew :app:testDebugUnitTest --tests 'hunoia.luno.arch.UiFrameworkTest' -PlunoUpdateUiBaseline=true`
 */
class UiFrameworkTest {
    private val designRoot = "ui/design/src/main/java/"

    /** 桌面部件（Glance）不走 Compose 主题，不在本门禁范围。 */
    private val inScope: (path: String) -> Boolean = { it.startsWith("app/src/main/") || it.startsWith("feature/") || it.startsWith(designRoot) }

    /** 严格区（ui-guidelines §1 第 2 条）：页面级 Compose UI，零裸 dp / 裸字号。 */
    private val isStrictUi: (path: String) -> Boolean = { it.startsWith("app/src/main/java/hunoia/luno/ui/") || (it.startsWith("feature/") && ("/settings/" in it || "/ui/" in it)) }

    /**
     * dp 严格区：页面级 UI + 记录域全量。
     *
     * 记录域（`:feature:records`）的调用点已经清零，剩下的 `.dp` 只在文件顶部声明具名常量；
     * 不再把「记录域的间距」排除在门禁外，否则每轮样式收口都会被下一轮重新写回来。
     */
    private val isStrictDp: (path: String) -> Boolean = { isStrictUi(it) || it.startsWith("feature/records/src/main/java/") }

    /** 文件顶部的 dp 常量声明行：允许保留数值，调用点仍然禁止。 */
    private val dpDeclarationLine = Regex("""^\s*(?:private |internal |public )?val [A-Za-z0-9_]+ = \d+(?:\.\d+)?\.dp\s*$""")

    /** 声明行豁免只给记录域：那里的自绘几何按 ui-guidelines §1 第 2 条集中在文件顶部。 */
    private val dpDeclarationScope: (path: String) -> Boolean = { it.startsWith("feature/records/src/main/java/") }

    private val isPageOrSettings: (path: String) -> Boolean = { isStrictUi(it) }

    private val updateBaseline = System.getProperty("luno.updateUiBaseline") == "true"

    private val rules =
        listOf(
            Rule("removed-page-template", Regex("""\b(LunoScreen|LunoScreenLazy|LunoScreenPlain|HomeShell|FloatingContentBottom)\b""")) { true },
            Rule("scaffold-outside-design", Regex("""\bScaffold\s*\(""")) { !it.startsWith(designRoot) },
            Rule(
                id = "raw-dp",
                pattern = Regex("""\b\d+(?:\.\d+)?\.dp\b"""),
                include = { isStrictDp(it) && !it.contains("/ui/theme/") },
                skipLines = { path -> if (dpDeclarationScope(path)) dpDeclarationLine else null },
            ),
            Rule("raw-font-size", Regex("""\bfontSize\s*=\s*\d""")) { isStrictUi(it) && "/ui/theme/" !in it },
            Rule("manual-segmented-shape", Regex("""\bsegmentedShape\s*\(""")) { isPageOrSettings(it) },
            Rule("direct-lazy-column", Regex("""\bLazyColumn\s*\(""")) { isPageOrSettings(it) },
            Rule("direct-material-card", Regex("""\bCard\s*\(""")) { isPageOrSettings(it) },
            // 输入形态统一走 LunoInputRow / LunoCardInput / LunoDialogField；设计模块里的
            // 搜索框与输入框实现是唯一实现处，不在门禁内。
            Rule("raw-text-input", Regex("""\b(Outlined)?TextField\s*\(""")) { !it.startsWith(designRoot) },
            // 弹层与浮层只在设计模块实现（AnchoredDialog / LunoSheet / Tooltip 等）；页面直接引 Dialog / Popup 会绕开遮罩 / 退场 / 槽位契约。
            Rule("raw-dialog", Regex("""\bDialog\s*\(""")) { !it.startsWith(designRoot) },
            Rule("raw-popup", Regex("""\bPopup\s*\(""")) { !it.startsWith(designRoot) },
            // 页面不手写出入场动画（ui-guidelines §3.1）：显隐走内容助手的模板槽位，动效档位才跟手。
            Rule("raw-animated-visibility", Regex("""\b(AnimatedVisibility|animateContentSize)\s*\(""")) { path -> isPageOrSettings(path) },
            // 可点条目走 pressClickable / 行组件（ui-guidelines §5.3）；Glance 部件只有自己的 clickable，不在其列。
            Rule("raw-clickable", Regex("""\.clickable\s*\(""")) { path ->
                inScope(path) && isStrictUi(path) && "/widget/" !in path
            },
            // 行内控件（开关 / 复选框 / 分隔线）走 LunoSwitch / LunoCheckbox / LunoDivider，不在页面直接引 M3。
            Rule("raw-m3-control", Regex("""\b(Switch|Checkbox|HorizontalDivider|VerticalDivider)\s*\(""")) { path -> !path.startsWith(designRoot) },
            // 容器色只能从主题层的色阶 token 取（page / card / raised / floating / track / subtle）。
            // 直读 surface / surfaceBright / surfaceContainer* 会在自定义色板下写出「菜单比页面还暗」这类层级反转。
            Rule("raw-surface-color", Regex("""colorScheme\.surface[A-Za-z]*\b""")) {
                !it.startsWith("ui/design/src/main/java/hunoia/luno/ui/theme/")
            },
            // 展开 / 收起箭头统一走 LunoExpandChevron（ui-guidelines §3.2「展开 / 收起箭头唯一实现」）：
            // 展开态图标由它自己旋转 ExpandMore 得到，业务代码不应直接引 ExpandLess。
            Rule("raw-expand-chevron", Regex("""LunoIcons\.ExpandLess\b""")) { !it.startsWith(designRoot) },
        )

    private data class Rule(
        val id: String,
        val pattern: Regex,
        /** 按路径给出「逐行跳过」的模式（null = 不跳过）：dp 常量声明行允许保留数值。 */
        val skipLines: ((path: String) -> Regex?)? = null,
        val include: (path: String) -> Boolean,
    )

    @Test
    fun `pages follow the Luno framework`() {
        val measured = measure()
        assertTrue("生产源码为空，门禁 scope 解析失败", measured.isNotEmpty())
        val allowed = readBaseline()
        val allowedPaths = allowed.filterKeys { !it.startsWith("TOTAL|") }
        val allowedTotals = allowed.filterKeys { it.startsWith("TOTAL|") }.mapKeys { it.key.removePrefix("TOTAL|") }
        val problems = mutableListOf<String>()
        measured.forEach { (key, count) ->
            val cap = allowedPaths[key] ?: 0
            if (count > cap) problems += "$key  实测 $count > 基线 $cap"
        }
        allowedPaths.forEach { (key, cap) ->
            val count = measured[key] ?: 0
            if (count < cap) problems += "$key  实测 $count < 基线 $cap（基线过期）"
        }
        val measuredTotals = ruleTotals(measured)
        measuredTotals.forEach { (rule, total) ->
            val cap = allowedTotals[rule]
            when {
                cap == null -> problems += "TOTAL|$rule  缺总量基线"
                total > cap -> problems += "TOTAL|$rule  实测 $total > 总量基线 $cap（禁止靠拆文件 / 重生成基线扩大存量）"
                total < cap -> problems += "TOTAL|$rule  实测 $total < 总量基线 $cap（基线过期）"
            }
        }
        allowedTotals.keys.filter { it !in measuredTotals }.forEach { rule ->
            problems += "TOTAL|$rule  总量基线已无对应违规"
        }
        assertTrue(
            buildString {
                appendLine("UI 框架门禁失败：")
                problems.forEach { appendLine("  $it") }
                appendLine("新增违规请改用 token / Luno 组件；存量减少后按上面的命令重新生成基线以收紧。")
            },
            problems.isEmpty(),
        )
    }

    @Test
    fun `regenerate baseline`() {
        assumeTrue("仅 -PlunoUpdateUiBaseline=true 时生成基线", updateBaseline)
        val measured = measure()
        val file = baselineFile()
        val totals = ruleTotals(measured)
        val lines =
            listOf("# AUTO-GENERATED by UiFrameworkTest；规则|仓库相对路径|计数；TOTAL|规则|总量") +
                measured.entries.sortedBy { it.key }.map { "${it.key}|${it.value}" } +
                totals.toSortedMap().map { "TOTAL|${it.key}|${it.value}" }
        file.writeText(lines.joinToString("\n", postfix = "\n"))
        println("wrote ${file.path} (${measured.size} entries, ${totals.size} rule totals)")
    }

    private fun ruleTotals(measured: Map<String, Int>): Map<String, Int> = measured.entries
        .groupBy({ it.key.substringBefore('|') }, { it.value })
        .mapValues { (_, counts) -> counts.sum() }

    /** 每个（规则|文件）的违规计数；不含 0 值条目。 */
    private fun measure(): Map<String, Int> = productionFiles
        .filter { inScope(it.repoPath()) }
        .flatMap { file ->
            val text = file.codeText()
            rules.filter { rule -> rule.include(file.repoPath()) }.mapNotNull { rule ->
                val skip = rule.skipLines?.invoke(file.repoPath())
                val hits = if (skip == null) {
                    rule.pattern.findAll(text).count()
                } else {
                    text.lineSequence()
                        .filterNot { skip.containsMatchIn(it) }
                        .sumOf { rule.pattern.findAll(it).count() }
                }
                if (hits == 0) null else "${rule.id}|${file.repoPath()}" to hits
            }
        }.toMap()

    private fun baselineFile(): File {
        val root = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }
        return File(root, "app/src/test/resources/ui-framework-baseline.txt")
    }

    private fun readBaseline(): Map<String, Int> {
        val stream = javaClass.getResourceAsStream("/ui-framework-baseline.txt") ?: return emptyMap()
        return stream.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val i = line.lastIndexOf('|')
                    if (i <= 0) null else line.substring(0, i) to line.substring(i + 1).toInt()
                }.toMap()
        }
    }
}
