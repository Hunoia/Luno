package hunoia.luno.runtime.floatball

import kotlin.math.roundToInt

/**
 * 收起圆（胶囊相位 0）的纯几何：落点 / 拖动 / 键盘让位 / 贴边外移的坐标推算。
 *
 * 从 `BallCapsuleWindow` 抽出。原先这些算式夹在窗口方法里、直接读实例字段与 `DensityProvider`，
 * 无法脱离窗口验证；收成纯函数后可用固定屏尺寸与安全区做数值断言（`CapsuleGeometryTest`）。
 * 只做坐标换算，不碰窗口 / 视图；像素取整与夹取口径与原实现逐行一致。
 */
internal object CapsuleGeometry {

    /** 收起圆显示的顶边：落点基准 − 键盘抬升，再夹进安全区上下界。 */
    fun collapsedTopPx(baseTopPx: Float, imeLiftPx: Float, bounds: BallBounds): Int = (baseTopPx - imeLiftPx).roundToInt()
        .coerceIn(bounds.minY.roundToInt(), bounds.maxY.roundToInt())

    /** 常态（未拖动）收起圆的左边：贴边侧让出贴边缓动外移量。 */
    fun collapsedLeftPx(screenWidthPx: Int, size: Int, sideRight: Boolean, edgeOffsetPx: Float): Int {
        val travel = edgeOffsetPx.roundToInt()
        return if (sideRight) screenWidthPx - size - travel else travel
    }

    /** 拖动中收起圆的左边：圆心 − 半径，夹进水平可落范围。 */
    fun dragLeftPx(dragCenterX: Float, size: Int, bounds: BallBounds): Int = (dragCenterX - size / 2f).roundToInt()
        .coerceIn(bounds.minX.roundToInt(), bounds.maxX.roundToInt())

    /** 拖动中收起圆的顶边：圆心 − 半径，夹进安全区上下界。 */
    fun dragTopPx(dragCenterY: Float, size: Int, bounds: BallBounds): Int = (dragCenterY - size / 2f).roundToInt()
        .coerceIn(bounds.minY.roundToInt(), bounds.maxY.roundToInt())

    /** 拖过屏幕中线就换边：右半屏贴右、左半屏贴左。 */
    fun sideRightForCenter(dragCenterX: Float, screenWidthPx: Int): Boolean = dragCenterX >= screenWidthPx / 2f
}
