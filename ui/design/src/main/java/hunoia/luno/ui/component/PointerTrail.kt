package hunoia.luno.ui.component

import androidx.compose.ui.geometry.Offset
import kotlin.math.exp

/**
 * 拖尾的纯逻辑：路径裁剪、平滑、重采样、速度缩放与停住后的收短。
 *
 * 历史点按「头部在前」存放：`history[0]` 是当前光标，越往后越旧。
 * 可见长度从头部沿路径量起，尾端落在 [visibleLengthPx] 处——停住时长度收短，
 * 尾端就沿着已有路径滑向光标，而不是原地停住或整段消失。
 */
internal fun visibleTrailPoints(
    history: List<Offset>,
    visibleLengthPx: Float,
): List<Offset> {
    if (history.isEmpty() || visibleLengthPx <= 0f) return emptyList()
    val result = mutableListOf(history.first())
    var remaining = visibleLengthPx
    for (index in 1 until history.size) {
        val previous = history[index - 1]
        val current = history[index]
        val segment = (current - previous).getDistance()
        if (segment <= 0f) {
            result.add(current)
            continue
        }
        if (segment >= remaining) {
            val t = (remaining / segment).coerceIn(0f, 1f)
            result.add(previous + (current - previous) * t)
            return result
        }
        result.add(current)
        remaining -= segment
    }
    return result
}

/** 沿路径的总长度（px）。 */
internal fun trailPathLength(points: List<Offset>): Float {
    var total = 0f
    for (index in 1 until points.size) {
        total += (points[index] - points[index - 1]).getDistance()
    }
    return total
}

/** 只保留上限长度内的历史点：从尾部逐个丢弃，头部始终保留。 */
internal fun trimTrailHistory(
    history: MutableList<Offset>,
    maxLengthPx: Float,
) {
    var total = trailPathLength(history)
    while (history.size > 2 && total > maxLengthPx) {
        total -= (history[history.lastIndex] - history[history.lastIndex - 1]).getDistance()
        history.removeAt(history.lastIndex)
    }
}

/**
 * 可见拖尾长度按速度缩放：慢速精修只留很短的尾巴，快速移动才拉长。
 * 速度取 px/s，静止时为 0（停住后的实际收短由 [decayTrailLength] 负责）。
 */
internal fun trailTargetLength(
    speedPxPerSecond: Float,
    maxLengthPx: Float,
): Float {
    if (maxLengthPx <= 0f) return 0f
    val scale = (speedPxPerSecond / TrailFullSpeedPxPerSecond).coerceIn(TrailMinSpeedScale, 1f)
    return maxLengthPx * scale
}

/** 停住后的收短：指数缓出，低于 [TrailStopEpsilonPx] 归零。 */
internal fun decayTrailLength(
    lengthPx: Float,
    dtMs: Float,
): Float {
    if (lengthPx <= 0f) return 0f
    val dtSeconds = dtMs.coerceIn(0f, 50f) / 1000f
    val next = lengthPx * exp(-dtSeconds / TrailStopTimeConstantSeconds)
    return if (next < TrailStopEpsilonPx) 0f else next
}

/** 速度平滑：避免首帧跳变把尾巴瞬间拉长。 */
internal fun smoothTrailSpeed(
    previousPxPerSecond: Float,
    instantPxPerSecond: Float,
    dtMs: Float,
): Float {
    if (dtMs <= 0f) return previousPxPerSecond
    val alpha = (dtMs / TrailSpeedSmoothingMs).coerceIn(0f, 1f)
    return previousPxPerSecond + (instantPxPerSecond - previousPxPerSecond) * alpha
}

/** 停住后速度衰减，下一次移动从低速度重新拉起，尾巴不会突然很长。 */
internal fun decayTrailSpeed(
    speedPxPerSecond: Float,
    dtMs: Float,
): Float {
    if (speedPxPerSecond <= 0f) return 0f
    val dtSeconds = dtMs.coerceIn(0f, 50f) / 1000f
    return speedPxPerSecond * exp(-dtSeconds / TrailSpeedSmoothingSeconds)
}

/**
 * Chaikin 平滑：每段取 3/4、1/4 两个新点，折角被削圆，首尾点保持不动。
 * 只用于绘制前处理，不改变历史点本身；历史点仍按原始轨迹裁剪。
 */
internal fun smoothTrailPoints(
    points: List<Offset>,
    iterations: Int = TrailSmoothIterations,
): List<Offset> {
    if (points.size < 3 || iterations <= 0) return points
    var current = points
    repeat(iterations) {
        val next = ArrayList<Offset>(current.size * 2)
        next.add(current.first())
        for (index in 0 until current.lastIndex) {
            val a = current[index]
            val b = current[index + 1]
            next.add(a * 0.75f + b * 0.25f)
            next.add(a * 0.25f + b * 0.75f)
        }
        next.add(current.last())
        current = next
    }
    return current
}

/**
 * 按弧长等距重采样：保证拖尾宽度 / 透明度沿路径均匀，不受触摸采样率影响。
 * 首点保留，末点在点数未超限时补齐。
 */
internal fun resampleTrailPoints(
    points: List<Offset>,
    spacingPx: Float,
    maxPoints: Int,
): List<Offset> {
    if (points.size < 2) return points
    val spacing = spacingPx.coerceAtLeast(0.01f)
    val limit = maxPoints.coerceAtLeast(2)
    val result = ArrayList<Offset>(limit)
    result.add(points.first())
    var carried = 0f
    for (index in 1 until points.size) {
        var start = points[index - 1]
        val end = points[index]
        var segment = (end - start).getDistance()
        while (segment > 0f && result.size < limit) {
            val need = (spacing - carried).coerceAtLeast(0.01f)
            if (segment >= need) {
                val t = (need / segment).coerceIn(0f, 1f)
                val point = start + (end - start) * t
                result.add(point)
                start = point
                segment -= need
                carried = 0f
            } else {
                carried += segment
                break
            }
        }
        if (result.size >= limit) break
    }
    val last = points.last()
    if (result.size < limit && result.last() != last) result.add(last)
    return result
}

/** 拖尾宽度沿路径的锥形系数：头部 1，尾部 0。 */
internal fun trailWidthAt(progress: Float): Float {
    val t = (1f - progress).coerceIn(0f, 1f)
    return t * t
}

/** 拖尾透明度沿路径的渐隐系数：头部 1，尾部 0。 */
internal fun trailAlphaAt(progress: Float): Float = (1f - progress).coerceIn(0f, 1f)

/** 基准长度乘用户倍率，并夹进可调区间。 */
internal fun scaledTrailLength(
    baseMaxLengthPx: Float,
    scale: Float,
): Float {
    if (baseMaxLengthPx <= 0f) return 0f
    return baseMaxLengthPx * scale.coerceIn(TrailMinLengthScale, TrailMaxLengthScale)
}

private const val TrailFullSpeedPxPerSecond = 700f
private const val TrailMinSpeedScale = 0.10f
private const val TrailStopTimeConstantSeconds = 0.08f
private const val TrailStopEpsilonPx = 0.8f
private const val TrailSpeedSmoothingMs = 70f
private const val TrailSpeedSmoothingSeconds = 0.08f
private const val TrailSmoothIterations = 2
private const val TrailMinLengthScale = 0.5f
private const val TrailMaxLengthScale = 2.5f
