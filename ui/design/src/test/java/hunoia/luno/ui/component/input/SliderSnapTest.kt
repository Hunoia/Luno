package hunoia.luno.ui.component.input

import org.junit.Assert.assertEquals
import org.junit.Test

/** 滑杆拖动映射的取值归一：无档位只夹取，有档位按等分间隔吸附到最近档。 */
class SliderSnapTest {
    @Test
    fun `no steps clamps to range`() {
        assertEquals(0f, snapToRange(-1f, 0f..1f, 0), 0f)
        assertEquals(1f, snapToRange(2f, 0f..1f, 0), 0f)
        assertEquals(0.4f, snapToRange(0.4f, 0f..1f, 0), 0f)
    }

    @Test
    fun `steps snap to nearest interval`() {
        // steps = 3 → 4 段，间隔 0.25。
        assertEquals(0.25f, snapToRange(0.37f, 0f..1f, 3), 0.0001f)
        assertEquals(0.5f, snapToRange(0.4f, 0f..1f, 3), 0.0001f)
        assertEquals(0.75f, snapToRange(0.7f, 0f..1f, 3), 0.0001f)
    }

    @Test
    fun `steps clamp out of range input`() {
        assertEquals(0f, snapToRange(-5f, 0f..1f, 3), 0f)
        assertEquals(1f, snapToRange(5f, 0f..1f, 3), 0f)
    }

    @Test
    fun `offset range snaps around its start`() {
        assertEquals(10f, snapToRange(12f, 10f..20f, 1), 0.0001f)
        assertEquals(15f, snapToRange(13f, 10f..20f, 1), 0.0001f)
    }

    @Test
    fun `zero span returns start`() {
        assertEquals(5f, snapToRange(8f, 5f..5f, 3), 0f)
        assertEquals(5f, snapToRange(8f, 5f..5f, 0), 0f)
    }
}
