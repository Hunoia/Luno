package hunoia.luno.annotate.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 消除功能（REMOVE 模式）的模型用例：
 * 次级模式复位、克隆源点生命周期、两类新元素的撤销 / 命中 / 变换语义。
 */
class RemoveOpsTest {

    private fun state() = AnnotateState.of(imageWidth = 1000, imageHeight = 2000)

    /** JVM 单测拿不到真实 Bitmap：Unsafe 分配不跑构造器的壳（同 AnnotateOpsFeatureTest）。 */
    private fun fakeBitmap(): android.graphics.Bitmap {
        val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as sun.misc.Unsafe
        return unsafe.allocateInstance(android.graphics.Bitmap::class.java) as android.graphics.Bitmap
    }

    @Test
    fun `switching tool resets remove sub-mode and clone source`() {
        var s = state()
        s = AnnotateOps.selectTool(s, ToolKind.BACKGROUND_ERASER)
        s = AnnotateOps.setBackgroundMode(s, BackgroundEraseMode.REMOVE)
        s = AnnotateOps.setRemoveMode(s, RemoveMode.CLONE)
        s = AnnotateOps.setCloneSource(s, Pt(10f, 20f))
        assertEquals(RemoveMode.CLONE, s.removeMode)
        assertEquals(Pt(10f, 20f), s.cloneSource)

        // 重选同一工具 = 复位次级模式（与擦除 / 魔法模式同语义）。
        s = AnnotateOps.selectTool(s, ToolKind.BACKGROUND_ERASER)
        assertEquals(BackgroundEraseMode.ERASE, s.bgEraseMode)
        assertEquals(RemoveMode.OBJECT, s.removeMode)
        assertNull(s.cloneSource)
    }

    @Test
    fun `leaving remove mode drops clone source`() {
        var s = state()
        s = AnnotateOps.setBackgroundMode(s, BackgroundEraseMode.REMOVE)
        s = AnnotateOps.setRemoveMode(s, RemoveMode.CLONE)
        s = AnnotateOps.setCloneSource(s, Pt(30f, 40f))
        s = AnnotateOps.setBackgroundMode(s, BackgroundEraseMode.MAGIC)
        assertNull(s.cloneSource)
        // 回到 REMOVE 不会带回旧源点。
        s = AnnotateOps.setBackgroundMode(s, BackgroundEraseMode.REMOVE)
        assertNull(s.cloneSource)
    }

    @Test
    fun `switching remove sub-mode clears clone source`() {
        var s = state()
        s = AnnotateOps.setRemoveMode(s, RemoveMode.CLONE)
        s = AnnotateOps.setCloneSource(s, Pt(1f, 2f))
        s = AnnotateOps.setRemoveMode(s, RemoveMode.OBJECT)
        assertNull(s.cloneSource)
    }

    @Test
    fun `clone source changes are not undoable content`() {
        var s = state()
        s = AnnotateOps.setCloneSource(s, Pt(5f, 6f))
        assertTrue(s.undoStack.isEmpty())
        assertTrue(s.elements.isEmpty())
    }

    @Test
    fun `inpaint patch element participates in undo and bounds`() {
        val patch = fakeBitmap()
        var s = state()
        s = AnnotateOps.addElement(
            s,
            InpaintPatchElement(id = 1, rect = PxRect(10f, 20f, 110f, 70f), patch = patch),
        )
        assertEquals(1, s.elements.size)
        assertEquals(PxRect(10f, 20f, 110f, 70f), s.elements[0].bounds())
        // 矩形擦不动补丁（同文字 / 马赛克语义，走选中删除）。
        assertFalse(s.elements[0].erasedBy(PxRect(0f, 0f, 1000f, 2000f)))

        s = AnnotateOps.undo(s)
        assertTrue(s.elements.isEmpty())
    }

    @Test
    fun `clone stamp element bounds translated and erased semantics`() {
        var s = state()
        val clone = CloneStampElement(
            id = 1,
            points = listOf(Pt(100f, 100f), Pt(140f, 100f)),
            width = 20f,
            sourceOffset = Pt(-30f, -40f),
        )
        s = AnnotateOps.addElement(s, clone)
        val bounds = s.elements[0].bounds()
        // 轨迹包围盒各向外扩半个笔宽。
        assertEquals(90f, bounds.left, 0.01f)
        assertEquals(90f, bounds.top, 0.01f)
        assertEquals(150f, bounds.right, 0.01f)
        assertEquals(110f, bounds.bottom, 0.01f)
        assertFalse(s.elements[0].erasedBy(PxRect(0f, 0f, 1000f, 2000f)))

        val moved = s.elements[0].translated(5f, 7f) as CloneStampElement
        assertEquals(Pt(105f, 107f), moved.points[0])
        assertEquals(Pt(-30f, -40f), moved.sourceOffset)
    }

    @Test
    fun `elements scale with image for full resolution export`() {
        var s = state()
        s = AnnotateOps.addElement(
            s,
            InpaintPatchElement(
                id = 1,
                rect = PxRect(100f, 200f, 300f, 400f),
                patch = fakeBitmap(),
            ),
        )
        s = AnnotateOps.addElement(
            s,
            CloneStampElement(
                id = 2,
                points = listOf(Pt(100f, 100f)),
                width = 20f,
                sourceOffset = Pt(-10f, -10f),
            ),
        )
        val scaled = AnnotateOps.scaleImage(s, 2000, 4000)
        val patchEl = scaled.elements[0] as InpaintPatchElement
        assertEquals(200f, patchEl.rect.left, 0.01f)
        assertEquals(800f, patchEl.rect.bottom, 0.01f)
        val cloneEl = scaled.elements[1] as CloneStampElement
        assertEquals(Pt(200f, 200f), cloneEl.points[0])
        assertEquals(40f, cloneEl.width, 0.01f)
    }
}
