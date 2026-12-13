package hunoia.luno.plugin

import hunoia.luno.action.definitions.ActionDefinitions
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 插件 → 动作的端到端投影：`PageCatalog` 里的每个页面都必须是
 * `internal.openPage` 的一个变体，参数 `pageId` 与页面 id 一致。
 *
 * 这是「模块声明页面 → 选择页 / 搜索出现一行」的契约测试。
 */
class OpenPageCatalogTest {

    @Test
    fun `openPage variants mirror the page catalog`() {
        LunoPlugins.install(FeatureProcess.MAIN)
        val definition = requireNotNull(ActionDefinitions.byTypeId("internal.openPage")) {
            "internal.openPage 未注册"
        }
        val pages = PageCatalog.all()
        assertTrue("页面清单为空：插件未安装", pages.isNotEmpty())

        assertEquals(
            "openPage 变体必须与 PageCatalog 一一对应",
            pages.map { it.id }.toSet(),
            definition.variants.map { it.key }.toSet(),
        )
        definition.variants.forEach { variant ->
            assertEquals("变体参数 pageId 必须等于页面 id", variant.key, variant.params["pageId"])
        }
    }
}
