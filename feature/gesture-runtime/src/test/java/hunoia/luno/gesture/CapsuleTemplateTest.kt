package hunoia.luno.gesture

import hunoia.luno.core.domain.CapsuleText
import org.junit.Assert.assertEquals
import org.junit.Test

/** 场景胶囊文案占位符：只换 `{app}` / `{screen}`，其余原样保留。 */
class CapsuleTemplateTest {

    @Test
    fun replacesBothPlaceholders() {
        assertEquals(
            "欢迎回到 B站 · 竖屏",
            CapsuleText.render("欢迎回到 {app} · {screen}", app = "B站", screen = "竖屏"),
        )
    }

    @Test
    fun leavesUnknownPlaceholdersUntouched() {
        assertEquals(
            "{time} 桌面",
            CapsuleText.render("{time} {app}", app = "桌面", screen = "竖屏"),
        )
    }

    @Test
    fun emptyTemplateStaysEmpty() {
        assertEquals("", CapsuleText.render("", app = "桌面", screen = "竖屏"))
    }
}
