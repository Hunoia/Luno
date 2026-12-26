package hunoia.luno.capability.notify

import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandLayout
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandProgressPlacement
import hunoia.luno.config.model.notification.IslandProgressStyle
import hunoia.luno.core.domain.IslandNotificationSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 超级岛主卡组件的 payload 组装：`iconTextInfo`（左图标）/ `baseInfo`（右图标 / 分割线）/
 * `hintInfo`（底部提示）/ `bigIslandArea`（仅浮岛触发信号）。
 *
 * 断言的是文件级纯函数 [islandCardJson] / [islandCollapsedArea]——不碰 android 类，JVM 直接调。
 * 结论来自 2026-12 HyperOS 4 真机：卡片正文只由主卡组件渲染，`bigIslandArea` 的图文块内容
 * 不显示（见 docs/archive.md）。
 */
class IslandCardPayloadTest {

    private val logo = IslandPublisher.KEY_LOGO

    private fun resolve(template: String) = template
        .replace("{title}", "标题 Title")
        .replace("{body}", "正文 Line1\nLine2")
        .replace("{capsule}", "胶囊摘要")

    private fun spec(card: IslandCard) = IslandNotificationSpec(
        channelId = "channel",
        notificationId = 1,
        title = "标题 Title",
        text = "正文 Line1\nLine2",
        capsuleText = "胶囊摘要",
        card = card.copy(
            titleTemplate = resolve(card.titleTemplate),
            subtitleTemplate = resolve(card.subtitleTemplate),
            hintTemplate = resolve(card.hintTemplate),
            hintSubtitleTemplate = resolve(card.hintSubtitleTemplate),
            hintContentTemplate = resolve(card.hintContentTemplate),
            hintSubContentTemplate = resolve(card.hintSubContentTemplate),
        ),
        layout = IslandLayout.DEFAULT.copy(
            right = IslandLayout.DEFAULT.right.copy(
                titleTemplate = resolve(IslandLayout.DEFAULT.right.titleTemplate),
            ),
        ),
    )

    private fun card(card: IslandCard = IslandCard.DEFAULT) = islandCardJson(spec(card), null, logo)

    @Test
    fun `默认排版只有左图标主卡`() {
        val json = card()
        val iconText = json.getJSONObject("iconTextInfo")
        assertEquals("标题 Title", iconText.getString("title"))
        assertEquals("正文 Line1 Line2", iconText.getString("content"))
        assertEquals("动画图标 src 指向应用图标", logo, iconText.getJSONObject("animIconInfo").getString("src"))
        assertFalse("默认不写 baseInfo", json.has("baseInfo"))
        assertFalse("默认不写 hintInfo", json.has("hintInfo"))
    }

    @Test
    fun `右图标走 baseInfo 的 picFunction 且不写 iconTextInfo`() {
        val json = card(IslandCard(icon = IslandCardIcon.RIGHT))
        assertFalse(json.has("iconTextInfo"))
        val base = json.getJSONObject("baseInfo")
        assertEquals(IslandPublisher.BASE_INFO_TYPE, base.getInt("type"))
        assertEquals(logo, base.getString("picFunction"))
        assertEquals("标题 Title", base.getString("title"))
    }

    @Test
    fun `无图标走不带 picFunction 的 baseInfo 纯文本卡`() {
        val json = card(IslandCard(icon = IslandCardIcon.NONE))
        assertFalse(json.has("iconTextInfo"))
        val base = json.getJSONObject("baseInfo")
        assertFalse("纯文本卡不写功能图标", base.has("picFunction"))
        assertEquals("标题 Title", base.getString("title"))
        assertEquals("正文 Line1 Line2", base.getString("content"))
    }

    @Test
    fun `分割线写在 baseInfo 且同时作用于内容与功能图标分隔`() {
        val base = card(IslandCard(divider = true)).getJSONObject("baseInfo")
        assertTrue(base.getBoolean("showDivider"))
        assertTrue(base.getBoolean("showContentDivider"))
    }

    @Test
    fun `底部提示独立成 hintInfo 并转义`() {
        val json = card(IslandCard(hintTemplate = "点击 <结束>"))
        val hint = json.getJSONObject("hintInfo")
        assertEquals(IslandPublisher.HINT_TYPE_TEXT, hint.getInt("type"))
        assertEquals("点击 &lt;结束&gt;", hint.getString("title"))
    }

    @Test
    fun `副行模板为空时省略 content`() {
        val iconText = card(IslandCard(subtitleTemplate = "")).getJSONObject("iconTextInfo")
        assertFalse(iconText.has("content"))
    }

    @Test
    fun `主行模板改成胶囊摘要`() {
        val iconText = card(IslandCard(titleTemplate = "{capsule}")).getJSONObject("iconTextInfo")
        assertEquals("胶囊摘要", iconText.getString("title"))
    }

    @Test
    fun `主行与副行模板都为空时不写标题正文`() {
        val iconText = card(IslandCard(titleTemplate = "", subtitleTemplate = "")).getJSONObject("iconTextInfo")
        assertFalse(iconText.has("title"))
        assertFalse(iconText.has("content"))
    }

    @Test
    fun `强调色只染标题`() {
        val iconText = islandCardJson(spec(IslandCard.DEFAULT), "#FF00AA", logo).getJSONObject("iconTextInfo")
        assertEquals("#FF00AA", iconText.getString("colorTitle"))
        assertEquals("#FF00AA", iconText.getString("colorTitleDark"))
        assertFalse(iconText.has("colorContent"))
    }

    @Test
    fun `进度条跟随通知进度且颜色必填`() {
        val followed = spec(IslandCard.DEFAULT).copy(progressPercent = 30)
        val json = islandCardJson(followed, null, logo)
        val progress = json.getJSONObject("progressInfo")
        assertEquals(30, progress.getInt("progress"))
        assertEquals(IslandPublisher.DEFAULT_PROGRESS_COLOR, progress.getString("colorProgress"))
        // 有进度条时会带上 baseInfo（进度卡片走 baseInfo 卡）。
        assertTrue(json.has("baseInfo"))
    }

    @Test
    fun `没有进度数据时不画进度条`() {
        assertFalse(islandCardJson(spec(IslandCard.DEFAULT), null, logo).has("progressInfo"))
        assertNull(islandProgressJson(spec(IslandCard.DEFAULT), null))
    }

    @Test
    fun `固定进度忽略通知数据且可被强调色染色`() {
        val fixed = spec(
            IslandCard.DEFAULT,
        ).copy(
            progress = IslandProgressStyle(mode = IslandProgressMode.FIXED, fixedPercent = 75),
        )
        val progress = islandProgressJson(fixed, "#FF00AA")!!
        assertEquals(75, progress.getInt("progress"))
        assertEquals("#FF00AA", progress.getString("colorProgress"))
    }

    @Test
    fun `关闭进度时即使有数据也不画`() {
        val off = spec(IslandCard.DEFAULT).copy(
            progressPercent = 80,
            progress = IslandProgressStyle(mode = IslandProgressMode.OFF),
        )
        assertNull(islandProgressJson(off, null))
    }

    @Test
    fun `收起态默认左图标右文本`() {
        val area = islandCollapsedArea(spec(IslandCard.DEFAULT), logo)
        assertEquals(
            logo,
            area.getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"),
        )
        val right = area.getJSONObject("imageTextInfoRight")
        assertEquals(3, right.getInt("type"))
        assertEquals("胶囊摘要", right.getJSONObject("textInfo").getString("title"))
    }

    @Test
    fun `baseInfo 额外文本在非空时写入并转义`() {
        val withExtras = spec(IslandCard.DEFAULT).copy(
            cardSubTitle = "副标题",
            cardExtraTitle = "补充 <x>",
            cardSpecialTitle = "特殊",
        )
        val base = islandCardJson(withExtras, null, logo).getJSONObject("baseInfo")
        assertEquals("副标题", base.getString("subTitle"))
        assertEquals("补充 &lt;x&gt;", base.getString("extraTitle"))
        assertEquals("特殊", base.getString("specialTitle"))
    }

    @Test
    fun `大岛进度文本组件使用 progressTextInfo 而非顶层进度条`() {
        val bigArea = spec(IslandCard.DEFAULT).copy(
            progressPercent = 40,
            progress = IslandProgressStyle(
                mode = IslandProgressMode.FOLLOW,
                placement = IslandProgressPlacement.BIG_AREA,
                reachColor = 0xFF112233.toInt(),
                frontTitleTemplate = "约 12 分",
                textTitleTemplate = "{percent}%",
                contentTemplate = "3/8 站",
            ).let {
                it.copy(
                    frontTitleTemplate = "约 12 分",
                    textTitleTemplate = "40%",
                    contentTemplate = "3/8 站",
                )
            },
        )
        assertNull(islandProgressJson(bigArea, null))
        val text = islandProgressTextInfoJson(bigArea, "#FF00AA")!!
        val progress = text.getJSONObject("progressInfo")
        assertEquals(40, progress.getInt("progress"))
        assertEquals("#FF112233", progress.getString("colorReach"))
        assertEquals(IslandPublisher.DEFAULT_PROGRESS_UNREACH_COLOR, progress.getString("colorUnReach"))
        val info = text.getJSONObject("textInfo")
        assertEquals("40%", info.getString("title"))
        assertEquals("约 12 分", info.getString("frontTitle"))
        assertEquals("3/8 站", info.getString("content"))
    }
}
