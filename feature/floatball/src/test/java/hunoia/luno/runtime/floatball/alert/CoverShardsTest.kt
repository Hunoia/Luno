package hunoia.luno.runtime.floatball.alert.host

import androidx.compose.ui.geometry.Offset
import hunoia.luno.config.model.alert.ShardFill
import hunoia.luno.config.model.alert.ShardsCover
import hunoia.luno.runtime.floatball.alert.buildShardPieces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 锁屏碎片族：单位方形网格镶嵌 + 揭示序。
 *
 * 旧实现是「从原点放射的扇形楔块 + 几条直线」，与「碎片」名不符；
 * 这里锁住真碎片多边形的口径：镶嵌完整覆盖单位方形、同种子可复现、填充序单调。
 * 锁屏只画纯黑，几何在归一化坐标里算一次，绘制期按画布尺寸缩放。
 */
class CoverShardsTest {

    private fun cover(
        fill: ShardFill = ShardFill.Center,
        count: Int = 16,
        jitter: Float = 0.3f,
    ) = ShardsCover(
        count = count,
        fill = fill,
        jitter = jitter,
    )

    @Test
    fun `mosaic pieces fully tile the unit square`() {
        val pieces = buildShardPieces(cover(count = 16), seed = 7)
        assertTrue("should produce a piece grid", pieces.size >= 12)
        // 所有碎片目标顶点都落在单位方形内（允许边界顶点正好在边线上）。
        for (piece in pieces) {
            for (vertex in piece.target) {
                assertTrue(vertex.x >= -0.0005f && vertex.x <= 1.0005f)
                assertTrue(vertex.y >= -0.0005f && vertex.y <= 1.0005f)
            }
        }
        // 四边形总面积 = 单位方形面积（网格不按 count 截断，镶嵌不缺口）。
        var area = 0f
        for (piece in pieces) {
            area += polygonArea(piece.target)
        }
        assertEquals(1f, area, 0.001f)
    }

    @Test
    fun `same seed reproduces the same mosaic`() {
        val a = buildShardPieces(cover(), seed = 42)
        val b = buildShardPieces(cover(), seed = 42)
        assertEquals(a.size, b.size)
        for (index in a.indices) {
            assertEquals(a[index].target, b[index].target)
            assertEquals(a[index].rank, b[index].rank, 0.0001f)
        }
        val c = buildShardPieces(cover(), seed = 43)
        assertTrue(
            "different seeds should break differently",
            a[0].target != c[0].target || a[3].target != c[3].target,
        )
    }

    @Test
    fun `center fill ranks pieces by distance to origin`() {
        val pieces = buildShardPieces(
            cover(fill = ShardFill.Center, jitter = 0f),
            seed = 5,
        )
        val origin = Offset(0.5f, 0.5f)
        val nearest = pieces.minBy { hypot2(it.centroid, origin) }
        val farthest = pieces.maxBy { hypot2(it.centroid, origin) }
        assertTrue("nearest piece should reveal first", nearest.rank < farthest.rank)
        assertTrue(nearest.rank >= 0f && farthest.rank <= 1f)
    }

    @Test
    fun `diagonal fill ranks pieces along the diagonal projection`() {
        val pieces = buildShardPieces(
            cover(fill = ShardFill.Diagonal, jitter = 0f),
            seed = 5,
        )
        // 对角投影最小的碎片（左上角）必须 rank 最小。
        val topLeft = pieces.minBy { it.centroid.x + it.centroid.y }
        val bottomRight = pieces.maxBy { it.centroid.x + it.centroid.y }
        assertTrue(topLeft.rank < bottomRight.rank)
    }

    @Test
    fun `zero jitter keeps target vertices on the grid`() {
        val pieces = buildShardPieces(
            cover(jitter = 0f, count = 12),
            seed = 9,
        )
        // jitter = 0：所有顶点都在等分网格线上；网格规模从碎片数反推
        // （列数 = ceil(sqrt(count))，行数 = ceil(count / 列)，与实现同口径）。
        val columns = kotlin.math.ceil(kotlin.math.sqrt(12f)).toInt()
        val rows = kotlin.math.ceil(12f / columns).toInt()
        assertEquals(columns * rows, pieces.size)
        val cellW = 1f / columns
        val cellH = 1f / rows
        for (piece in pieces) {
            for (vertex in piece.target) {
                val gridX = kotlin.math.round(vertex.x / cellW) * cellW
                val gridY = kotlin.math.round(vertex.y / cellH) * cellH
                assertTrue(abs(vertex.x - gridX) < 0.001f)
                assertTrue(abs(vertex.y - gridY) < 0.001f)
            }
        }
    }

    private fun polygonArea(points: List<Offset>): Float {
        var sum = 0f
        for (index in points.indices) {
            val a = points[index]
            val b = points[(index + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) / 2f
    }

    private fun hypot2(a: Offset, b: Offset): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy
    }
}
