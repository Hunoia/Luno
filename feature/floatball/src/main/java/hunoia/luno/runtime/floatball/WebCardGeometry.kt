package hunoia.luno.runtime.floatball

import hunoia.luno.config.model.WebCardPlacement
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 当前可见系统栏占用的屏边（px）：卡片顶栏 / 底边不得压进去。 */
internal data class WebCardSafeArea(
    val top: Int = 0,
    val bottom: Int = 0,
)

/** 卡片在屏幕绝对坐标中的矩形（px）。 */
internal data class WebCardFrame(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * 搜索小窗的纯几何：居中 / 恢复归一化位置 / 安全区夹取 / 键盘让位。
 * 窗口类只负责把结果写进 LP，不在这里掺 WindowManager。
 */
internal object WebCardGeometry {

    fun center(
        screenWidth: Int,
        screenHeight: Int,
        width: Int,
        height: Int,
        safeArea: WebCardSafeArea,
    ): WebCardFrame {
        val size = clampedSize(screenWidth, screenHeight, width, height, safeArea)
        val maxX = max(0, screenWidth - size.first)
        val maxY = max(0, usableHeight(screenHeight, safeArea) - size.second)
        return WebCardFrame(
            x = (maxX / 2f).roundToInt(),
            y = safeArea.top + (maxY / 2f).roundToInt(),
            width = size.first,
            height = size.second,
        )
    }

    /** 按横竖屏保存的归一化位置恢复；首次默认 0.5 / 0.5 = 居中。 */
    fun restore(
        screenWidth: Int,
        screenHeight: Int,
        width: Int,
        height: Int,
        placement: WebCardPlacement,
        safeArea: WebCardSafeArea,
    ): WebCardFrame {
        val size = clampedSize(screenWidth, screenHeight, width, height, safeArea)
        val maxX = max(0, screenWidth - size.first)
        val maxY = max(0, usableHeight(screenHeight, safeArea) - size.second)
        val x = (placement.x.coerceIn(0f, 1f) * maxX).roundToInt().coerceIn(0, maxX)
        val y = safeArea.top + (placement.y.coerceIn(0f, 1f) * maxY).roundToInt().coerceIn(0, maxY)
        return WebCardFrame(x, y, size.first, size.second)
    }

    /** 屏幕变小 / 系统栏显隐后把窗口夹回可用区域。 */
    fun clamp(
        frame: WebCardFrame,
        screenWidth: Int,
        screenHeight: Int,
        safeArea: WebCardSafeArea,
    ): WebCardFrame {
        val size = clampedSize(screenWidth, screenHeight, frame.width, frame.height, safeArea)
        val maxX = max(0, screenWidth - size.first)
        val maxY = max(0, usableHeight(screenHeight, safeArea) - size.second)
        val maxYTop = safeArea.top + maxY
        return WebCardFrame(
            x = frame.x.coerceIn(0, maxX),
            y = frame.y.coerceIn(safeArea.top, maxYTop),
            width = size.first,
            height = size.second,
        )
    }

    /** 拖动松手后回写当前方向的位置；窗口贴满屏宽 / 高时归一化锚点无意义，记居中。 */
    fun placement(
        frame: WebCardFrame,
        screenWidth: Int,
        screenHeight: Int,
        safeArea: WebCardSafeArea,
    ): WebCardPlacement {
        val maxX = max(0, screenWidth - frame.width)
        val maxY = max(0, usableHeight(screenHeight, safeArea) - frame.height)
        return WebCardPlacement(
            x = if (maxX > 0) (frame.x.toFloat() / maxX).coerceIn(0f, 1f) else 0.5f,
            y = if (maxY > 0) ((frame.y - safeArea.top).toFloat() / maxY).coerceIn(0f, 1f) else 0.5f,
        )
    }

    /**
     * 键盘弹出时把卡片压到键盘上方：
     * - 卡片能整体放下就只上移；
     * - 可用高度比卡片还矮才临时压缩高度，键盘收起后由调用方恢复原 frame。
     */
    fun fitAboveIme(
        frame: WebCardFrame,
        imeBottom: Int,
        screenWidth: Int,
        screenHeight: Int,
        safeArea: WebCardSafeArea,
    ): WebCardFrame {
        if (imeBottom <= 0) return frame
        val keyboardTop = screenHeight - imeBottom
        val bottomLimit = min(screenHeight - safeArea.bottom, keyboardTop)
        val usable = max(0, bottomLimit - safeArea.top)
        if (usable <= 0) return frame
        val width = frame.width.coerceIn(1, max(1, screenWidth))
        val height = frame.height.coerceAtMost(usable).coerceAtLeast(1)
        val maxX = max(0, screenWidth - width)
        val maxY = max(0, usable - height)
        return WebCardFrame(
            x = frame.x.coerceIn(0, maxX),
            y = frame.y.coerceIn(safeArea.top, safeArea.top + maxY),
            width = width,
            height = height,
        )
    }

    /**
     * 拖动松手后左右边缘轻吸附：离屏边 [thresholdPx] 以内就贴边，其余保持原位。
     * 只吸附水平——垂直吸附会让卡片压到状态栏 / 导航栏附近，交给安全区夹取即可。
     */
    fun snapToEdges(
        frame: WebCardFrame,
        screenWidth: Int,
        thresholdPx: Int,
    ): WebCardFrame {
        if (thresholdPx <= 0) return frame
        val maxX = max(0, screenWidth - frame.width)
        val x = when {
            frame.x <= thresholdPx -> 0
            frame.x >= maxX - thresholdPx -> maxX
            else -> frame.x
        }
        return frame.copy(x = x)
    }

    private fun clampedSize(
        screenWidth: Int,
        screenHeight: Int,
        width: Int,
        height: Int,
        safeArea: WebCardSafeArea,
    ): Pair<Int, Int> {
        val usable = usableHeight(screenHeight, safeArea).coerceAtLeast(1)
        return width.coerceIn(1, max(1, screenWidth)) to height.coerceIn(1, usable)
    }

    private fun usableHeight(screenHeight: Int, safeArea: WebCardSafeArea): Int = max(0, screenHeight - safeArea.top - safeArea.bottom)
}
