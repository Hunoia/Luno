package hunoia.luno.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 一级页来路状态（越界 / 页内跳转）的落盘往返与过期清理。
 */
class HomeTabOriginsTest {

    @Test
    fun `两类来路往返不变`() {
        val origins = HomeTabOrigins(overscroll = MainTab.Home, link = MainTab.Records)
        assertEquals(origins, HomeTabOrigins.decode(origins.encode()))
    }

    @Test
    fun `空来路往返为空`() {
        assertEquals(HomeTabOrigins(), HomeTabOrigins.decode(HomeTabOrigins().encode()))
    }

    @Test
    fun `旧版只存越界来路也能解码`() {
        val decoded = HomeTabOrigins.decode(MainTab.Home.name)
        assertEquals(MainTab.Home, decoded.overscroll)
        assertNull(decoded.link)
    }

    @Test
    fun `非法名字按无来路处理`() {
        val decoded = HomeTabOrigins.decode("Habits|Unknown")
        assertNull(decoded.overscroll)
        assertNull(decoded.link)
    }
}
