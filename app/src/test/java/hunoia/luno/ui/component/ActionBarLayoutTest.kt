package hunoia.luno.ui.component

import androidx.compose.ui.unit.dp
import hunoia.luno.ui.theme.ActionBarHeight
import hunoia.luno.ui.theme.ActionBarItemGap
import hunoia.luno.ui.theme.ActionBarItemSize
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockTabHeight
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 动作底栏几何（ui-guidelines §4.2「动作底栏」）：与主页三球停靠栏同高同档，
 * 单动作时胶囊 60×60 与导航球同款；只引用纯尺寸 token，不触发 `Dimension.kt` 类初始化。
 */
class ActionBarLayoutTest {
    private val innerPadding = 4.dp

    private fun capsuleWidth(itemCount: Int) = FloatingBarLayout.actionBarCapsuleWidth(
        itemSize = ActionBarItemSize,
        itemCount = itemCount,
        gap = ActionBarItemGap,
        innerPadding = innerPadding,
    )

    @Test
    fun `与主页停靠栏同高同档`() {
        assertEquals(DockCapsuleHeight, ActionBarHeight)
        assertEquals(DockTabHeight, ActionBarItemSize)
        assertEquals(60.dp, ActionBarHeight)
        assertEquals(52.dp, ActionBarItemSize)
        assertEquals(6.dp, ActionBarItemGap)
    }

    @Test
    fun `单动作胶囊 60x60 正方形`() {
        assertEquals(60.dp, capsuleWidth(1))
        assertEquals(ActionBarHeight, capsuleWidth(1))
    }

    @Test
    fun `两三个动作按槽位加 6dp 间距收窄`() {
        assertEquals(118.dp, capsuleWidth(2))
        assertEquals(176.dp, capsuleWidth(3))
    }

    @Test
    fun `320dp 屏三个动作不溢出`() {
        // 可用宽 = 320 − 2×PageGutter 16（DockGutter 同值），三个动作 176dp 远放得下。
        assertEquals(288.dp, (320.dp - 16.dp * 2))
        assert(capsuleWidth(3) <= 320.dp - 16.dp * 2)
    }

    @Test
    fun `零动作只剩内边距`() {
        assertEquals(innerPadding * 2, capsuleWidth(0))
    }
}
