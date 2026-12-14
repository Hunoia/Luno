package hunoia.luno.arch

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 剪贴板单口门禁：业务代码不得直接碰 `ClipboardManager` / `ClipData`。
 *
 * 平台原语只能留在 `:core:bridge`；捕获监听是唯一例外（必须在 `:core:clipboard-store` 注册
 * `OnPrimaryClipChangedListener`，但它同样只转发给 `ClipboardCenter`）。
 * 页面 / feature / 面板一旦重新直连平台剪贴板，这里直接失败。
 *
 * 历史投影不在这条门禁里：`searchPool` / `recentTextEntries` 是 `:core:clipboard-store` 的
 * `internal` 实现，feature 侧调它直接编译失败（比 import 扫描更强的结构闸门）。
 */
class ClipboardSinglePortTest {
    private val platformImports =
        setOf(
            "android.content.ClipboardManager",
            "android.content.ClipData",
            "android.content.ClipDescription",
        )

    private val captureHosts =
        setOf(
            "core/clipboard-store/src/main/java/hunoia/luno/clipboard/ClipboardCapture.kt",
        )

    private fun KoFileDeclaration.isBridge(): Boolean = repoPath().startsWith("core/bridge/")

    @Test
    fun `only bridge and the capture host may import platform clipboard types`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())

        val offenders =
            productionFiles
                .filterNot { it.isBridge() || it.repoPath() in captureHosts }
                .flatMap { file ->
                    file.imports
                        .map { it.name }
                        .filter { it in platformImports }
                        .map { name -> "${file.repoPath()} 直接导入了 $name" }
                }

        assertTrue(
            "平台剪贴板类型只许 :core:bridge 与截取宿主使用（architecture §8.3 / §14.1）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `capture host still exists and is registered`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())
        val missing = captureHosts.filterNot { host -> productionFiles.any { it.repoPath() == host } }
        assertTrue("捕获宿主文件不存在，请同步本测试：${missing.joinToString()}", missing.isEmpty())
    }
}
