package hunoia.luno.capability.inpaint

import kotlin.math.max
import kotlin.random.Random

/**
 * 内容感知填充核心（纯 JVM，不依赖 `android.graphics`，可直接 JVM 单测）。
 *
 * 输入输出都是行优先 ARGB int 像素 + 布尔洞掩码（`true` = 要填的洞），只读已知像素、只写洞像素；
 * 随机数用显式 seed，同一输入 + 同一 seed 输出逐像素一致。
 *
 * 两条路径（按掩膜形态自动降级，UI 无感）：
 * 1. 细掩膜 / 小洞 → [tryInterpolate] 方向插值：从洞像素向 4 个方向投射射线，
 *    取最近已知像素按 1/d 加权平均。线条 / 划痕 / 细小杂物用这条路径，快且不糊。
 * 2. 大面积洞 → [patchFill] PatchMatch-lite：金字塔粗到细，每层
 *    「传播 + 随机搜索」求最近邻 patch 中心，洞区按重叠 patch 加权投票合成。
 *
 * 取消：调用方传入的 [isCancelled] 在检查点被调用；实现可抛异常（协程 `ensureActive`），
 * 异常原样向上传播，核心不做吞并。返回 null 表示输入不可填充（无洞 / 全是洞 / 尺寸非法）。
 */
object PatchMatchCore {

    /** 小洞阈值（像素数）：低于它直接走插值路径。 */
    const val FAST_HOLE_LIMIT = 4096

    /** 行 / 列连续洞长度不超过它即视为「细掩膜」（线条 / 划痕）。 */
    private const val THIN_RUN_LIMIT = 8

    /** 插值射线最远扫描距离（像素）。 */
    private const val MAX_SCAN = 192

    /** patch 半径：7×7 窗口。 */
    private const val PATCH_RADIUS = 2

    private const val MAX_LEVELS = 4
    private const val MIN_LEVEL_DIM = 24
    private const val ITERATIONS = 3

    /**
     * 填充 [pixels] 里的洞（[hole]）。返回与输入等长的新数组；无洞可填时返回输入副本。
     */
    fun inpaint(
        pixels: IntArray,
        width: Int,
        height: Int,
        hole: BooleanArray,
        seed: Long = 0x5EEDL,
        isCancelled: () -> Boolean = { false },
    ): IntArray? {
        val n = width * height
        if (width <= 0 || height <= 0 || pixels.size < n || hole.size < n) return null
        var holeCount = 0
        for (i in 0 until n) if (hole[i]) holeCount++
        if (holeCount == 0 || holeCount == n) return null

        val out = pixels.copyOf()
        if (holeCount <= FAST_HOLE_LIMIT || isThin(hole, width, height)) {
            if (tryInterpolate(pixels, width, height, hole, out, isCancelled)) return out
        }
        return patchFill(pixels, width, height, hole, seed, isCancelled)
    }

    // ---------------------------------------------------------------------
    // 快速路径：方向插值
    // ---------------------------------------------------------------------

    /**
     * 从洞像素向上下左右投射线，取最近已知像素按 1/d 加权平均。
     * 全部洞像素都找到至少一侧已知像素才返回 true；任一点无源则整体放弃（走 patch 路径）。
     */
    private fun tryInterpolate(
        pixels: IntArray,
        width: Int,
        height: Int,
        hole: BooleanArray,
        out: IntArray,
        isCancelled: () -> Boolean,
    ): Boolean {
        var filled = 0
        var holeCount = 0
        for (y in 0 until height) {
            if (y and 15 == 0) isCancelled()
            for (x in 0 until width) {
                val idx = y * width + x
                if (!hole[idx]) continue
                holeCount++
                var r = 0f
                var g = 0f
                var b = 0f
                var wsum = 0f
                // 水平两向。
                for (dir in -1..1 step 2) {
                    var d = 1
                    while (d <= MAX_SCAN) {
                        val nx = x + dir * d
                        if (nx < 0 || nx >= width) break
                        val ni = y * width + nx
                        if (!hole[ni]) {
                            val wgt = 1f / d
                            r += ((pixels[ni] ushr 16) and 0xFF) * wgt
                            g += ((pixels[ni] ushr 8) and 0xFF) * wgt
                            b += (pixels[ni] and 0xFF) * wgt
                            wsum += wgt
                            break
                        }
                        d++
                    }
                }
                // 垂直两向。
                for (dir in -1..1 step 2) {
                    var d = 1
                    while (d <= MAX_SCAN) {
                        val ny = y + dir * d
                        if (ny < 0 || ny >= height) break
                        val ni = ny * width + x
                        if (!hole[ni]) {
                            val wgt = 1f / d
                            r += ((pixels[ni] ushr 16) and 0xFF) * wgt
                            g += ((pixels[ni] ushr 8) and 0xFF) * wgt
                            b += (pixels[ni] and 0xFF) * wgt
                            wsum += wgt
                            break
                        }
                        d++
                    }
                }
                if (wsum <= 0f) {
                    // 从此点四个方向一路到边界都是洞：交给 patch 路径。
                    return false
                }
                out[idx] = (0xFF shl 24) or
                    ((r / wsum).toInt().coerceIn(0, 255) shl 16) or
                    ((g / wsum).toInt().coerceIn(0, 255) shl 8) or
                    (b / wsum).toInt().coerceIn(0, 255)
                filled++
            }
        }
        return filled == holeCount
    }

    /** 行或列方向的连续洞长度不超过阈值。 */
    private fun isThin(hole: BooleanArray, width: Int, height: Int): Boolean {
        var maxRowRun = 0
        for (y in 0 until height) {
            var run = 0
            for (x in 0 until width) {
                if (hole[y * width + x]) {
                    run++
                    if (run > maxRowRun) maxRowRun = run
                } else {
                    run = 0
                }
            }
        }
        if (maxRowRun <= THIN_RUN_LIMIT) return true
        var maxColRun = 0
        for (x in 0 until width) {
            var run = 0
            for (y in 0 until height) {
                if (hole[y * width + x]) {
                    run++
                    if (run > maxColRun) maxColRun = run
                } else {
                    run = 0
                }
            }
        }
        return maxColRun <= THIN_RUN_LIMIT
    }

    // ---------------------------------------------------------------------
    // Patch 路径：多尺度 PatchMatch-lite
    // ---------------------------------------------------------------------

    private class Level(
        val width: Int,
        val height: Int,
        val pixels: IntArray,
        val hole: BooleanArray,
    )

    private fun patchFill(
        pixels: IntArray,
        width: Int,
        height: Int,
        hole: BooleanArray,
        seed: Long,
        isCancelled: () -> Boolean,
    ): IntArray {
        val levels = ArrayList<Level>(MAX_LEVELS)
        levels.add(Level(width, height, pixels.copyOf(), hole.copyOf()))
        while (levels.size < MAX_LEVELS) {
            val top = levels.last()
            if (top.width <= MIN_LEVEL_DIM || top.height <= MIN_LEVEL_DIM) break
            levels.add(downsample(top))
        }

        var coarse = levels.last()
        var filled = diffuse(coarse, isCancelled)
        for (li in levels.size - 2 downTo 0) {
            val lev = levels[li]
            isCancelled()
            val seedPixels = upsample(filled, coarse, lev)
            filled = patchMatch(lev, seedPixels, seed, isCancelled)
            coarse = lev
        }
        return filled
    }

    /** 2×2 盒式下采样：洞像素不参与均值；2×2 全为洞则粗层也是洞。 */
    private fun downsample(src: Level): Level {
        val w2 = (src.width + 1) / 2
        val h2 = (src.height + 1) / 2
        val px = IntArray(w2 * h2)
        val ho = BooleanArray(w2 * h2)
        for (y in 0 until h2) {
            for (x in 0 until w2) {
                var r = 0
                var g = 0
                var b = 0
                var cnt = 0
                for (dy in 0..1) {
                    for (dx in 0..1) {
                        val sx = x * 2 + dx
                        val sy = y * 2 + dy
                        if (sx >= src.width || sy >= src.height) continue
                        val si = sy * src.width + sx
                        if (src.hole[si]) continue
                        val c = src.pixels[si]
                        r += (c ushr 16) and 0xFF
                        g += (c ushr 8) and 0xFF
                        b += c and 0xFF
                        cnt++
                    }
                }
                val di = y * w2 + x
                if (cnt == 0) {
                    ho[di] = true
                } else {
                    px[di] = (0xFF shl 24) or ((r / cnt) shl 16) or ((g / cnt) shl 8) or (b / cnt)
                }
            }
        }
        return Level(w2, h2, px, ho)
    }

    /** 粗层：洋葱剥皮式扩散初始化，保证每层都有初值（孤立洞用全局均值兜底）。 */
    private fun diffuse(level: Level, isCancelled: () -> Boolean): IntArray {
        val w = level.width
        val h = level.height
        val out = level.pixels.copyOf()
        val known = BooleanArray(w * h) { !level.hole[it] }
        var remaining = 0
        for (i in out.indices) if (!known[i]) remaining++
        var progress = true
        while (remaining > 0 && progress) {
            progress = false
            for (y in 0 until h) {
                if (y and 31 == 0) isCancelled()
                for (x in 0 until w) {
                    val idx = y * w + x
                    if (known[idx]) continue
                    var r = 0
                    var g = 0
                    var b = 0
                    var cnt = 0
                    if (x > 0) {
                        val n = idx - 1
                        if (known[n]) {
                            val c = out[n]
                            r += (c ushr 16) and 0xFF
                            g += (c ushr 8) and 0xFF
                            b += c and 0xFF
                            cnt++
                        }
                    }
                    if (x < w - 1) {
                        val n = idx + 1
                        if (known[n]) {
                            val c = out[n]
                            r += (c ushr 16) and 0xFF
                            g += (c ushr 8) and 0xFF
                            b += c and 0xFF
                            cnt++
                        }
                    }
                    if (y > 0) {
                        val n = idx - w
                        if (known[n]) {
                            val c = out[n]
                            r += (c ushr 16) and 0xFF
                            g += (c ushr 8) and 0xFF
                            b += c and 0xFF
                            cnt++
                        }
                    }
                    if (y < h - 1) {
                        val n = idx + w
                        if (known[n]) {
                            val c = out[n]
                            r += (c ushr 16) and 0xFF
                            g += (c ushr 8) and 0xFF
                            b += c and 0xFF
                            cnt++
                        }
                    }
                    if (cnt > 0) {
                        out[idx] = (0xFF shl 24) or ((r / cnt) shl 16) or ((g / cnt) shl 8) or (b / cnt)
                        known[idx] = true
                        remaining--
                        progress = true
                    }
                }
            }
        }
        if (remaining > 0) {
            var r = 0
            var g = 0
            var b = 0
            var cnt = 0
            for (i in out.indices) {
                if (!known[i]) continue
                val c = out[i]
                r += (c ushr 16) and 0xFF
                g += (c ushr 8) and 0xFF
                b += c and 0xFF
                cnt++
            }
            val avg = if (cnt > 0) {
                (0xFF shl 24) or ((r / cnt) shl 16) or ((g / cnt) shl 8) or (b / cnt)
            } else {
                0xFF777777.toInt()
            }
            for (i in out.indices) if (!known[i]) out[i] = avg
        }
        return out
    }

    /** 粗层填充结果按最近邻放大成细层的洞初值（已知像素保持原值）。 */
    private fun upsample(coarsePixels: IntArray, coarse: Level, fine: Level): IntArray {
        val out = fine.pixels.copyOf()
        for (y in 0 until fine.height) {
            for (x in 0 until fine.width) {
                val idx = y * fine.width + x
                if (!fine.hole[idx]) continue
                val cx = (x.toLong() * coarse.width / fine.width).toInt().coerceIn(0, coarse.width - 1)
                val cy = (y.toLong() * coarse.height / fine.height).toInt().coerceIn(0, coarse.height - 1)
                out[idx] = coarsePixels[cy * coarse.width + cx]
            }
        }
        return out
    }

    /**
     * 单层 PatchMatch：每个洞像素维护一个最近邻 patch 中心（NNF），
     * 交替扫描方向做「传播 + 随机搜索」，每轮结束后投票合成一次。
     */
    private fun patchMatch(
        level: Level,
        initial: IntArray,
        seed: Long,
        isCancelled: () -> Boolean,
    ): IntArray {
        val w = level.width
        val h = level.height
        val hole = level.hole
        var filled = initial
        val rnd = Random(seed)

        val knownIdx = IntArray(w * h)
        var knownCount = 0
        for (i in 0 until w * h) if (!hole[i]) knownIdx[knownCount++] = i
        if (knownCount == 0) return filled

        val holeIdx = IntArray(w * h)
        var holeCount = 0
        for (i in 0 until w * h) if (hole[i]) holeIdx[holeCount++] = i

        val nnfX = IntArray(w * h)
        val nnfY = IntArray(w * h)
        val nnfDist = LongArray(w * h)
        for (k in 0 until holeCount) {
            val idx = holeIdx[k]
            val src = knownIdx[rnd.nextInt(knownCount)]
            val sx = src % w
            val sy = src / w
            nnfX[idx] = sx
            nnfY[idx] = sy
            nnfDist[idx] = patchDist(
                filled, w, h, hole,
                idx % w, idx / w, sx, sy, PATCH_RADIUS, Long.MAX_VALUE,
            )
        }

        for (pass in 0 until ITERATIONS) {
            isCancelled()
            val forward = pass % 2 == 0
            val ys = if (forward) 0 until h else h - 1 downTo 0
            for (y in ys) {
                if (y and 31 == 0) isCancelled()
                val xs = if (forward) 0 until w else w - 1 downTo 0
                for (x in xs) {
                    val idx = y * w + x
                    if (!hole[idx]) continue
                    var bestX = nnfX[idx]
                    var bestY = nnfY[idx]
                    var best = nnfDist[idx]

                    // 传播：邻近洞像素的 NNF 平移过来。
                    fun tryCandidate(cx: Int, cy: Int) {
                        if (cx < 0 || cx >= w || cy < 0 || cy >= h) return
                        if (hole[cy * w + cx]) return
                        val d = patchDist(filled, w, h, hole, x, y, cx, cy, PATCH_RADIUS, best)
                        if (d < best) {
                            best = d
                            bestX = cx
                            bestY = cy
                        }
                    }
                    if (forward) {
                        if (x > 0 && hole[idx - 1]) tryCandidate(nnfX[idx - 1] + 1, nnfY[idx - 1])
                        if (y > 0 && hole[idx - w]) tryCandidate(nnfX[idx - w], nnfY[idx - w] + 1)
                    } else {
                        if (x < w - 1 && hole[idx + 1]) tryCandidate(nnfX[idx + 1] - 1, nnfY[idx + 1])
                        if (y < h - 1 && hole[idx + w]) tryCandidate(nnfX[idx + w], nnfY[idx + w] - 1)
                    }

                    // 随机搜索：半径指数收缩。
                    var radius = max(w, h)
                    while (radius > 0) {
                        val cx = bestX + rnd.nextInt(-radius, radius + 1)
                        val cy = bestY + rnd.nextInt(-radius, radius + 1)
                        tryCandidate(cx, cy)
                        radius /= 2
                    }

                    nnfX[idx] = bestX
                    nnfY[idx] = bestY
                    nnfDist[idx] = best
                }
            }
            // 每轮投票一次，让下一轮的 patch 距离建立在最新合成像素上。
            filled = vote(filled, w, h, hole, nnfX, nnfY, nnfDist, isCancelled)
        }
        return filled
    }

    /**
     * 目标 patch 与源 patch 的加权 SSD。洞像素权重 0.75（合成值不如已知像素可信）；
     * [best] 用于早停：一旦累计超过当前最优就不再继续比。
     */
    private fun patchDist(
        pixels: IntArray,
        w: Int,
        h: Int,
        hole: BooleanArray,
        tx: Int,
        ty: Int,
        sx: Int,
        sy: Int,
        r: Int,
        best: Long,
    ): Long {
        var sum = 0L
        for (dy in -r..r) {
            val yy = ty + dy
            if (yy < 0 || yy >= h) continue
            val syy = (sy + dy).coerceIn(0, h - 1)
            for (dx in -r..r) {
                val xx = tx + dx
                if (xx < 0 || xx >= w) continue
                val sxx = (sx + dx).coerceIn(0, w - 1)
                val ti = yy * w + xx
                val c = pixels[ti]
                val s = pixels[syy * w + sxx]
                val dr = ((c ushr 16) and 0xFF) - ((s ushr 16) and 0xFF)
                val dg = ((c ushr 8) and 0xFF) - ((s ushr 8) and 0xFF)
                val db = (c and 0xFF) - (s and 0xFF)
                var d = (dr * dr + dg * dg + db * db).toLong()
                if (hole[ti]) d = d * 3 / 4
                sum += d
                if (sum >= best) return sum
            }
        }
        return sum
    }

    /** 洞区投票：每个洞像素综合覆盖它的所有 patch 的源像素，按 1/(1+SSD) 加权平均。 */
    private fun vote(
        filled: IntArray,
        w: Int,
        h: Int,
        hole: BooleanArray,
        nnfX: IntArray,
        nnfY: IntArray,
        nnfDist: LongArray,
        isCancelled: () -> Boolean,
    ): IntArray {
        val out = filled.copyOf()
        for (y in 0 until h) {
            if (y and 31 == 0) isCancelled()
            for (x in 0 until w) {
                val idx = y * w + x
                if (!hole[idx]) continue
                var sr = 0f
                var sg = 0f
                var sb = 0f
                var sw = 0f
                for (dy in -PATCH_RADIUS..PATCH_RADIUS) {
                    val qy = y + dy
                    if (qy < 0 || qy >= h) continue
                    for (dx in -PATCH_RADIUS..PATCH_RADIUS) {
                        val qx = x + dx
                        if (qx < 0 || qx >= w) continue
                        val qi = qy * w + qx
                        if (!hole[qi]) continue
                        // 目标相对位置 (p - q) = (-dx, -dy)。
                        val sxx = (nnfX[qi] - dx).coerceIn(0, w - 1)
                        val syy = (nnfY[qi] - dy).coerceIn(0, h - 1)
                        val c = filled[syy * w + sxx]
                        val wt = 1f / (1f + nnfDist[qi].toFloat())
                        sr += ((c ushr 16) and 0xFF) * wt
                        sg += ((c ushr 8) and 0xFF) * wt
                        sb += (c and 0xFF) * wt
                        sw += wt
                    }
                }
                if (sw > 0f) {
                    out[idx] = (0xFF shl 24) or
                        ((sr / sw).toInt().coerceIn(0, 255) shl 16) or
                        ((sg / sw).toInt().coerceIn(0, 255) shl 8) or
                        (sb / sw).toInt().coerceIn(0, 255)
                }
            }
        }
        return out
    }
}
