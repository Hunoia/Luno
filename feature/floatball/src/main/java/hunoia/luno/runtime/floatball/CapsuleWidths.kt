package hunoia.luno.runtime.floatball

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 胶囊窗口宽度的唯一口径（纯函数，可 JVM 单测）。
 *
 * 窗口宽 = 画面宽 + 中侧余量（展开态 = 辉光出血 16dp，不含横滑橡皮筋——72dp 橡皮筋
 * 只钳行位移，行在内容区内被裁、窗口边缘用不到它）。内容宽的上限
 * **必须先扣掉这份余量和一条屏缘留白**：否则内容按「屏宽 × 比例」算完，窗口再叠加余量，
 * 窗口就会越出屏幕（贴边侧内容被裁、另一侧的透明像素仍在吃触摸）。
 *
 * 半屏比例那类硬编码上限已改成**用户可调的最大宽度**（dp，按来源各一份）：内容短仍贴内容，
 * 超过上限才省略 / 滚动；上限本身仍受「屏宽 − 余量 − 留白」这条硬上限夹取。
 * 窗口宽最后还要在 [BallCapsuleWindow.applyCapsuleGeometry] 末端再夹一次，兜住
 * 旧屏宽遗留、相位中间值与 ROM 上报偏差。
 */
internal object CapsuleWidths {

    /** 屏缘留白（px）：窗口最外沿与物理屏边之间至少留这么多。 */
    fun edgeInsetPx(density: Float): Int = (EdgeInsetDp * density).roundToInt()

    /** 画面（内容）宽的硬上限：再叠加 [centerMarginPx] 也不越屏。 */
    fun maxSurfaceWidthPx(screenWidthPx: Int, centerMarginPx: Int, edgeInsetPx: Int): Int = (screenWidthPx - centerMarginPx - edgeInsetPx).coerceAtLeast(1)

    /**
     * 内容宽上限 = min(用户设置的**最大宽度**, 屏宽 − 中侧余量 − 屏缘留白)。
     *
     * 用户上限是「上限」不是固定宽：内容短就贴内容，超过才省略 / 滚动；窄屏由硬上限兜底。
     */
    fun cappedSurfaceWidthPx(
        screenWidthPx: Int,
        centerMarginPx: Int,
        edgeInsetPx: Int,
        capPx: Int,
    ): Int = minOf(capPx, maxSurfaceWidthPx(screenWidthPx, centerMarginPx, edgeInsetPx)).coerceAtLeast(1)

    /** 窗口宽 = 画面 + 中侧余量，末端硬夹在屏宽内。返回 > 0。 */
    fun windowWidthPx(surfaceWidthPx: Int, innerMarginPx: Int, screenWidthPx: Int): Int {
        val screen = screenWidthPx.coerceAtLeast(1)
        return (surfaceWidthPx + innerMarginPx).coerceIn(1, screen)
    }

    /**
     * 通知 / 分组胶囊的画面（内容）宽：各行目标宽（整行含图标 / 内距）取最长，
     * 但不得窄于收起圆直径（短文案比球还小会像「缩了一下」）。
     *
     * 分组后 [rowWidthsPx] 传的是**投影行**的目标宽（组头按「N 条」计、展开后含成员），
     * 因此窗口宽会随分组折叠 / 展开跟着收放，不再停留在折叠前的单条正文宽。
     */
    fun notificationSurfaceWidthPx(rowWidthsPx: List<Int>, rowHeightPx: Int): Int = max(rowHeightPx, rowWidthsPx.maxOrNull() ?: 0)

    /**
     * 单行目标宽：内容宽（文本自然宽）先夹到「整行上限 − 装饰宽」，再加回图标 / 间距 / 内距。
     * 分组行头与通知行共用同一口径，保证行宽与窗口宽收敛到同一个值、不越上限。
     */
    fun cappedRowWidthPx(contentWidthPx: Int, decorationPx: Int, maxRowWidthPx: Int): Int {
        val maxContent = (maxRowWidthPx - decorationPx).coerceAtLeast(0)
        return contentWidthPx.coerceAtMost(maxContent) + decorationPx
    }

    /** 屏缘留白（dp）。 */
    const val EdgeInsetDp = 16f
}
