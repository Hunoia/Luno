package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 自导航边界门禁（architecture §1.3 的唯一受控例外）。
 *
 * 「打开 Luno 自身页面」只允许经 `internal.openPage` 一个动作类型：
 * 页面清单来自 `PageCatalog`（模块声明），执行器只转发 pageId，
 * 主进程只有一个页面入口，且不按 pageId 写 `when`。
 */
class InternalPageActionTest {

    private val internalGroup =
        "feature/actions/src/main/java/hunoia/luno/action/definitions/InternalActionGroup.kt"
    private val actionDefinitions =
        "feature/actions/src/main/java/hunoia/luno/action/definitions/ActionDefinitions.kt"
    private val pageRouter = "app/src/main/java/hunoia/luno/ui/navigation/PageRouter.kt"
    private val mainActivity = "app/src/main/java/hunoia/luno/ui/MainActivity.kt"
    private val surfaceBridge = "app/src/main/java/hunoia/luno/runtime/SurfaceHostBridge.kt"

    private fun file(path: String) = productionFiles.first { it.repoPath() == path }

    @Test
    fun `openPage variants come from the page catalog`() {
        val variants = file(actionDefinitions).codeText()
        assertTrue("internal.openPage 变体必须来自 PageCatalog", "PageCatalog.all()" in variants)
        val text = file(internalGroup).codeText()
        assertTrue("internal.openPage 必须注册解码器", "\"internal.openPage\"" in text)
    }

    @Test
    fun `page router resolves the catalog instead of branching per page`() {
        val text = file(pageRouter).codeText()
        assertTrue("PageRouter 必须经 PageCatalog 解析", "PageCatalog.byId" in text)
        assertTrue(
            "PageRouter 不得按 pageId 写 when（§8.3：不得在扩展点实现内新增 when(typeId)）",
            !Regex("""when\s*\(\s*pageId""").containsMatchIn(text),
        )
    }

    @Test
    fun `main activity has a single page entry`() {
        val text = file(mainActivity).codeText()
        val reads = Regex("""getStringExtra\(\s*(?:[a-z.]+\.)?PageExtras\.EXTRA_PAGE_ID""").findAll(text).count()
        assertEquals("MainActivity 必须只有一个页面入口读取点", 1, reads)
        assertTrue("MainActivity 必须交给 PendingPage", "PendingPage.request" in text)
    }

    @Test
    fun `surface host owns the only self navigation start`() {
        val text = file(surfaceBridge).codeText()
        assertTrue("SurfaceHostBridge 必须实现 openInternalPage", "override fun openInternalPage" in text)
        assertTrue("自导航必须带页面 id 启动 MainActivity", "EXTRA_PAGE_ID" in text)
    }
}
