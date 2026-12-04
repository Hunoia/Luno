package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.config.model.notification.IslandTextSource
import hunoia.luno.core.domain.IslandNotificationSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收起态浮岛（`param_island.bigIslandArea`）：左块 / 右块 / 主行 / 副行逐槽组装。
 *
 * 与展开态 `IslandCardPayloadTest` 分开：收起态读 [IslandLayout]，展开态读 `IslandCard`。
 * 断言文件级纯函数 [islandCollapsedArea]——不碰 android 类，JVM 直接调。
 */
class IslandLayoutPayloadTest {

    private val logo = IslandPublisher.KEY_LOGO

    private fun spec(layout: IslandLayout) = IslandNotificationSpec(
        channelId = "channel",
        notificationId = 1,
        title = "标题 Title",
        text = "正文 Line1\nLine2",
        capsuleText = "胶囊摘要",
        layout = layout,
    )

    private fun area(layout: IslandLayout) = islandCollapsedArea(spec(layout), logo)

    @Test
    fun `默认左图标加右文本`() {
        val area = area(IslandLayout.DEFAULT)
        val left = area.getJSONObject("imageTextInfoLeft")
        assertEquals(1, left.getInt("type"))
        assertEquals(logo, left.getJSONObject("picInfo").getString("pic"))
        assertFalse("默认左块不带文本", left.has("textInfo"))

        val right = area.getJSONObject("imageTextInfoRight")
        assertEquals(3, right.getInt("type"))
        assertEquals("胶囊摘要", right.getJSONObject("textInfo").getString("title"))
        assertFalse("默认单行", right.getJSONObject("textInfo").has("content"))
    }

    @Test
    fun `左块图标加文本时文本紧贴图标`() {
        val left = area(IslandLayout(left = IslandLayoutSlot.ICON_TEXT)).getJSONObject("imageTextInfoLeft")
        assertEquals(logo, left.getJSONObject("picInfo").getString("pic"))
        assertEquals("胶囊摘要", left.getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `左块纯文本不带图标`() {
        val left = area(IslandLayout(left = IslandLayoutSlot.TEXT)).getJSONObject("imageTextInfoLeft")
        assertFalse(left.has("picInfo"))
        assertEquals("胶囊摘要", left.getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `右块放图标`() {
        val right = area(IslandLayout(right = IslandLayoutSlot.ICON)).getJSONObject("imageTextInfoRight")
        assertEquals(2, right.getInt("type"))
        assertEquals(logo, right.getJSONObject("picInfo").getString("pic"))
        assertFalse(right.has("textInfo"))
    }

    @Test
    fun `左右都为空时回退默认版式`() {
        val area = area(IslandLayout(left = IslandLayoutSlot.NONE, right = IslandLayoutSlot.NONE))
        assertTrue(area.has("imageTextInfoLeft"))
        assertTrue(area.has("imageTextInfoRight"))
        assertEquals("胶囊摘要", area.getJSONObject("imageTextInfoRight").getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `副行写进 textInfo content 并单行化`() {
        val textInfo = area(
            IslandLayout(subtitleSource = IslandTextSource.TEXT),
        ).getJSONObject("imageTextInfoRight").getJSONObject("textInfo")
        assertEquals("正文 Line1 Line2", textInfo.getString("content"))
    }

    @Test
    fun `主行可按来源换成通知标题`() {
        val textInfo = area(
            IslandLayout(titleSource = IslandTextSource.TITLE),
        ).getJSONObject("imageTextInfoRight").getJSONObject("textInfo")
        assertEquals("标题 Title", textInfo.getString("title"))
    }

    @Test
    fun `主行来源缺文案时回退胶囊摘要`() {
        val missing = islandCollapsedArea(
            spec(IslandLayout(titleSource = IslandTextSource.TITLE)).copy(title = "", capsuleText = "只剩胶囊"),
            logo,
        )
        assertEquals(
            "只剩胶囊",
            missing.getJSONObject("imageTextInfoRight").getJSONObject("textInfo").getString("title"),
        )
    }

    @Test
    fun `主副行文本都转义`() {
        val escaped = islandCollapsedArea(
            spec(
                IslandLayout(
                    titleSource = IslandTextSource.TITLE,
                    subtitleSource = IslandTextSource.TEXT,
                ),
            ).copy(title = "A <b>", text = "C & D"),
            logo,
        ).getJSONObject("imageTextInfoRight").getJSONObject("textInfo")
        assertEquals("A &lt;b&gt;", escaped.getString("title"))
        assertEquals("C &amp; D", escaped.getString("content"))
    }
}
