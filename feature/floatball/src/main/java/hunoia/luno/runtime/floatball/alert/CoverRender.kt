package hunoia.luno.runtime.floatball.alert

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import hunoia.luno.config.model.alert.BandsCover
import hunoia.luno.config.model.alert.CoverFamily
import hunoia.luno.config.model.alert.RadialCover
import hunoia.luno.config.model.alert.ShardFill
import hunoia.luno.config.model.alert.ShardsCover
import hunoia.luno.config.model.alert.TileOrder
import hunoia.luno.config.model.alert.TilesCover
import hunoia.luno.config.model.alert.WipeCover
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val TwoPi = (Math.PI * 2.0).toFloat()

/**
 * 全屏覆盖（锁屏专用）：Radial / Wipe / Bands / Tiles / Shards 五族。
 *
 * 锁屏只画**纯黑**：没有任何配色 / 亮边 / 亮缝 / 裂纹高光，屏幕靠几何运动
 * 一点点压到全黑。族内靠参数调出小类；这一类**不套尾部淡出**：最后必须真的盖满黑，
 * 否则锁屏前会“亮一下”。所有族都只在绘制阶段读共享时钟。
 */
@Composable
internal fun CoverLayer(
    layer: AlertLayerPlan,
    clock: () -> Float,
    seed: Int,
) {
    val spec = layer.spec as CoverSpec
    val tileRanks = remember(spec.family, spec.tiles, seed) {
        spec.tiles?.takeIf { spec.family == CoverFamily.Tiles }?.let {
            buildCoverTileRanks(it, seed)
        }
    }
    // 碎片镶嵌只与参数 / 种子有关（归一化坐标），不必逐帧重建整屏多边形。
    val shardPieces = remember(spec.family, spec.shards, seed) {
        spec.shards?.takeIf { spec.family == CoverFamily.Shards }?.let {
            buildShardPieces(it, seed)
        }
    }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val now = clock()
        if (now >= layer.totalMillis) return@Canvas
        val t = (now / layer.cycleMillis) % 1f
        val amplitude = (spec.amplitude * layer.brightness).coerceIn(0f, 1f)
        val curve = spec.curve.coerceIn(1f, 4f)
        when (spec.family) {
            CoverFamily.Radial -> spec.radial?.let {
                drawCoverRadial(t, amplitude, curve, it)
            }

            CoverFamily.Wipe -> spec.wipe?.let {
                drawCoverWipe(t, amplitude, curve, it)
            }

            CoverFamily.Bands -> spec.bands?.let {
                drawCoverBands(t, amplitude, curve, it)
            }

            CoverFamily.Tiles -> spec.tiles?.let {
                drawCoverTiles(t, amplitude, curve, it, tileRanks)
            }

            CoverFamily.Shards -> spec.shards?.let {
                drawCoverShards(t, amplitude, curve, it, shardPieces)
            }
        }
    }
}

private fun DrawScope.coverBlack(alpha: Float) = Color.Black.copy(alpha = alpha.coerceIn(0f, 1f))

private fun DrawScope.coverFill(alpha: Float) {
    drawRect(color = coverBlack(alpha), topLeft = Offset.Zero, size = size)
}

private fun DrawScope.farthestFrom(origin: Offset): Float = maxOf(
    hypot(origin.x, origin.y),
    hypot(size.width - origin.x, origin.y),
    hypot(origin.x, size.height - origin.y),
    hypot(size.width - origin.x, size.height - origin.y),
).coerceAtLeast(1f)

/**
 * 贴边的一整块黑幕：从 [top] 到 [bottom]，羽化边在 [edgeAtBottom] 指定的那一侧。
 * 用于 Wipe / Bands 的软边；[softness] 为 0 时就是硬边。
 */
private fun DrawScope.drawCoverSlab(
    top: Float,
    bottom: Float,
    alpha: Float,
    softness: Float,
    edgeAtBottom: Boolean,
) {
    val height = bottom - top
    if (height <= 0.5f) return
    val soft = softness.coerceIn(0f, 1f)
    if (soft <= 0.01f) {
        drawRect(
            color = coverBlack(alpha),
            topLeft = Offset(0f, top),
            size = Size(size.width, height),
        )
        return
    }
    val solidStop = (1f - soft).coerceIn(0f, 1f)
    val stops = if (edgeAtBottom) {
        arrayOf(
            0f to coverBlack(alpha),
            solidStop to coverBlack(alpha),
            1f to coverBlack(0f),
        )
    } else {
        arrayOf(
            0f to coverBlack(0f),
            (1f - solidStop) to coverBlack(alpha),
            1f to coverBlack(alpha),
        )
    }
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = stops,
            startY = top,
            endY = bottom,
        ),
        topLeft = Offset(0f, top),
        size = Size(size.width, height),
    )
}

/** 径向族：圆盘 / 圆瞳 / 时钟 / 螺旋。 */
private fun DrawScope.drawCoverRadial(
    t: Float,
    amplitude: Float,
    curve: Float,
    p: RadialCover,
) {
    val eased = t.easedOut(curve)
    val alpha = amplitude.coerceIn(0f, 1f)
    val origin = Offset(
        size.width * p.originX.coerceIn(0f, 1f),
        size.height * p.originY.coerceIn(0f, 1f),
    )
    val aspect = p.aspect.coerceIn(0.5f, 2f)
    val farthest = farthestFrom(origin)
    val sweep = p.sweepDeg.coerceIn(10f, 360f)
    val spiral = p.spiralTurns.coerceIn(0f, 5f)
    if (sweep >= 359.5f && spiral <= 0.01f) {
        if (p.innerRadius <= 0.01f) {
            drawCoverRadialExpansion(
                eased = eased,
                alpha = alpha,
                origin = origin,
                aspect = aspect,
                farthest = farthest,
                softness = p.softness,
            )
        } else {
            drawCoverRadialIris(eased, alpha, origin, aspect, farthest, p)
        }
        return
    }
    drawCoverRadialSweep(eased, alpha, origin, farthest, p)
}

private fun DrawScope.drawCoverRadialExpansion(
    eased: Float,
    alpha: Float,
    origin: Offset,
    aspect: Float,
    farthest: Float,
    softness: Float,
) {
    if (eased >= 0.995f) {
        coverFill(alpha)
        return
    }
    val radius = farthest * eased
    val shown = (alpha * (0.35f + 0.65f * eased)).coerceIn(0f, 1f)
    if (shown <= 0.004f) return
    val soft = softness.coerceIn(0.02f, 1f)
    val feather = (radius * soft * 0.28f).coerceAtLeast(1f)
    val outer = (radius + feather).coerceAtLeast(1f)
    val solidStop = (radius / outer).coerceIn(0f, 1f)
    val brush = Brush.radialGradient(
        colorStops = arrayOf(
            0f to coverBlack(shown),
            solidStop to coverBlack(shown),
            1f to coverBlack(0f),
        ),
        center = origin,
        radius = outer,
    )
    drawOval(
        brush = brush,
        topLeft = Offset(origin.x - outer * aspect, origin.y - outer),
        size = Size(outer * 2f * aspect, outer * 2f),
    )
}

private fun DrawScope.drawCoverRadialIris(
    eased: Float,
    alpha: Float,
    origin: Offset,
    aspect: Float,
    farthest: Float,
    p: RadialCover,
) {
    val hole = farthest * p.innerRadius.coerceIn(0f, 0.95f) * (1f - eased)
    if (hole <= 0.5f) {
        coverFill(alpha)
        return
    }
    val path = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, size.width, size.height))
        addOval(
            Rect(
                origin.x - hole * aspect,
                origin.y - hole,
                origin.x + hole * aspect,
                origin.y + hole,
            ),
        )
    }
    drawPath(path = path, color = coverBlack(alpha))
}

private fun DrawScope.drawCoverRadialSweep(
    eased: Float,
    alpha: Float,
    origin: Offset,
    farthest: Float,
    p: RadialCover,
) {
    if (eased >= 0.995f) {
        coverFill(alpha)
        return
    }
    val arms = p.arms.coerceIn(1, 8)
    val sweep = p.sweepDeg.coerceIn(10f, 360f) * eased
    val dir = if (p.clockwise) 1f else -1f
    val spiral = p.spiralTurns.coerceIn(0f, 5f) * 360f * eased * dir
    val outer = farthest * 1.15f
    val rect = Rect(origin.x - outer, origin.y - outer, origin.x + outer, origin.y + outer)
    for (arm in 0 until arms) {
        val start = p.startAngleDeg + arm * (360f / arms) + spiral
        val path = Path().apply {
            moveTo(origin.x, origin.y)
            arcTo(rect, start, sweep / arms * dir, forceMoveTo = false)
            close()
        }
        drawPath(path = path, color = coverBlack(alpha))
    }
}

/** 线性擦除族：幕布 / 斜扫 / 对角共用一套沿轴推进的遮罩。 */
private fun DrawScope.drawCoverWipe(
    t: Float,
    amplitude: Float,
    curve: Float,
    p: WipeCover,
) {
    val eased = t.easedOut(curve)
    val alpha = amplitude.coerceIn(0f, 1f)
    val softness = p.softness.coerceIn(0f, 1f)
    rotate(p.angleDeg, pivot = center) {
        val h = size.height
        if (eased >= 0.995f) {
            coverFill(alpha)
            return@rotate
        }
        val shift = p.offset.coerceIn(-0.5f, 0.5f) * h
        if (p.twoSided) {
            val covered = eased * (h / 2f)
            val topEdge = (h / 2f - covered + shift).coerceIn(0f, h)
            val bottomEdge = (h / 2f + covered + shift).coerceIn(0f, h)
            drawCoverSlab(0f, topEdge, alpha, softness, edgeAtBottom = true)
            drawCoverSlab(bottomEdge, h, alpha, softness, edgeAtBottom = false)
        } else {
            val fromTop = !p.reverse
            val edge = if (fromTop) eased * h else h - eased * h
            if (fromTop) {
                drawCoverSlab(0f, edge, alpha, softness, edgeAtBottom = true)
            } else {
                drawCoverSlab(edge, h, alpha, softness, edgeAtBottom = false)
            }
        }
    }
}

/**
 * 条带族：百叶窗斜板。
 *
 * 每条带是一块绕自身侧棱（左棱或右棱，奇偶交替）斜转落下的百叶叶片：
 * 进度 0 时叶片侧立（不可见），进度 1 时平躺盖满整条。叶片画成平行四边形，
 * 配「受光面亮、背光面暗」的纵向渐变模拟叶片受光；`softness` 控制叶片外缘的羽化。
 * `count / stagger / alternate / fromCenter / angleDeg / offset` 语义不变。
 */
private fun DrawScope.drawCoverBands(
    t: Float,
    amplitude: Float,
    curve: Float,
    p: BandsCover,
) {
    val eased = t.easedOut(curve)
    val alpha = amplitude.coerceIn(0f, 1f)
    rotate(p.angleDeg, pivot = center) {
        if (eased >= 0.985f) {
            coverFill(alpha)
            return@rotate
        }
        val count = p.count.coerceIn(3, 30)
        val bandHeight = size.height / count
        val stagger = p.stagger.coerceIn(0f, 1f)
        val offset = p.offset.coerceIn(-1f, 1f)
        val softness = p.softness.coerceIn(0f, 1f)
        val w = size.width
        for (index in 0 until count) {
            val local = ((eased - index * stagger / count + offset) / 0.7f).coerceIn(0f, 1f)
            if (local <= 0.004f) continue
            val top = index * bandHeight
            val bottom = top + bandHeight
            // 奇偶交替：铰链棱在左 / 右；fromCenter 时上下两半从各自远端棱落下。
            val hingeAtLeft = when {
                p.fromCenter -> index < count / 2
                p.alternate && index % 2 == 1 -> false
                else -> true
            }
            // 落叶进度再加一点缓急：叶片前 70% 转起来，后 30% 压平填满。
            val swing = (local / 0.7f).coerceIn(0f, 1f)
            val flat = ((local - 0.7f) / 0.3f).coerceIn(0f, 1f)
            // 叶片横跨跨度：swing 阶段叶片在侧立与半开之间摆动（宽度从 0 展开），
            // flat 阶段完全展开并沿带高方向压实盖满。
            val spanW = w * (swing * swing * (3f - 2f * swing)).coerceIn(0f, 1f)
            val bladeTop = top + (bottom - top) * (1f - flat)
            val left = if (hingeAtLeft) 0f else w - spanW
            val right = if (hingeAtLeft) spanW else w
            if (right - left <= 0.5f) continue
            val solid = coverBlack(alpha * (0.55f + 0.45f * local))
            if (softness <= 0.02f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to solid.copy(alpha = solid.alpha * 0.72f),
                            0.5f to solid,
                            1f to solid.copy(alpha = solid.alpha * 0.55f),
                        ),
                        startY = bladeTop,
                        endY = bottom,
                    ),
                    topLeft = Offset(left, bladeTop),
                    size = Size(right - left, bottom - bladeTop),
                )
            } else {
                // 外缘（远离铰链的一侧）羽化，模拟叶片边缘透光。
                val feather = ((right - left) * softness * 0.35f).coerceAtLeast(1f)
                val stops = if (hingeAtLeft) {
                    arrayOf(
                        0f to solid,
                        (1f - softness.coerceIn(0f, 0.9f) * 0.5f) to solid,
                        1f to solid.copy(alpha = 0f),
                    )
                } else {
                    arrayOf(
                        0f to solid.copy(alpha = 0f),
                        softness.coerceIn(0f, 0.9f) * 0.5f to solid,
                        1f to solid,
                    )
                }
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = stops,
                        startX = left,
                        endX = right,
                    ),
                    topLeft = Offset(left, bladeTop),
                    size = Size(right - left, bottom - bladeTop),
                )
                // 羽化只该作用于外缘，内缘补一块实色避免铰链侧漏光。
                val innerLeft = if (hingeAtLeft) 0f else w - feather
                drawRect(
                    color = solid,
                    topLeft = Offset(innerLeft, bladeTop),
                    size = Size(feather, bottom - bladeTop),
                )
            }
        }
    }
}

/** 网格族：像素格 / 马赛克 / 溶解。 */
private fun buildCoverTileRanks(p: TilesCover, seed: Int): FloatArray {
    val columns = p.columns.coerceIn(2, 30)
    val rows = p.rows.coerceIn(2, 60)
    val total = columns * rows
    val originX = p.originX.coerceIn(0f, 1f)
    val originY = p.originY.coerceIn(0f, 1f)
    val jitter = p.jitter.coerceIn(0f, 1f)
    val maxDistance = hypot(
        maxOf(originX, 1f - originX),
        maxOf(originY, 1f - originY),
    ).coerceAtLeast(0.001f)
    return FloatArray(total) { index ->
        val row = index / columns
        val column = index % columns
        val nx = (column + 0.5f) / columns
        val ny = (row + 0.5f) / rows
        val base = when (p.order) {
            TileOrder.Center -> hypot(nx - originX, ny - originY) / maxDistance
            TileOrder.Random -> Random(seed + index).nextFloat()
            TileOrder.RowMajor -> index.toFloat() / total
            TileOrder.ColumnMajor -> (column * rows + row).toFloat() / total
            TileOrder.Diagonal -> (row + column).toFloat() / (rows + columns)
        }
        val hash = Random(seed * 31 + index).nextFloat()
        (base + (hash - 0.5f) * jitter).coerceIn(0f, 1f)
    }
}

private fun DrawScope.drawCoverTiles(
    t: Float,
    amplitude: Float,
    curve: Float,
    p: TilesCover,
    ranks: FloatArray?,
) {
    val eased = t.easedOut(curve)
    val alpha = amplitude.coerceIn(0f, 1f)
    rotate(p.rotationDeg, pivot = center) {
        if (eased >= 0.985f) {
            coverFill(alpha)
            return@rotate
        }
        val columns = p.columns.coerceIn(2, 30)
        val rows = p.rows.coerceIn(2, 60)
        val cellWidth = size.width / columns
        val cellHeight = size.height / rows
        val gap = p.gap.coerceIn(0f, 0.5f)
        val softness = p.softness.coerceIn(0f, 1f)
        val span = (0.15f + (1f - softness) * 0.2f).coerceIn(0.05f, 0.5f)
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val rank = ranks?.getOrNull(row * columns + column) ?: 0f
                val local = ((eased - rank * (1f - span)) / span).coerceIn(0f, 1f)
                if (local <= 0f) continue
                val insetX = cellWidth * gap * 0.5f
                val insetY = cellHeight * gap * 0.5f
                val cellAlpha = (alpha * (0.65f + 0.35f * local)).coerceIn(0f, 1f)
                drawRect(
                    color = coverBlack(cellAlpha),
                    topLeft = Offset(
                        column * cellWidth + insetX,
                        row * cellHeight + insetY,
                    ),
                    size = Size(
                        (cellWidth - insetX * 2f) * local,
                        (cellHeight - insetY * 2f) * local,
                    ),
                )
            }
        }
    }
}

/**
 * 碎片几何：一块碎片 = 目标多边形 + 揭示序 + 飞入方向。
 *
 * 坐标全部归一化到单位方形（0–1），与屏幕尺寸无关：同一参数 / 种子在任何设备上
 * 切出同一套碎片，绘制期按画布尺寸缩放。这在 `CoverLayer` 里只需算一次，
 * 不再逐帧重建整屏多边形。
 */
internal data class ShardPiece(
    /** 目标位置的顶点（单位方形坐标，完整覆盖屏）。 */
    val target: List<Offset>,
    /** 多边形质心，旋转 / 飞入的锚点。 */
    val centroid: Offset,
    /** 揭示顺序 0–1（越小越早）。 */
    val rank: Float,
    /** 飞入方向（单位向量）。 */
    val flyDir: Offset,
    /** 额外自转角度（度）。 */
    val spinDeg: Float,
    /** 延迟抖动 0–1。 */
    val delay: Float,
)

/** 顶点抖动的网格镶嵌：把单位方形切成 `columns × rows` 个不规则四边形，再按种子抖动共享顶点。 */
internal fun buildShardPieces(
    p: ShardsCover,
    seed: Int,
): List<ShardPiece> {
    val count = p.count.coerceIn(6, 40)
    // count 片 → 网格规模：至少 3×2；网格必须**完整**铺满方形，
    // 不按 count 截断（截断会留出没被任何碎片覆盖的洞）。
    val columns = kotlin.math.ceil(kotlin.math.sqrt(count.toFloat())).toInt().coerceIn(3, 8)
    val rows = kotlin.math.ceil(count.toFloat() / columns).toInt().coerceIn(2, 8)
    val jitter = p.jitter.coerceIn(0f, 1f)
    val origin = Offset(
        p.originX.coerceIn(0f, 1f),
        p.originY.coerceIn(0f, 1f),
    )
    val random = Random(seed xor 0x5C0A11)
    // 共享顶点网格：(rows+1) × (columns+1)，边界顶点钉在方形边上，内部顶点按 jitter 抖动。
    val grid = Array(rows + 1) { Array(columns + 1) { Offset.Zero } }
    val cellW = 1f / columns
    val cellH = 1f / rows
    for (row in 0..rows) {
        for (column in 0..columns) {
            val baseX = column * cellW
            val baseY = row * cellH
            val onEdgeX = column == 0 || column == columns
            val onEdgeY = row == 0 || row == rows
            val jx = if (onEdgeX) 0f else (random.nextFloat() - 0.5f) * cellW * 0.9f * jitter
            val jy = if (onEdgeY) 0f else (random.nextFloat() - 0.5f) * cellH * 0.9f * jitter
            grid[row][column] = Offset(
                (baseX + jx).coerceIn(0f, 1f),
                (baseY + jy).coerceIn(0f, 1f),
            )
        }
    }
    val pieces = ArrayList<ShardPiece>(count)
    val maxDistance = hypot(
        maxOf(origin.x, 1f - origin.x),
        maxOf(origin.y, 1f - origin.y),
    ).coerceAtLeast(0.001f)
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val a = grid[row][column]
            val b = grid[row][column + 1]
            val c = grid[row + 1][column + 1]
            val d = grid[row + 1][column]
            val centroid = Offset(
                (a.x + b.x + c.x + d.x) / 4f,
                (a.y + b.y + c.y + d.y) / 4f,
            )
            val rank = when (p.fill) {
                ShardFill.Center -> hypot(centroid.x - origin.x, centroid.y - origin.y) / maxDistance
                ShardFill.Diagonal -> (centroid.x + centroid.y) / 2f
                ShardFill.Random -> random.nextFloat()
            }
            // 飞入方向：Center 序从屏幕外侧径向飞入；Diagonal 沿对角波从左上 / 右下两个方向飞入；
            // Random 取随机方向。
            val flyDir = when (p.fill) {
                ShardFill.Center -> {
                    val dx = centroid.x - origin.x
                    val dy = centroid.y - origin.y
                    val len = hypot(dx, dy).coerceAtLeast(0.001f)
                    Offset(dx / len, dy / len)
                }

                else -> {
                    val angle = if (p.fill == ShardFill.Diagonal) {
                        if (centroid.x + centroid.y <= 1f) {
                            (135f + random.nextFloat() * 30f)
                        } else {
                            (-45f + random.nextFloat() * 30f)
                        } * (Math.PI.toFloat() / 180f)
                    } else {
                        random.nextFloat() * TwoPi
                    }
                    Offset(cos(angle), sin(angle))
                }
            }
            pieces += ShardPiece(
                target = listOf(a, b, c, d),
                centroid = centroid,
                rank = rank.coerceIn(0f, 1f),
                flyDir = flyDir,
                spinDeg = (random.nextFloat() - 0.5f) * 24f * (0.3f + jitter),
                delay = random.nextFloat() * jitter * 0.5f,
            )
        }
    }
    return pieces
}

/** 碎片族：真碎片多边形压黑。 */
private fun DrawScope.drawCoverShards(
    t: Float,
    amplitude: Float,
    curve: Float,
    p: ShardsCover,
    pieces: List<ShardPiece>?,
) {
    val alpha = amplitude.coerceIn(0f, 1f)
    val w = size.width
    val h = size.height
    val origin = Offset(w * p.originX.coerceIn(0f, 1f), h * p.originY.coerceIn(0f, 1f))
    rotate(p.rotationDeg, pivot = origin) {
        if (t >= 0.985f) {
            coverFill(alpha)
            return@rotate
        }
        if (pieces.isNullOrEmpty()) {
            coverFill(alpha)
            return@rotate
        }
        val progress = ((t - 0.12f) / 0.88f).coerceIn(0f, 1f)
        val jitter = p.jitter.coerceIn(0f, 1f)
        val spread = p.spread.coerceIn(0f, 1f)
        for (piece in pieces) {
            val delay = (piece.rank * (1f - jitter * 0.5f) + piece.delay * jitter * 0.5f)
                .coerceIn(0f, 0.95f)
            val local = ((progress - delay * 0.7f) / (1f - delay * 0.7f).coerceAtLeast(0.3f))
                .coerceIn(0f, 1f)
                .easedOut(curve)
            if (local <= 0f) continue
            // 飞入：沿 flyDir 偏移 (1-local) × spread 个屏幅滑到目标位；自转同步收拢。
            val offsetAmount = (1f - local) * spread
            val shift = piece.flyDir * offsetAmount
            val pivot = Offset(piece.centroid.x * w, piece.centroid.y * h)
            rotate(piece.spinDeg * (1f - local), pivot = pivot) {
                val path = Path().apply {
                    var first = true
                    for (vertex in piece.target) {
                        val point = Offset((vertex.x + shift.x) * w, (vertex.y + shift.y) * h)
                        if (first) {
                            moveTo(point.x, point.y)
                            first = false
                        } else {
                            lineTo(point.x, point.y)
                        }
                    }
                    close()
                }
                val pieceAlpha = (alpha * (0.72f + 0.28f * local)).coerceIn(0f, 1f)
                drawPath(path = path, color = coverBlack(pieceAlpha))
            }
        }
    }
}
