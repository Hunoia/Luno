package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 快速搜索数据源平台边界门禁（architecture §8.3「平台 API 只走 bridge」）：
 * 联系人 / 媒体库 / 短信 / 通话记录 / MediaStore 查询只允许出现在 `:core:bridge`，
 * `:feature:search` 等上层一律经 `QuickSearchStore` / `ImageOutput` 消费。
 */
class QuickSearchPlatformBoundaryTest {
    private val allowed =
        setOf(
            "core/bridge/src/main/java/hunoia/luno/bridge/system/QuickSearchStore.kt",
            "core/bridge/src/main/java/hunoia/luno/bridge/system/ImageOutput.kt",
        )

    private val forbiddenProviders =
        listOf(
            "android.provider.ContactsContract",
            "android.provider.Telephony",
            "android.provider.CallLog",
            "android.provider.MediaStore",
        )

    @Test
    fun `contact media sms call providers only live in core bridge`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())
        val offenders =
            productionFiles
                .filter { file ->
                    val code = file.codeText()
                    val imports = file.imports.map { it.name }
                    forbiddenProviders.any { provider ->
                        provider in code || imports.any { it == provider || it.startsWith("$provider.") }
                    }
                }
                .map { it.repoPath() }
                .filterNot { it in allowed }
        assertTrue(
            "平台查询 provider 只允许出现在 :core:bridge（上层请改用 QuickSearchStore / ImageOutput）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `allowed bridge files still own the platform queries`() {
        val missing =
            allowed.filterNot { site ->
                productionFiles.any { file ->
                    file.repoPath() == site &&
                        forbiddenProviders.any { provider -> provider in file.codeText() }
                }
            }
        assertTrue("白名单文件不存在或已不再使用平台 provider，请同步本门禁：${missing.joinToString()}", missing.isEmpty())
    }
}
