package hunoia.luno.arch

import hunoia.luno.core.extension.FeatureCatalog
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageCatalog
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.home.knownPreviewKeys
import hunoia.luno.plugin.LunoPlugins
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 入口清单门禁（architecture §9.3）。
 *
 * 设置行与首页卡片只声明 `pageId`，页面注册在别处——拼错 id 不会编译失败，
 * 只会让行点了没反应。这个测试把三张表对起来：
 *
 * 1. 每条设置行的 `pageId` 都必须是已注册的 Route 页（Tab / Custom 走别的入口）；
 * 2. 每张首页卡的 `pageId` 同上；
 * 3. 每张首页卡的 `previewKey` 都必须有 UI 侧实现（否则卡片是空白构图）；
 * 4. 三张表的 id 不重复（`FeatureCatalog.install` 已 require，这里留一条可读的断言）。
 */
class SettingsCatalogGateTest {

    private fun install() {
        LunoPlugins.install(FeatureProcess.MAIN)
    }

    @Test
    fun `settings entries point at registered route pages`() {
        install()
        val offenders =
            FeatureCatalog.settings().mapNotNull { entry ->
                val target = PageCatalog.byId(entry.pageId)?.target
                when {
                    target == null -> "${entry.id} → 未注册的 pageId=${entry.pageId}"
                    target !is PageTarget.Route -> "${entry.id} → ${entry.pageId} 不是 Route 目标"
                    else -> null
                }
            }
        assertTrue(
            "设置行的 pageId 必须是已注册的 Route 页：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `home cards point at registered route pages`() {
        install()
        val offenders =
            FeatureCatalog.homeCards().mapNotNull { card ->
                val target = PageCatalog.byId(card.pageId)?.target
                when {
                    target == null -> "${card.id} → 未注册的 pageId=${card.pageId}"
                    target !is PageTarget.Route -> "${card.id} → ${card.pageId} 不是 Route 目标"
                    else -> null
                }
            }
        assertTrue(
            "首页卡的 pageId 必须是已注册的 Route 页：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `home card preview keys are implemented`() {
        install()
        val known = knownPreviewKeys
        val offenders =
            FeatureCatalog.homeCards()
                .filterNot { it.previewKey in known }
                .map { "${it.id} → previewKey=${it.previewKey}（已实现：$known）" }
        assertTrue(
            "首页卡的 previewKey 必须有 UI 侧构图实现：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `feature identities install alongside the lists`() {
        install()
        val entries = FeatureCatalog.all()
        assertTrue("功能身份必须随插件一起装入", entries.isNotEmpty())
        entries.forEach { entry ->
            assertTrue("${entry.id} 的 iconId 必须非空", entry.iconId.isNotBlank())
            assertTrue("${entry.id} 必须能按 id 取回", FeatureCatalog.byId(entry.id) == entry)
        }
    }

    @Test
    fun `catalog ids are unique`() {
        install()
        val settings = FeatureCatalog.settings().map { it.id }
        val cards = FeatureCatalog.homeCards().map { it.id }
        assertTrue("设置行 id 重复：$settings", settings.size == settings.toSet().size)
        assertTrue("首页卡 id 重复：$cards", cards.size == cards.toSet().size)
        assertTrue("设置行与首页卡都为空：插件未安装", settings.isNotEmpty() && cards.isNotEmpty())
    }
}
