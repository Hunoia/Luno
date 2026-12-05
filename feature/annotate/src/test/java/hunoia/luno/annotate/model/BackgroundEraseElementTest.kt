package hunoia.luno.annotate.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 背景擦除：几何变换、撤销语义、透明判定。 */
class BackgroundEraseElementTest {

    private fun erase(id: Long = 1, vararg points: Pt, width: Float = 40f, restore: Boolean = false) =
        BackgroundEraseElement(id = id, points = points.toList(), width = width, restore = restore)

    @Test
    fun `bounds follow points plus brush radius`() {
        val bounds = erase(1, Pt(10f, 20f), Pt(110f, 120f)).bounds()
        assertEquals(-10f, bounds.left, 0.01f)
        assertEquals(0f, bounds.top, 0.01f)
        assertEquals(130f, bounds.right, 0.01f)
        assertEquals(140f, bounds.bottom, 0.01f)
    }

    @Test
    fun `transforms with image scale keeping width proportional`() {
        val scaled = erase(1, Pt(0f, 0f), Pt(100f, 0f), width = 40f)
            .transformed(PxRect.full(1000, 1000), PxRect.full(2000, 2000)) as BackgroundEraseElement
        assertEquals(80f, scaled.width, 0.01f)
        assertEquals(Pt(200f, 0f), scaled.points.last())
    }

    @Test
    fun `translate moves points`() {
        val moved = erase(1, Pt(0f, 0f), Pt(50f, 50f)).translated(5f, 7f) as BackgroundEraseElement
        assertEquals(Pt(5f, 7f), moved.points.first())
        assertEquals(Pt(55f, 57f), moved.points.last())
    }

    @Test
    fun `withElementId keeps geometry`() {
        val copy = erase(1, Pt(1f, 2f)).withElementId(9L) as BackgroundEraseElement
        assertEquals(9L, copy.id)
        assertEquals(listOf(Pt(1f, 2f)), copy.points)
    }

    @Test
    fun `sanitize clamps width`() {
        assertEquals(2f, erase(width = 0f).sanitized().width, 0.01f)
        assertEquals(256f, erase(width = 9999f).sanitized().width, 0.01f)
    }

    @Test
    fun `rect eraser never removes background erase elements`() {
        assertFalse(erase(1, Pt(100f, 100f), Pt(200f, 200f)).erasedBy(PxRect.full(1000, 1000)))
    }

    @Test
    fun `background erase add is one undo step`() {
        val state = AnnotateState.of(1000, 1000)
        val added = AnnotateOps.addElement(state, erase(1, Pt(0f, 0f), Pt(50f, 0f)))
        assertEquals(1, added.elements.size)
        val undone = AnnotateOps.undo(added)
        assertTrue(undone.elements.isEmpty())
    }

    @Test
    fun `usesTransparency only for real erase not restore`() {
        val base = AnnotateState.of(1000, 1000)
        assertFalse(base.usesTransparency())

        val restored = AnnotateOps.addElement(base, erase(1, Pt(0f, 0f), restore = true))
        assertFalse(restored.usesTransparency())

        val erased = AnnotateOps.addElement(base, erase(1, Pt(0f, 0f), restore = false))
        assertTrue(erased.usesTransparency())
    }

    @Test
    fun `switching tool resets background restore mode`() {
        var s = AnnotateOps.selectTool(AnnotateState.of(1000, 1000), ToolKind.BACKGROUND_ERASER)
        s = AnnotateOps.setBackgroundMode(s, BackgroundEraseMode.RESTORE)
        assertEquals(BackgroundEraseMode.RESTORE, s.bgEraseMode)
        s = AnnotateOps.selectTool(s, ToolKind.PEN)
        assertEquals(BackgroundEraseMode.ERASE, s.bgEraseMode)
    }

    @Test
    fun `selection erase creates a rect element and is undoable`() {
        val state = AnnotateState.of(1000, 1000).copy(selection = PxRect(10f, 20f, 300f, 400f))
        val erased = AnnotateOps.eraseSelection(state, id = 7)
        assertEquals(1, erased.elements.size)
        val element = erased.elements.first() as BackgroundEraseElement
        assertEquals(PxRect(10f, 20f, 300f, 400f), element.rect)
        assertTrue(erased.usesTransparency())
        assertTrue(AnnotateOps.undo(erased).elements.isEmpty())
    }

    @Test
    fun `selection erase without selection is a no-op`() {
        val state = AnnotateState.of(1000, 1000)
        assertEquals(state, AnnotateOps.eraseSelection(state, id = 9))
    }

    @Test
    fun `magic flood fills only the connected similar region`() {
        // 3x3：左列黑、右两列白。种子在左上黑块，应只选中左列。
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        val pixels = intArrayOf(
            black, white, white,
            black, white, white,
            black, white, white,
        )
        val mask = MagicErase.floodMask(pixels, 3, 3, seedX = 0, seedY = 1, tolerance = 10)
        assertEquals(3, mask.count { it })
        assertTrue(mask[0] && mask[3] && mask[6])
        assertFalse(mask[1] || mask[2])
    }

    @Test
    fun `magic tolerance includes near colors but not distant ones`() {
        val base = 0xFF646464.toInt() // 100,100,100
        val near = 0xFF6E6E6E.toInt() // 110,110,110
        val far = 0xFFFFFFFF.toInt() // 255,255,255
        val pixels = intArrayOf(base, near, far)
        val narrow = MagicErase.floodMask(pixels, 3, 1, 0, 0, tolerance = 2)
        assertEquals(1, narrow.count { it })
        val wide = MagicErase.floodMask(pixels, 3, 1, 0, 0, tolerance = 50)
        assertTrue(wide[1]) // 距离 ~17 / 441 ≈ 3.9% 容差 → 50% 命中
        assertFalse(wide[2]) // 远色不命中
    }
}
