package hunoia.luno.records.habit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import hunoia.luno.config.model.records.HabitDayState
import org.junit.Assert.assertEquals
import org.junit.Test

/** 视觉语义 → 实际颜色的回归：角色、alpha 与「无角色即透明」在部件 / 编辑页必须一致。 */
class HabitDayVisualColorTest {

    private val palette = HabitDayPalette(
        primary = Color(0xFF112233),
        neutral = Color(0xFF445566),
        error = Color(0xFFCC0000),
    )

    private fun assertColor(expected: Color, actual: Color) {
        assertEquals(expected.toArgb(), actual.toArgb())
    }

    @Test
    fun `checked day is opaque primary with a white check`() {
        val visual = HabitDayState.CHECKED.visual()
        assertColor(Color(0xFF112233), visual.fillColor(palette))
        assertColor(Color(0xFF112233), visual.borderColor(palette))
        assertColor(Color.White, visual.markTint(palette))
    }

    @Test
    fun `due day has no fill and keeps an opaque primary ring`() {
        val visual = HabitDayState.DUE.visual()
        assertColor(Color.Transparent, visual.fillColor(palette))
        assertColor(Color(0xFF112233), visual.borderColor(palette))
        assertColor(Color.Transparent, visual.markTint(palette))
    }

    @Test
    fun `skipped day is translucent primary with an opaque minus`() {
        val visual = HabitDayState.SKIPPED.visual()
        assertEquals(0.3f, visual.fillColor(palette).alpha, 0.01f)
        assertEquals(0x112233, visual.fillColor(palette).toArgb() and 0xFFFFFF)
        // 横杠压在半透明底上，必须是不透明主色才看得清。
        assertColor(Color(0xFF112233), visual.markTint(palette))
    }

    @Test
    fun `overdue day is faint neutral with a translucent error border`() {
        val visual = HabitDayState.OVERDUE.visual()
        assertEquals(0.12f, visual.fillColor(palette).alpha, 0.01f)
        assertEquals(0x445566, visual.fillColor(palette).toArgb() and 0xFFFFFF)
        assertEquals(0.7f, visual.borderColor(palette).alpha, 0.01f)
        assertEquals(0xCC0000, visual.borderColor(palette).toArgb() and 0xFFFFFF)
        assertColor(Color.Transparent, visual.markTint(palette))
    }

    @Test
    fun `inactive day is faint neutral with a faint neutral border and no mark`() {
        val visual = HabitDayState.INACTIVE.visual()
        assertEquals(0.12f, visual.fillColor(palette).alpha, 0.01f)
        assertEquals(0x445566, visual.fillColor(palette).toArgb() and 0xFFFFFF)
        assertEquals(0.15f, visual.borderColor(palette).alpha, 0.01f)
        assertEquals(0x445566, visual.borderColor(palette).toArgb() and 0xFFFFFF)
        assertColor(Color.Transparent, visual.markTint(palette))
    }

    @Test
    fun `only the due state has no fill and only it has a fully opaque border`() {
        val withoutFill = HabitDayState.entries.filter { it.visual().fillColor(palette) == Color.Transparent }
        val opaqueBorder = HabitDayState.entries.filter { it.visual().borderColor(palette).alpha == 1f }
        assertEquals(listOf(HabitDayState.DUE), withoutFill)
        // 已打 = 实心主色、待打 = 空心主色：只有这两个状态的全强度描边。
        assertEquals(listOf(HabitDayState.CHECKED, HabitDayState.DUE), opaqueBorder)
    }

    @Test
    fun `colors come from the palette not from hard-coded values`() {
        val other = HabitDayPalette(primary = Color(0xFF998877), neutral = Color(0xFF666666), error = Color(0xFF00FF00))
        assertEquals(0x998877, HabitDayState.CHECKED.visual().fillColor(other).toArgb() and 0xFFFFFF)
        assertEquals(0x00FF00, HabitDayState.OVERDUE.visual().borderColor(other).toArgb() and 0xFFFFFF)
        assertEquals(0x666666, HabitDayState.INACTIVE.visual().fillColor(other).toArgb() and 0xFFFFFF)
    }
}
