package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
