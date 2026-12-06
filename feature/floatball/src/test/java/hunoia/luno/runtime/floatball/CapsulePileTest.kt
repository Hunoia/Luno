package hunoia.luno.runtime.floatball

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [pilePeekLayerCount]：收起球「气泡堆叠」层数。
 *
 * 关键回归：层数按**条目数**算，分组把同应用多条折叠成一行后仍要提示队列深度。
 */
class CapsulePileTest {

    @Test
    fun `disabled draws nothing`() {
        assertEquals(0, pilePeekLayerCount(5, enabled = false))
    }

    @Test
    fun `single item draws nothing`() {
        assertEquals(0, pilePeekLayerCount(1, enabled = true))
        assertEquals(0, pilePeekLayerCount(0, enabled = true))
    }

    @Test
    fun `two items draw one layer`() {
        assertEquals(1, pilePeekLayerCount(2, enabled = true))
    }

    @Test
    fun `three or more cap at max layers`() {
        assertEquals(PilePeekMaxLayers, pilePeekLayerCount(3, enabled = true))
        assertEquals(PilePeekMaxLayers, pilePeekLayerCount(9, enabled = true))
    }
}
