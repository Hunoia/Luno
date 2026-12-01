package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用图标单口门禁：全站取「应用 / Activity 图标」必须经 `:core:bridge` 的 `AppIcons.drawable`。
 *
 * 这是应用图标包（`AppIconPacks`）与单 App 覆盖能生效的前提：任何一处直接调
 * `PackageManager.getApplicationIcon` / `getActivityIcon` 都会绕过图标包，表现为
 * 「某几个页面还是系统图标」。图标包自己的资源查询（`getResourcesForApplication`）不在此列，
 * 它另有合法用途（快捷方式图标等）。
 */
class AppIconSinglePortTest {
    private val platformCalls =
        listOf(
            "getApplicationIcon(",
            "getActivityIcon(",
        )

    @Test
    fun `app icon lookups stay in core bridge`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())

        val offenders =
            productionFiles
                .filterNot { it.repoPath().startsWith("core/bridge/") }
                .flatMap { file ->
                    val text = file.codeText()
                    platformCalls
                        .filter { it in text }
                        .map { call -> "${file.repoPath()} 直接调用了 $call" }
                }

        assertTrue(
            "应用图标只能经 AppIcons.drawable（core/bridge），否则绕过应用图标包：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
