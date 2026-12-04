package hunoia.luno.config.model.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 按钮配色解析：样式 → (底色, 文字色)；强调色对比度自动选字。 */
class NotificationActionColorsTest {
    private fun resolve(
        style: NotificationActionButtonStyle,
        background: Int? = null,
        text: Int? = null,
        accent: Int? = null,
    ): ActionButtonColors = NotificationActionPalette.resolve(style, background, text, accent)

    @Test
    fun `无底色不写颜色键`() {
        val colors = resolve(NotificationActionButtonStyle.PLAIN)
        assertNull(colors.background)
        assertNull(colors.title)
    }

    @Test
    fun `彩色文字只给文字色`() {
        assertEquals(0xFFFF0000.toInt(), resolve(NotificationActionButtonStyle.TEXT_COLOR, text = 0xFFFF0000.toInt()).title)
        assertNull(resolve(NotificationActionButtonStyle.TEXT_COLOR).title)
    }

    @Test
    fun `系统蓝实底白字`() {
        val colors = resolve(NotificationActionButtonStyle.FILLED_SYSTEM)
        assertEquals(NotificationActionPalette.SYSTEM_BACKGROUND, colors.background)
        assertEquals(NotificationActionPalette.SYSTEM_TITLE, colors.title)
    }

    @Test
    fun `跟随强调色按对比度选字`() {
        val dark = resolve(NotificationActionButtonStyle.FILLED_ACCENT, accent = 0xFF1B1B1B.toInt())
        assertEquals(0xFF1B1B1B.toInt(), dark.background)
        assertEquals(NotificationActionPalette.SYSTEM_TITLE, dark.title)

        val light = resolve(NotificationActionButtonStyle.FILLED_ACCENT, accent = 0xFFFFE082.toInt())
        assertEquals(0xFFFFE082.toInt(), light.background)
        assertEquals(0xFF000000.toInt(), light.title)
    }

    @Test
    fun `没有强调色时回退系统蓝`() {
        val colors = resolve(NotificationActionButtonStyle.FILLED_ACCENT)
        assertEquals(NotificationActionPalette.SYSTEM_BACKGROUND, colors.background)
        assertEquals(NotificationActionPalette.SYSTEM_TITLE, colors.title)
    }

    @Test
    fun `自定义底色缺文字色时自动补`() {
        val colors = resolve(
            NotificationActionButtonStyle.FILLED_CUSTOM,
            background = 0xFFFFE082.toInt(),
        )
        assertEquals(0xFFFFE082.toInt(), colors.background)
        assertEquals(0xFF000000.toInt(), colors.title)
    }

    @Test
    fun `自定义没选底色回退系统蓝`() {
        val colors = resolve(NotificationActionButtonStyle.FILLED_CUSTOM, text = 0xFF00FF00.toInt())
        assertEquals(NotificationActionPalette.SYSTEM_BACKGROUND, colors.background)
        assertEquals(0xFF00FF00.toInt(), colors.title)
    }
}
