package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandLayoutSide
import hunoia.luno.config.model.notification.IslandLayoutSlot
import hunoia.luno.core.domain.IslandNotificationSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收起态浮岛（`param_island.bigIslandArea`）：左右块各自独立的槽位 / 主行 / 副行 / 前置标题。
 *
 * 文案模板由门面提前渲染；这里断言文件级纯函数 [islandCollapsedArea] 的最终组装。
 */
class IslandLayoutPayloadTest {

    private val logo = IslandPublisher.KEY_LOGO

    private fun resolve(template: String) = template
        .replace("{title}", "标题 Title")
        .replace("{body}", "正文 Line1\nLine2")
        .replace("{capsule}", "胶囊摘要")

    private fun resolve(side: IslandLayoutSide) = side.copy(
        titleTemplate = resolve(side.titleTemplate),
        subtitleTemplate = resolve(side.subtitleTemplate),
        frontTitleTemplate = resolve(side.frontTitleTemplate),
    )

    private fun spec(layout: IslandLayout) = IslandNotificationSpec(
        channelId = "channel",
        notificationId = 1,
        title = "标题 Title",
        text = "正文 Line1\nLine2",
        capsuleText = "胶囊摘要",
        layout = layout.copy(left = resolve(layout.left), right = resolve(layout.right)),
    )

    private fun area(layout: IslandLayout) = islandCollapsedArea(spec(layout), logo)

    private fun leftText(layout: IslandLayout) = area(layout)
        .getJSONObject("imageTextInfoLeft")
        .getJSONObject("textInfo")

    private fun rightText(layout: IslandLayout) = area(layout)
        .getJSONObject("imageTextInfoRight")
        .getJSONObject("textInfo")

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
        val left = area(IslandLayout(left = IslandLayoutSide(slot = IslandLayoutSlot.ICON_TEXT)))
            .getJSONObject("imageTextInfoLeft")
        assertEquals(logo, left.getJSONObject("picInfo").getString("pic"))
        assertEquals("标题 Title", left.getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `左块纯文本不带图标`() {
        val left = area(IslandLayout(left = IslandLayoutSide(slot = IslandLayoutSlot.TEXT)))
            .getJSONObject("imageTextInfoLeft")
        assertFalse(left.has("picInfo"))
        assertEquals("标题 Title", left.getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `右块放图标`() {
        val right = area(IslandLayout(right = IslandLayoutSide(slot = IslandLayoutSlot.ICON)))
            .getJSONObject("imageTextInfoRight")
        assertEquals(2, right.getInt("type"))
        assertEquals(logo, right.getJSONObject("picInfo").getString("pic"))
        assertFalse(right.has("textInfo"))
    }

    @Test
    fun `左右都为空时回退默认版式`() {
        val area = area(
            IslandLayout(
                left = IslandLayoutSide(slot = IslandLayoutSlot.NONE),
                right = IslandLayoutSide(slot = IslandLayoutSlot.NONE, titleTemplate = "{capsule}"),
            ),
        )
        assertTrue(area.has("imageTextInfoLeft"))
        assertTrue(area.has("imageTextInfoRight"))
        assertEquals("胶囊摘要", area.getJSONObject("imageTextInfoRight").getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `副行写进 textInfo content 并单行化`() {
        val textInfo = rightText(
            IslandLayout(
                right = IslandLayoutSide(
                    slot = IslandLayoutSlot.TEXT,
                    subtitleTemplate = "{body}",
                ),
            ),
        )
        assertEquals("正文 Line1 Line2", textInfo.getString("content"))
    }

    @Test
    fun `主行可按模板换成胶囊摘要`() {
        val textInfo = rightText(
            IslandLayout(
                right = IslandLayoutSide(
                    slot = IslandLayoutSlot.TEXT,
                    titleTemplate = "{capsule}",
                ),
            ),
        )
        assertEquals("胶囊摘要", textInfo.getString("title"))
    }

    @Test
    fun `左右主副行模板互相独立`() {
        val layout = IslandLayout(
            left = IslandLayoutSide(
                slot = IslandLayoutSlot.ICON_TEXT,
                titleTemplate = "{title}",
                subtitleTemplate = "{body}",
            ),
            right = IslandLayoutSide(
                slot = IslandLayoutSlot.TEXT,
                titleTemplate = "{capsule}",
                subtitleTemplate = "",
            ),
        )
        val left = leftText(layout)
        val right = rightText(layout)
        assertEquals("标题 Title", left.getString("title"))
        assertEquals("正文 Line1 Line2", left.getString("content"))
        assertEquals("胶囊摘要", right.getString("title"))
        assertFalse("右侧副行模板为空时不写 content", right.has("content"))
    }

    @Test
    fun `左右前置小标题互相独立`() {
        val layout = IslandLayout(
            left = IslandLayoutSide(slot = IslandLayoutSlot.TEXT, frontTitleTemplate = "左"),
            right = IslandLayoutSide(slot = IslandLayoutSlot.TEXT, frontTitleTemplate = "右"),
        )
        assertEquals("左", leftText(layout).getString("frontTitle"))
        assertEquals("右", rightText(layout).getString("frontTitle"))
    }

    @Test
    fun `空模板不写对应字段`() {
        val layout = IslandLayout(
            right = IslandLayoutSide(
                slot = IslandLayoutSlot.TEXT,
                titleTemplate = "",
                subtitleTemplate = "",
                frontTitleTemplate = "",
            ),
        )
        val right = rightText(layout)
        assertFalse(right.has("title"))
        assertFalse(right.has("content"))
        assertFalse(right.has("frontTitle"))
    }

    @Test
    fun `主副行文本都转义`() {
        val escaped = islandCollapsedArea(
            spec(
                IslandLayout(
                    right = IslandLayoutSide(
                        slot = IslandLayoutSlot.TEXT,
                        titleTemplate = "A <b>",
                        subtitleTemplate = "C & D",
                    ),
                ),
            ),
            logo,
        ).getJSONObject("imageTextInfoRight").getJSONObject("textInfo")
        assertEquals("A &lt;b&gt;", escaped.getString("title"))
        assertEquals("C &amp; D", escaped.getString("content"))
    }
}
