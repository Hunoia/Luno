package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 日历平台访问单口门禁（architecture §8.3「平台 API 只走 bridge」）。
 *
 * `android.provider.CalendarContract` 只允许出现在 `:core:bridge` 的 `CalendarStore`，
 * 上层（搜索、记录域）一律经 `CalendarStore` 读写。任何直接 import / 引用 CalendarContract
 * 的新代码都会在这里失败——否则会出现第二套日历读写实现，且绕开 bridge 的平台边界。
 */
class CalendarBoundaryTest {

    private val allowed =
        setOf(
            "core/bridge/src/main/java/hunoia/luno/bridge/system/CalendarStore.kt",
        )

    @Test
    fun `CalendarContract 只在 CalendarStore`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())

        val offenders =
            productionFiles
                .filter { "CalendarContract" in it.codeText() }
                .map { it.repoPath() }
                .filterNot { it in allowed }

        assertTrue(
            "CalendarContract 只允许出现在 :core:bridge 的 CalendarStore（上层请改用 CalendarStore）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `白名单里的 CalendarStore 仍然使用 CalendarContract`() {
        val missing =
            allowed.filterNot { site ->
                productionFiles.any { it.repoPath() == site && "CalendarContract" in it.codeText() }
            }
        assertTrue("白名单文件不存在或已不再使用 CalendarContract，请同步本门禁：${missing.joinToString()}", missing.isEmpty())
    }
}
