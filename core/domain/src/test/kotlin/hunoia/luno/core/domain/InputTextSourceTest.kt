package hunoia.luno.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

/**
 * 「输入文本」来源的纯口径：落盘 id 稳定、未知回退固定文本、四类取值与时间格式。
 *
 * 格式一旦变化就等于改用户输入的内容，所以用固定时刻钉住，不读系统时钟 / 时区。
 */
class InputTextSourceTest {

    private val now = LocalDateTime.of(2026, 12, 12, 9, 5)

    @Test
    fun `ids are stable and unknown falls back to fixed text`() {
        assertEquals("text", InputTextSource.TEXT.id)
        assertEquals("clipboard", InputTextSource.CLIPBOARD.id)
        assertEquals("time", InputTextSource.TIME.id)
        assertEquals("date", InputTextSource.DATE.id)
        assertEquals("datetime", InputTextSource.DATETIME.id)

        assertEquals(InputTextSource.TEXT, InputTextSource.fromId(null))
        assertEquals(InputTextSource.TEXT, InputTextSource.fromId(""))
        assertEquals(InputTextSource.TEXT, InputTextSource.fromId("nope"))
        assertEquals(InputTextSource.CLIPBOARD, InputTextSource.fromId("clipboard"))
    }

    @Test
    fun `fixed text uses the text parameter`() {
        assertEquals("hello", InputTextSource.TEXT.resolve("hello", clipboard = "ignored", now = now))
        assertNull(InputTextSource.TEXT.resolve("  ", clipboard = "ignored", now = now))
    }

    @Test
    fun `clipboard uses the current clipboard text`() {
        assertEquals("copied", InputTextSource.CLIPBOARD.resolve("", clipboard = "copied", now = now))
        assertNull(InputTextSource.CLIPBOARD.resolve("ignored", clipboard = null, now = now))
        assertNull(InputTextSource.CLIPBOARD.resolve("ignored", clipboard = "  ", now = now))
    }

    @Test
    fun `time and date format from the supplied clock`() {
        assertEquals("09:05", InputTextSource.TIME.resolve("", null, now))
        assertEquals("2026-12-12", InputTextSource.DATE.resolve("", null, now))
        assertEquals("2026-12-12 09:05", InputTextSource.DATETIME.resolve("", null, now))
    }
}
