package hunoia.luno.gridpanel.internal

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPanelModelTest {

    private fun action(
        action: String,
        name: String,
        iconId: Int = 1,
        car: Boolean = false,
    ) = MediaAction(action = action, name = name, iconId = iconId, carPriority = car)

    /** 真机 dump（网易云 9.6.13）。 */
    private val netease = listOf(
        action("com.netease.cloudmusic.STAR", "like", 1),
        action("com.netease.cloudmusic.LYRIC_ACTION_FROM_NOTI_BUTTON", "lyric", 2),
        action("ucar.media.action.COLLECT", "收藏", 3, car = true),
        action("ucar.media.action.PLAY_MODE", "播放模式", 4, car = true),
        action("ucar.media.action.PLAY_SPEED", "播放倍速", 5, car = true),
    )

    /** 真机 dump（NeriPlayer）。 */
    private val neriPlayer = listOf(
        action("moe.ouom.neriplayer.action.TOGGLE_FAVORITE", "收藏", 1),
        action("moe.ouom.neriplayer.action.TOGGLE_FLOATING_LYRICS", "开启悬浮歌词", 2),
        action("moe.ouom.neriplayer.action.TOGGLE_SHUFFLE", "切换随机播放", 3),
        action("moe.ouom.neriplayer.action.TOGGLE_REPEAT", "切换循环模式", 4),
    )

    @Test
    fun `netease keeps like and lyric and drops car actions`() {
        val picked = panelActions(netease)
        assertEquals(
            listOf("com.netease.cloudmusic.STAR", "com.netease.cloudmusic.LYRIC_ACTION_FROM_NOTI_BUTTON"),
            picked.map { it.action },
        )
    }

    @Test
    fun `neriplayer keeps favorite and floating lyrics in app order`() {
        val picked = panelActions(neriPlayer)
        assertEquals(
            listOf(
                "moe.ouom.neriplayer.action.TOGGLE_FAVORITE",
                "moe.ouom.neriplayer.action.TOGGLE_FLOATING_LYRICS",
            ),
            picked.map { it.action },
        )
    }

    @Test
    fun `car only actions yield nothing`() {
        val onlyCar = netease.filter { it.carPriority }
        assertTrue(panelActions(onlyCar).isEmpty())
    }

    @Test
    fun `transport duplicates do not take an action slot`() {
        val actions = listOf(
            action("p.action.NEXT", "next", 1),
            action("p.action.TOGGLE", "toggle", 2),
            action("p.action.FAVORITE", "favorite", 3),
            action("p.action.LYRIC", "lyric", 4),
        )
        assertEquals(listOf("p.action.FAVORITE", "p.action.LYRIC"), panelActions(actions).map { it.action })
    }

    @Test
    fun `single action is kept`() {
        val actions = listOf(action("p.action.FAVORITE", "收藏", 1))
        assertEquals(1, panelActions(actions).size)
    }

    @Test
    fun `action kinds cover the panel labels`() {
        assertEquals(MediaActionKind.Favorite, mediaActionKind(action("com.netease.cloudmusic.STAR", "like")))
        assertEquals(MediaActionKind.Favorite, mediaActionKind(action("x.TOGGLE_FAVORITE", "收藏")))
        assertEquals(MediaActionKind.Lyrics, mediaActionKind(action("x.LYRIC", "lyric")))
        assertEquals(MediaActionKind.Lyrics, mediaActionKind(action("x.TOGGLE_FLOATING_LYRICS", "开启悬浮歌词")))
        assertEquals(MediaActionKind.Shuffle, mediaActionKind(action("x.SHUFFLE", "shuffle")))
        assertEquals(MediaActionKind.Repeat, mediaActionKind(action("x.CYCLE", "切换循环模式")))
        assertEquals(MediaActionKind.Other, mediaActionKind(action("x.SOMETHING", "something")))
    }

    @Test
    fun `metrics fit the 4x2 panel`() {
        val m = mediaPanelMetrics(width = 205.dp, height = 92.dp, keyCount = 5)
        // 键受高度约束：92 * 0.40 = 36.8，小于槽宽 41 与上限 40。
        assertEquals(36.8f, m.keySize.value, 0.01f)
        assertEquals(49.2f, m.artSize.value, 0.01f)
        assertEquals(2, m.titleLines)
        assertTrue(m.artistFits)
        assertFalse(m.compact)
    }

    @Test
    fun `metrics shrink to the 2x2 tile`() {
        val m = mediaPanelMetrics(width = 90.dp, height = 90.dp, keyCount = 5)
        // 槽宽 18 是这里最紧的约束。
        assertEquals(18f, m.keySize.value, 0.01f)
        assertTrue(m.artSize.value > 0f)
        assertTrue(m.compact)
    }

    @Test
    fun `metrics never let keys exceed the available slot`() {
        listOf(2, 3, 4, 5).forEach { count ->
            val m = mediaPanelMetrics(width = 120.dp, height = 60.dp, keyCount = count)
            assertTrue(m.keySize.value <= 120f / count + 0.01f)
            assertTrue(m.keySize.value > 0f)
            assertTrue(m.artSize.value > 0f)
        }
    }
}
