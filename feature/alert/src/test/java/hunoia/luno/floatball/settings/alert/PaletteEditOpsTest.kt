package hunoia.luno.floatball.settings.alert

import org.junit.Assert.assertEquals
import org.junit.Test

/** 颜色移动 / 锁定下标跟随 / 缩容跳过锁定色。 */
class PaletteEditOpsTest {

    private val colors = listOf(1, 2, 3, 4, 5, 6, 7)

    @Test
    fun `move keeps order and ignores out of range`() {
        assertEquals(listOf(2, 3, 1, 4, 5, 6, 7), movePaletteColor(colors, 0, 2))
        assertEquals(colors, movePaletteColor(colors, -1, 2))
        assertEquals(colors, movePaletteColor(colors, 2, 99))
    }

    @Test
    fun `locks follow the moved color`() {
        // 0 → 2：被拖的锁跟着到 2，原本在 2 的锁被挤到 1。
        assertEquals(setOf(1, 2), remapLockedColors(setOf(0, 2), 0, 2))
        assertEquals(setOf(1, 2), remapLockedColors(setOf(0, 1), 2, 0))
    }

    @Test
    fun `shrink drops trailing unlocked colors`() {
        val result = shrinkPaletteColors(colors, locked = emptySet(), target = 5)
        assertEquals(listOf(1, 2, 3, 4, 5), result.colors)
        assertEquals(emptySet<Int>(), result.locked)
    }

    @Test
    fun `shrink skips locked trailing colors`() {
        val result = shrinkPaletteColors(colors, locked = setOf(5, 6), target = 4)
        // 从末尾找未锁定：删 5、4、3，锁定色 6、7 保留，最后剩 1,2,6,7。
        assertEquals(listOf(1, 2, 6, 7), result.colors)
        assertEquals(setOf(2, 3), result.locked)
    }

    @Test
    fun `shrink clamps when all colors are locked`() {
        val result = shrinkPaletteColors(colors, locked = colors.indices.toSet(), target = 2)
        assertEquals(colors, result.colors)
    }

    @Test
    fun `grow fills new slots with generated colors`() {
        val grown = growPaletteColors(listOf(0xFFFF0000.toInt()), emptySet(), 4)
        assertEquals(4, grown.size)
        assertEquals(0xFFFF0000.toInt(), grown.first())
    }

    @Test
    fun `grow does nothing when everything is locked`() {
        assertEquals(colors, growPaletteColors(colors, colors.indices.toSet(), 10))
    }
}
