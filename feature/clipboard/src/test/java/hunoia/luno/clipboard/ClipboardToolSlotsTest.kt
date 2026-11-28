package hunoia.luno.clipboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import hunoia.luno.ui.component.overlay.EdgeBarDragState
import hunoia.luno.ui.component.overlay.EdgeBarSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardToolSlotsTest {

    private fun slot(id: String) = EdgeBarSlot(Icons.Default.Add, id, id)

    @Test
    fun `five or fewer stays flat`() {
        val all = (1..5).map { slot("s$it") }
        val (visible, overflow) = splitClipboardSlots(all, slot("more"))
        assertEquals(all, visible)
        assertTrue(overflow.isEmpty())
    }

    @Test
    fun `more than five keeps four plus more and moves the rest to overflow`() {
        val all = (1..7).map { slot("s$it") }
        val (visible, overflow) = splitClipboardSlots(all, slot("more"))
        assertEquals(EdgeBarDragState.MaxSlots, visible.size)
        assertEquals(listOf("s1", "s2", "s3", "s4", "more"), visible.map { it.id })
        assertEquals(listOf("s5", "s6", "s7"), overflow.map { it.id })
    }
}
