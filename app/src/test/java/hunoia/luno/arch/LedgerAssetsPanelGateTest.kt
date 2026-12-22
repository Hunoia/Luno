package hunoia.luno.arch

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记账资产侧滑面板的门禁（ui-guidelines §5.1「页内全宽覆盖面板」条）。
 *
 * 五条判据：
 * 1. **手势 / 进度单口**：跟手滑入 / 收回、阈值提交与回落只有 `LedgerAssetsPanelController`
 *    所在文件一份实现；不得出现第二个左滑进资产的入口。
 * 2. **资产入口不进导航栈**：`LedgerAssets` 路由必须不存在（面板是页内覆盖层，返回键 /
 *    状态归属都在 tab 内容里）。
 * 3. **面板不叠 haze**：面板文件不得自建 haze source/effect；面板全开盖住旧页后，内嵌
 *    `LunoPage` 的页面级 hazeState 是当前屏唯一 source（§1 第 7 条），不算外部引用。
 * 4. **阈值单源**：`LedgerSwipeToAssetsThreshold` 只在主题 token 文件定义。
 * 5. **面板内容复用模板**：覆盖层只做 scrim / 手势 / 平移，内容必须是 `LedgerAssetsScreen`
 *    （LunoPage 模板）；行组件不得在面板里复制第二份。
 */
class LedgerAssetsPanelGateTest {

    /**
     * 按声明定位文件而不是锁死路径：正常拆分 / 移动文件不应触发门禁失败。
     * 真正要守的是「面板、控制器、模板页与阈值各自的归属和接线」。
     */
    private fun recordsFile(description: String, predicate: (String) -> Boolean): String = productionFiles.firstOrNull { it.repoPath().startsWith("feature/records/") && predicate(it.codeText()) }?.repoPath()
        ?: throw AssertionError("找不到 $description，门禁失效")

    private val tabContentFile: String by lazy {
        recordsFile("LedgerAssetsPanelController 定义") { Regex("""\bclass\s+LedgerAssetsPanelController\s*\(""").containsMatchIn(it) }
    }
    private val panelFile: String by lazy {
        recordsFile("LedgerAssetsPanel 定义") { Regex("""\bfun\s+LedgerAssetsPanel\s*\(""").containsMatchIn(it) }
    }
    private val screenFile: String by lazy {
        recordsFile("LedgerAssetsScreen 定义") { Regex("""\bfun\s+LedgerAssetsScreen\s*\(""").containsMatchIn(it) }
    }
    private val homeFile: String by lazy {
        productionFiles.firstOrNull {
            it.repoPath().startsWith("feature/home/") && "LedgerAssetsPanelController.Saver" in it.codeText()
        }?.repoPath() ?: throw AssertionError("找不到持有 LedgerAssetsPanelController.Saver 的主页文件，门禁失效")
    }
    private val dimensionFile: String by lazy {
        productionFiles.firstOrNull {
            it.repoPath().startsWith("ui/design/") &&
                Regex("""\bval\s+LedgerSwipeToAssetsThreshold\b""").containsMatchIn(it.codeText())
        }?.repoPath() ?: throw AssertionError("找不到 LedgerSwipeToAssetsThreshold 定义，门禁失效")
    }

    @Test
    fun `面板内容不叠 haze`() {
        val code = codeOf(panelFile)
        assertFalse(
            "$panelFile 自建了 haze source/effect：覆盖层不采样，面板内容页的 hazeState 在 LedgerAssetsScreen 内部",
            code.contains("hazeState") || code.contains("appHaze") || code.contains("hazeEffect"),
        )
    }

    @Test
    fun `面板内容由 LedgerAssetsScreen 承载`() {
        // 覆盖层只做 scrim / 手势 / 平移：内容必须是标准 Luno 页，不自带第二份行组件。
        val panel = codeOf(panelFile)
        assertTrue(
            "$panelFile 没有复用 LedgerAssetsScreen：面板内容只有一份模板实现（§1 单一实现）",
            panel.contains("LedgerAssetsScreen("),
        )
        for (symbol in listOf("NetWorthCard", "AccountBalanceRow")) {
            assertFalse(
                "$panelFile 定义了 $symbol：行组件只能在 LedgerAssetsScreen 所在文件里有一份",
                Regex("""\bfun\s+$symbol\b""").containsMatchIn(panel),
            )
        }
        // 行组件本体仍存在（防误删后判据空转）。
        val screen = codeOf(screenFile)
        for (symbol in listOf("NetWorthCard", "AccountBalanceRow")) {
            assertTrue(
                "$screenFile 丢失了 $symbol：判据失效",
                Regex("""\bfun\s+$symbol\b""").containsMatchIn(screen),
            )
        }
    }

    @Test
    fun `面板由记账 tab 内容持有`() {
        // 编排器（进度 / 手势 / 结算）归属 LedgerTabContent：状态跟随功能模块（architecture §8.4）。
        val code = codeOf(tabContentFile)
        assertTrue(
            "$tabContentFile 没有持有 LedgerAssetsPanelController：面板编排不在 tab 内容里",
            code.contains("LedgerAssetsPanelController"),
        )
        // 关闭手势与返回键接管都在面板层；判据要落在真实调用上，import / 注释不算。
        val panel = codeOf(panelFile)
        assertTrue(
            "$panelFile 没有调用 BackHandler：面板开着时返回键必须先关面板",
            panel.contains("BackHandler("),
        )
    }

    @Test
    fun `面板状态跨二级页保留`() {
        val home = codeOf(homeFile)
        assertTrue(
            "$homeFile 没有用 rememberSaveable + Controller.Saver 持有面板状态：进账户详情再返回会丢面板、落回记账主页",
            home.contains("rememberSaveable(") && home.contains("LedgerAssetsPanelController.Saver"),
        )
        val controller = codeOf(tabContentFile)
        assertTrue(
            "$tabContentFile 的 LedgerAssetsPanelController 没有暴露 Saver：返回 / 旋转无法恢复开合进度",
            controller.contains("val Saver"),
        )
    }

    @Test
    fun `资产入口不进导航栈`() {
        val offenders = productionFiles
            .filter { file ->
                val code = file.codeText()
                code.contains("navigation.LedgerAssets") || code.contains("myComposable<LedgerAssets>")
            }
            .map { "${it.repoPath()} 引用了 LedgerAssets 路由：资产面板是页内覆盖层，不走导航" }
        assertTrue(offenders.joinToString("\n"), offenders.isEmpty())
        // 路由本体也不许再登记回来（任何模块都不行）。
        val redeclared =
            productionFiles
                .filter { Regex("""data object LedgerAssets\b""").containsMatchIn(it.codeText()) }
                .map { it.repoPath() }
        assertTrue(
            "以下文件重新声明了 LedgerAssets 路由：资产入口已页内化\n" + redeclared.joinToString("\n"),
            redeclared.isEmpty(),
        )
    }

    @Test
    fun `左滑阈值只在 Dimension 定义`() {
        val redefinitions = productionFiles
            .filter { it.repoPath() != dimensionFile }
            .filter { file ->
                Regex("""\bval\s+LedgerSwipeToAssetsThreshold\b""").containsMatchIn(file.codeText())
            }
            .map { "${it.repoPath()} 重复定义左滑阈值，阈值只能有主题 token 文件一份" }
        assertTrue(redefinitions.joinToString("\n"), redefinitions.isEmpty())
    }

    private fun codeOf(path: String): String {
        val file = productionFiles.firstOrNull { it.repoPath() == path }
            ?: throw AssertionError("找不到 $path，门禁失效")
        // 判据落在真实调用上：剥掉行 / 块注释（保留换行），注释掉的代码不算实现。
        return stripComments(file.codeText())
    }

    /** 去掉行注释与块注释（保留换行，行号不漂移）；字符串字面量不剥。 */
    private fun stripComments(code: String): String {
        val out = StringBuilder(code.length)
        var index = 0
        while (index < code.length) {
            when {
                code.startsWith("//", index) -> {
                    while (index < code.length && code[index] != '\n') index++
                }

                code.startsWith("/*", index) -> {
                    val end = code.indexOf("*/", index + 2).let { if (it < 0) code.length else it + 2 }
                    out.append(code.substring(index, end).replace(Regex("[^\n]"), " "))
                    index = end
                }

                else -> {
                    out.append(code[index])
                    index++
                }
            }
        }
        return out.toString()
    }
}
