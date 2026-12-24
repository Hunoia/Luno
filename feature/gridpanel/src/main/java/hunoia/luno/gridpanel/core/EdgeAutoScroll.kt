package hunoia.luno.gridpanel.core

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 拖拽到可视区上下沿时的自动滚动：按越界深度定速；消费量要回写坐标系，
 * 否则手指不动时目标格不动、抬手 glide 差半格；到底保活（消费为 0 时 delay
 * 而非 break），再滑要立刻响应。重启判据只有 (ScrollState, 方向, 页)，
 * 同向按住不重启协程，深度变化只更新步长。
 */
@Stable
class EdgeAutoScroll(
    private val scope: CoroutineScope,
    private val state: GridPanelState,
    private val bandPx: Float,
    private val maxStepPx: Float,
) {
    private var job: Job? = null
    private var target: ScrollState? = null
    private var direction = 0
    private var page = -1
    private var currentStep = 0f

    /**
     * [pointerY] 是手指在可视区坐标里的 y（内容坐标先减去 scroll.value）。
     * 每帧都要调用（含位移为零的帧），否则按住不动时边缘滚动会停。
     */
    fun update(scroll: ScrollState, pointerY: Float, pageIndex: Int) {
        val viewport = scroll.viewportSize
        if (viewport <= 0 || bandPx <= 0f) {
            stop()
            return
        }
        val signed = edgeScrollAt(viewport.toFloat(), pointerY, bandPx)
        if (signed == null) {
            stop()
            return
        }
        val dir = if (signed < 0f) -1 else 1
        currentStep = maxStepPx * kotlin.math.abs(signed)
        if (target === scroll && direction == dir && page == pageIndex) return
        job?.cancel()
        target = scroll
        direction = dir
        page = pageIndex
        job = scope.launch {
            while (true) {
                // dispatchRawDelta 正好返回实际消费量（被 0..maxValue 夹过后的值）。
                val consumed = scroll.dispatchRawDelta(direction * currentStep)
                // 到底/到顶：保活等待（消费为 0 时 delay 而非退出），拖拽把内容推高后
                // 底边重新可滚时同向按住也能立刻恢复；手指离开 band 时 update() 会 stop()。
                if (consumed == 0f) {
                    delay(16L)
                    continue
                }
                state.onAutoScroll(Offset(0f, consumed))
                // 每帧都要让出：dispatchRawDelta 是同步的，否则 while 会以协程调度
                // 速度把内容一口气滚到底。
                delay(16L)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        target = null
        direction = 0
        page = -1
        currentStep = 0f
    }
}

/**
 * 边缘自动滚动的力道：负 = 向上，正 = 向下，null = 不在边缘。
 *
 * 带宽按可视高收窄到 **45%**：面板缩到只容一行时（viewport < 2×band）上下两条带会
 * 叠在一起，`pointerY < band` 永远先命中上滚，于是拖到底部也只能往上滚，底部两行
 * 永远拖不到。收窄后始终留出 10% 可视高的不滚死区。
 */
internal fun edgeScrollAt(viewport: Float, pointerY: Float, bandPx: Float): Float? {
    if (viewport <= 0f || bandPx <= 0f) return null
    val band = minOf(bandPx, viewport * 0.45f)
    val depth = when {
        pointerY < band -> (band - pointerY) / band
        pointerY > viewport - band -> (pointerY - (viewport - band)) / band
        else -> return null
    }
    val strength = depth.coerceIn(0.25f, 1f)
    return if (pointerY < band) -strength else strength
}
