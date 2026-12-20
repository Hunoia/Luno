package hunoia.luno.ui.component.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** 弹层嵌套守卫（ui-guidelines §3.2-5 / §4.4）：同一时刻只允许一个模态弹层。 */
class ModalNestingTest {
    @Test
    fun `页面层进入首个弹层后深度为 1`() {
        assertEquals(1, enterModalLayer(0))
    }

    @Test
    fun `弹层内再进入弹层直接失败`() {
        assertThrows(IllegalStateException::class.java) { enterModalLayer(1) }
    }
}
