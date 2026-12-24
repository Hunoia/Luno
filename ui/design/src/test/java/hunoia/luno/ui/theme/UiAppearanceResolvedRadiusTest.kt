package hunoia.luno.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 形状角色半径解析：派生角色（MenuInner / CompactMedium）的偏移必须基于基础角色解析后的半径，
 * 不能把带偏移的值拿去基础档位集合里查表。这里只测纯函数，避免 JVM 单测加载 squircle 库类。
 */
class UiAppearanceResolvedRadiusTest {
    @Test
    fun `menu inner stays concentric when menu radius is small`() {
        val continuous = listOf(8, 12, 16)
        assertEquals(0, resolveRoleRadius(8, continuous, -8))
        assertEquals(4, resolveRoleRadius(12, continuous, -8))
        assertEquals(8, resolveRoleRadius(16, continuous, -8))

        val standard = listOf(8, 12, 16, 20, 24)
        assertEquals(4, resolveRoleRadius(12, standard, -8))
    }

    @Test
    fun `compact medium adds offset to resolved compact radius`() {
        assertEquals(12, resolveRoleRadius(8, listOf(8), 4))
        assertEquals(20, resolveRoleRadius(16, listOf(8, 12, 16), 4))
    }

    @Test
    fun `out of range base radius falls back to the largest option before offset`() {
        assertEquals(16, resolveRoleRadius(999, listOf(8, 12, 16), 0))
        assertEquals(8, resolveRoleRadius(999, listOf(8, 12, 16), -8))
        assertEquals(0, resolveRoleRadius(16, emptyList(), -8))
    }
}
