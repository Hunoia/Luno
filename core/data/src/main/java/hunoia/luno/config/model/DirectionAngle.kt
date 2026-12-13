package hunoia.luno.config.model.data

import androidx.compose.ui.geometry.Offset
import hunoia.luno.config.model.directionSlotOfNormalized
import hunoia.luno.config.model.evenBoundaries
import hunoia.luno.config.model.sectorCenterAngle
import hunoia.luno.config.model.sectorCenterDegrees
import hunoia.luno.config.model.zeroWidthSlots
import kotlin.math.PI
import kotlin.math.atan2

/**
 * 方向角度布局里依赖 Compose 坐标的那一半（[DirectionLayout] 接口 + 屏幕坐标 → 扇区）。
 * 纯布局数学（等分、扇区宽度、中心角、镜像、拖边界）在 `:core:domain` 的 `DirectionLayoutMath.kt`。
 */
interface DirectionLayout {
    val boundaries: List<Float>

    val count: Int get() = boundaries.size

    fun directionOf(offset: Offset): Int = directionSlotOf(boundaries, offset)

    fun slotCenterDegrees(index: Int): Float = sectorCenterDegrees(boundaries, index)

    fun zeroWidthSlots(): Set<Int> = zeroWidthSlots(boundaries)

    /** 改方向数后的边界；数量不变时返回原列表（调用方据此返回自身）。 */
    fun boundariesWithCount(count: Int): List<Float> {
        if (count == boundaries.size) return boundaries
        val anchor = sectorCenterAngle(boundaries, 0)
        return evenBoundaries(count, anchor - 0.5f / count)
    }
}

/** 命中扇区序号。N=1 时不区分方向，恒返回 0。 */
fun directionSlotOf(boundaries: List<Float>, offset: Offset): Int {
    if (boundaries.size <= 1) return 0
    return directionSlotOfNormalized(boundaries, normalizedAngle(offset))
}

/** 归一化角度（[0,1)，0 = 正右、逆时针为正）：[center] 为旋转中心，缺省屏幕原点。 */
fun normalizedAngle(offset: Offset): Float = normalizedAngle(offset, Offset.Zero)

fun normalizedAngle(offset: Offset, center: Offset): Float {
    val angle = atan2(-(offset.y - center.y).toDouble(), (offset.x - center.x).toDouble())
    var norm = (angle / (2 * PI)).toFloat()
    if (norm < 0f) norm += 1f
    return norm
}
