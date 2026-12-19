package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批量记录（跨记录项一次录入）结构门禁。
 *
 * 判据：
 * - 路由与页面都在（被整合提交删掉过一次，这里守住它不被顺手删掉）；
 * - 保存走**批量写入口**（一次事务），不是逐条 addEvent；
 * - 入口在记录 tab 顶栏（可达）。
 */
class EntryBatchRecordGateTest {

    private val routes = "feature/records/src/main/java/hunoia/luno/records/RecordsRoutes.kt"
    private val screen = "feature/records/src/main/java/hunoia/luno/records/record/EntryBatchRecordScreen.kt"
    private val home = "feature/home/src/main/java/hunoia/luno/home/HomeScreen.kt"

    @Test
    fun `批量记录有路由与页面`() {
        assertTrue("$routes 没有批量记录路由", codeOf(routes).contains("EntryBatchRecord"))
        assertTrue("批量记录页面缺失", codeOf(screen).contains("fun EntryBatchRecordScreen("))
    }

    @Test
    fun `批量保存走批量写入口`() {
        val code = codeOf(screen)
        assertTrue(
            "批量记录没有走批量写入口：一次保存不该写 N 次盘",
            code.contains("EntryCenter.addEvents("),
        )
        assertTrue(
            "批量记录逐条写事件：一次保存只能一次落盘",
            !code.contains("EntryCenter.addEvent("),
        )
    }

    @Test
    fun `批量记录入口在记录页顶栏`() {
        val code = codeOf(home)
        val recordsTab = code.substringAfter("if (mainTab == MainTab.Records) {")
        assertTrue(
            "记录页顶栏没有批量记录入口",
            recordsTab.contains("onNavToEntryBatch"),
        )
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
