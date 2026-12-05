package hunoia.luno.runtime.floatball

import kotlin.math.hypot

/**
 * 收起球「拖到底部删除」目标的纯几何。
 *
 * 目标固定在屏幕底部正中：一个圆形容器 + 内部一个 X。命中按「圆心距离 ≤ 半径 × 容差」
 * 判定——容差比视觉半径略大，手指落在图标边缘附近也算命中。纯函数，方便 JVM 单测。
 */
internal object CapsuleDismissTarget {

    /** 视觉直径（dp）。 */
    const val SIZE_DP = 64f

    /** 目标圆心到底边的距离（dp）：避开手势条 / 导航栏。 */
    const val BOTTOM_MARGIN_DP = 56f

    /** 命中容差：半径 × 该系数（手指粗糙，给一点余量）。 */
    const val HIT_SLOP = 1.25f

    fun diameterPx(density: Float): Float = SIZE_DP * density

    fun radiusPx(density: Float): Float = diameterPx(density) / 2f

    /** 目标圆心（px，屏幕坐标）。 */
    fun centerX(screenWidthPx: Int): Float = screenWidthPx / 2f

    fun centerY(screenHeightPx: Int, density: Float): Float = screenHeightPx - (BOTTOM_MARGIN_DP * density) - radiusPx(density)

    /** 拖动中的球心是否落在目标上。 */
    fun contains(
        x: Float,
        y: Float,
        screenWidthPx: Int,
        screenHeightPx: Int,
        density: Float,
    ): Boolean {
        if (x.isNaN() || y.isNaN()) return false
        val dx = x - centerX(screenWidthPx)
        val dy = y - centerY(screenHeightPx, density)
        val limit = radiusPx(density) * HIT_SLOP
        return hypot(dx, dy) <= limit
    }
}
