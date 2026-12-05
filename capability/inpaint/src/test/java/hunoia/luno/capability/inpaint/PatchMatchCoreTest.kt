package hunoia.luno.capability.inpaint

import kotlin.coroutines.cancellation.CancellationException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * [PatchMatchCore] 的纯 JVM 用例：合成图上的洞必须被周围内容合理补齐。
 *
 * 断言都留了容差（人眼可接受的色彩误差），只锁「填充方向正确 + 不引入亮斑 / 噪点」，
 * 不锁逐像素值（算法参数调整不应让用例失效）。
 */
class PatchMatchCoreTest {

    private fun argb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun channel(c: Int, shift: Int): Int = (c ushr shift) and 0xFF

    private fun assertColorNear(expected: Int, actual: Int, tolerance: Int = 10, label: String = "") {
        val dr = channel(expected, 16) - channel(actual, 16)
        val dg = channel(expected, 8) - channel(actual, 8)
        val db = channel(expected, 0) - channel(actual, 0)
        val ok = dr in -tolerance..tolerance && dg in -tolerance..tolerance && db in -tolerance..tolerance
        if (!ok) {
            throw AssertionError(
                "$label 颜色偏差过大: expected=${channel(expected,16)},${channel(expected,8)},${channel(expected,0)}" +
                    " actual=${channel(actual,16)},${channel(actual,8)},${channel(actual,0)}",
            )
        }
    }

    /** 平底 + 横向细线（插值路径）。 */
    @Test
    fun fillsHorizontalThinLineOnFlatBackground() {
        val w = 64
        val h = 64
        val bg = argb(51, 102, 153)
        val pixels = IntArray(w * h) { bg }
        val hole = BooleanArray(w * h)
        for (x in 8 until 56) {
            val i = 32 * w + x
            hole[i] = true
            pixels[i] = argb(200, 30, 30)
        }

        val out = PatchMatchCore.inpaint(pixels, w, h, hole)
        assertNotNull(out)
        for (x in 8 until 56) {
            assertColorNear(bg, out!![32 * w + x], label = "line@$x")
        }
        // 已知像素不被改写。
        assertEquals(bg, out!![0])
        assertEquals(bg, out!![32 * w + 60])
    }

    /** 平底 + 纵向细线（插值路径）。 */
    @Test
    fun fillsVerticalThinLineOnFlatBackground() {
        val w = 64
        val h = 64
        val bg = argb(80, 120, 160)
        val pixels = IntArray(w * h) { bg }
        val hole = BooleanArray(w * h)
        for (y in 8 until 56) {
            val i = y * w + 30
            hole[i] = true
            pixels[i] = argb(10, 220, 10)
        }

        val out = PatchMatchCore.inpaint(pixels, w, h, hole)
        assertNotNull(out)
        for (y in 8 until 56) {
            assertColorNear(bg, out!![y * w + 30], label = "col@$y")
        }
    }

    /** 小方块洞（插值路径）。 */
    @Test
    fun fillsSmallBlobOnFlatBackground() {
        val w = 96
        val h = 96
        val bg = argb(140, 160, 180)
        val pixels = IntArray(w * h) { bg }
        val hole = BooleanArray(w * h)
        for (y in 40 until 56) {
            for (x in 40 until 56) {
                val i = y * w + x
                hole[i] = true
                pixels[i] = argb(255, 0, 255)
            }
        }

        val out = PatchMatchCore.inpaint(pixels, w, h, hole)
        assertNotNull(out)
        for (y in 40 until 56) {
            for (x in 40 until 56) {
                assertColorNear(bg, out!![y * w + x], label = "blob@$x,$y")
            }
        }
    }

    /** 大洞（> 小洞阈值且不细）必须走 PatchMatch 路径，且平底能还原。 */
    @Test
    fun fillsLargeBlobOnFlatBackground() {
        val w = 160
        val h = 160
        val bg = argb(200, 90, 60)
        val pixels = IntArray(w * h) { bg }
        val hole = BooleanArray(w * h)
        for (y in 40 until 120) {
            for (x in 40 until 120) {
                val i = y * w + x
                hole[i] = true
                pixels[i] = argb(0, 0, 0)
            }
        }
        val holeCount = hole.count { it }
        assertEquals(true, holeCount > PatchMatchCore.FAST_HOLE_LIMIT)

        val out = PatchMatchCore.inpaint(pixels, w, h, hole)
        assertNotNull(out)
        // 洞内抽样：中心 + 四角内侧。平底图的合成结果应与背景一致。
        val probes = listOf(80 to 80, 45 to 45, 115 to 45, 45 to 115, 115 to 115)
        for ((x, y) in probes) {
            assertColorNear(bg, out!![y * w + x], tolerance = 14, label = "large@$x,$y")
        }
    }

    /** 梯度底 + 纵向细线：插值应延续两侧梯度，而不是引入突兀色块。 */
    @Test
    fun fillsLineAcrossGradient() {
        val w = 64
        val h = 64
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            argb((x * 4).coerceAtMost(255), 100, 120)
        }
        val hole = BooleanArray(w * h)
        for (y in 4 until 60) {
            val i = y * w + 40
            hole[i] = true
            pixels[i] = argb(255, 255, 255)
        }

        val out = PatchMatchCore.inpaint(pixels, w, h, hole)
        assertNotNull(out)
        for (y in 4 until 60) {
            val expected = argb(((39 * 4 + 41 * 4) / 2), 100, 120)
            assertColorNear(expected, out!![y * w + 40], tolerance = 8, label = "grad@$y")
        }
    }

    /** 同一输入 + 同一 seed 必须逐像素一致（测试可复现 / 导出可复现）。 */
    @Test
    fun isDeterministicForSameSeed() {
        val w = 96
        val h = 96
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            argb((x * 3 + y * 5) and 0xFF, (x * 7) and 0xFF, (y * 11) and 0xFF)
        }
        val hole = BooleanArray(w * h)
        for (y in 30 until 70) {
            for (x in 30 until 70) {
                hole[y * w + x] = true
            }
        }

        val a = PatchMatchCore.inpaint(pixels, w, h, hole, seed = 42L)
        val b = PatchMatchCore.inpaint(pixels.copyOf(), w, h, hole, seed = 42L)
        assertNotNull(a)
        assertNotNull(b)
        assertArrayEquals(a, b)
    }

    /** 无洞 / 全洞 / 非法尺寸：不可填充，返回 null。 */
    @Test
    fun returnsNullWhenNothingToFill() {
        val w = 8
        val h = 8
        val pixels = IntArray(w * h) { argb(1, 2, 3) }
        assertNull(PatchMatchCore.inpaint(pixels, w, h, BooleanArray(w * h)))
        assertNull(PatchMatchCore.inpaint(pixels, w, h, BooleanArray(w * h) { true }))
        assertNull(PatchMatchCore.inpaint(pixels, 0, h, BooleanArray(0)))
        assertNull(PatchMatchCore.inpaint(pixels, w, h, BooleanArray(3)))
    }

    /** 取消检查点必须把异常原样抛出（协程取消的传播路径）。 */
    @Test
    fun propagatesCancellation() {
        val w = 64
        val h = 64
        val pixels = IntArray(w * h) { argb(100, 100, 100) }
        val hole = BooleanArray(w * h)
        for (y in 20 until 44) {
            for (x in 20 until 44) {
                hole[y * w + x] = true
            }
        }
        assertThrows(CancellationException::class.java) {
            PatchMatchCore.inpaint(pixels, w, h, hole) { throw CancellationException("cancel") }
        }
    }
}
