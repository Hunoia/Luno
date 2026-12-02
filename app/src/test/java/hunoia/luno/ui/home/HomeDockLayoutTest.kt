package hunoia.luno.ui.home

import androidx.compose.ui.unit.dp
import hunoia.luno.ui.component.HomeDockLayout
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 三球停靠栏几何（ui-guidelines §4.2）：
 * 一行三槽 = 一个展开胶囊 + 两颗 60dp 球 + 两个 6dp 间隙；0 / 1 tab 的槽位也是 60dp 球，
 * 所以只有 2–3 tab 的组参与 tab 等分。
 * tab 宽按 `(dockWidth - 140) / 3` 压缩，351.6dp 屏约 59.9dp，404dp 起用满 76dp，宽屏整组限宽 600dp。
 */
class HomeDockLayoutTest {
    private val tabCount = 3
    private val maxTabWidth = 76.dp
    private val innerPadding = 4.dp
    private val ballSize = 60.dp
    private val gap = 6.dp

    private fun dockWidthFor(screenWidth: Float) = HomeDockLayout.dockWidth(screenWidth.dp - 32.dp)

    private fun tabWidthFor(screenWidth: Float) = HomeDockLayout.tabWidth(
        dockWidth = dockWidthFor(screenWidth),
        tabCount = tabCount,
        maxTabWidth = maxTabWidth,
        innerPadding = innerPadding,
    )

    @Test
    fun `宽屏整组限宽 600dp`() {
        assertEquals(600.dp, HomeDockLayout.dockWidth(600.dp))
        assertEquals(600.dp, HomeDockLayout.dockWidth(1024.dp))
        assertEquals(288.dp, HomeDockLayout.dockWidth(288.dp))
    }

    @Test
    fun `320dp 屏 tab 约 49_3dp 且整组占满`() {
        val dockWidth = dockWidthFor(320f)
        val tabWidth = tabWidthFor(320f)
        val capsuleWidth = HomeDockLayout.capsuleWidth(tabWidth, tabCount, innerPadding)

        assertEquals(288f, dockWidth.value, 0.01f)
        assertEquals(49.33f, tabWidth.value, 0.02f)
        assertEquals(156f, capsuleWidth.value, 0.02f)
        // 156 胶囊 + 2×(6 间隙 + 60 球) = 288，左右各 16dp 边距正好 320。
        assertEquals(dockWidth.value, HomeDockLayout.rowWidth(capsuleWidth).value, 0.02f)
        assertEquals((gap + ballSize) * 2, HomeDockLayout.rowWidth(capsuleWidth) - capsuleWidth)
    }

    @Test
    fun `本机 351_6dp tab 压到约 59_9dp`() {
        val dockWidth = dockWidthFor(351.6f)
        val tabWidth = tabWidthFor(351.6f)
        val capsuleWidth = HomeDockLayout.capsuleWidth(tabWidth, tabCount, innerPadding)

        assertEquals(319.6f, dockWidth.value, 0.01f)
        assertEquals(59.87f, tabWidth.value, 0.02f)
        assertEquals(dockWidth.value, HomeDockLayout.rowWidth(capsuleWidth).value, 0.05f)
    }

    @Test
    fun `360dp 屏 tab 约 62_7dp`() {
        assertEquals(62.67f, tabWidthFor(360f).value, 0.02f)
    }

    @Test
    fun `404dp 起 tab 用满 76dp`() {
        assertEquals(76.dp, tabWidthFor(411f))
        assertEquals(76.dp, tabWidthFor(1024f))
        assertEquals(236.dp, HomeDockLayout.capsuleWidth(76.dp, tabCount, innerPadding))
    }

    @Test
    fun `功能球隐藏时 tab 多分一颗球加一个间隙`() {
        // 主页 / 设置页没有功能球：右端功能球槽归零，预留只剩左侧导航球的一颗球 + 间隙。
        // 320dp：288 − (60+6) − 8 = 214 → 71.33。
        assertEquals(
            71.33f,
            HomeDockLayout
                .tabWidth(
                    288.dp,
                    tabCount,
                    maxTabWidth,
                    innerPadding,
                    reservedWidth = 66.dp,
                ).value,
            0.02f,
        )
        // 360dp：254 / 3 = 84.67，封顶 76。
        assertEquals(
            76.dp,
            HomeDockLayout.tabWidth(
                328.dp,
                tabCount,
                maxTabWidth,
                innerPadding,
                reservedWidth = 66.dp,
            ),
        )
    }

    @Test
    fun `功能球槽收在途中的宽度按动画宽度预留`() {
        // 功能球槽位宽度在 0 与 60dp 之间动画：预留 = 66 + 6 + 动画宽度，
        // tab 宽随球体生长连续变化，而不是先跳一档。
        // 全开（预留 132）→ 62.67；动画宽度 24（预留 96）→ 74.67；槽位归零（预留 66）→ 封顶 76。
        assertEquals(
            62.67f,
            HomeDockLayout.tabWidth(328.dp, tabCount, maxTabWidth, innerPadding).value,
            0.02f,
        )
        assertEquals(
            74.67f,
            HomeDockLayout
                .tabWidth(
                    328.dp,
                    tabCount,
                    maxTabWidth,
                    innerPadding,
                    reservedWidth = 96.dp,
                ).value,
            0.02f,
        )
    }

    @Test
    fun `320dp 两 tab 胶囊仍与三球同宽`() {
        // 2 tab：288 − 132 − 8 = 148 → 74；胶囊 156；整行 156 + 66 + 66 = 288。
        val dockWidth = dockWidthFor(320f)
        val tabWidth = HomeDockLayout.tabWidth(
            dockWidth = dockWidth,
            tabCount = 2,
            maxTabWidth = maxTabWidth,
            innerPadding = innerPadding,
        )
        val capsuleWidth = HomeDockLayout.capsuleWidth(tabWidth, 2, innerPadding)

        assertEquals(74f, tabWidth.value, 0.02f)
        assertEquals(156f, capsuleWidth.value, 0.02f)
        assertEquals(dockWidth.value, HomeDockLayout.rowWidth(capsuleWidth).value, 0.02f)
    }

    @Test
    fun `更窄的屏只压到可点下限`() {
        // 低于 316dp 时保持 48dp 下限，整组向左右 16dp 边距里溢出，不裁切。
        assertEquals(48.dp, HomeDockLayout.tabWidth(160.dp, tabCount, maxTabWidth, innerPadding))
    }

    @Test
    fun `单组空时对侧球的那份预留要让出来`() {
        // 空组不画球：预留只剩「功能球间隙 + 功能球」= 66，不再含对侧那颗球。
        // 320dp：288 − 66 − 8 = 214 → 71.33；胶囊 222；222 + 6 + 60 = 288。
        val dockWidth = dockWidthFor(320f)
        val tabWidth = HomeDockLayout.tabWidth(
            dockWidth = dockWidth,
            tabCount = tabCount,
            maxTabWidth = maxTabWidth,
            innerPadding = innerPadding,
            reservedWidth = ballSize + gap,
        )
        val capsuleWidth = HomeDockLayout.capsuleWidth(tabWidth, tabCount, innerPadding)

        assertEquals(71.33f, tabWidth.value, 0.02f)
        assertEquals(222f, capsuleWidth.value, 0.02f)
        assertEquals(dockWidth, capsuleWidth + gap + ballSize)
    }

    @Test
    fun `单组且无功能球时胶囊按上限居中`() {
        // 对侧空 + 功能球隐藏：预留归零，tab 宽直接封顶，胶囊比整行窄、居中即可。
        val tabWidth = HomeDockLayout.tabWidth(
            dockWidth = 288.dp,
            tabCount = tabCount,
            maxTabWidth = maxTabWidth,
            innerPadding = innerPadding,
            reservedWidth = 0.dp,
        )
        assertEquals(76.dp, tabWidth)
        assertEquals(236.dp, HomeDockLayout.capsuleWidth(tabWidth, tabCount, innerPadding))
    }
}
