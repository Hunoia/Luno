package hunoia.luno.runtime.floatball

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import hunoia.luno.bridge.ui.changeSnapshot
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.ui.theme.MotionFamily
import hunoia.luno.ui.theme.motionMillis
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** 窗口落位的归一化坐标 + 停靠侧。 */
internal data class TempFloatPlacement(
    val x: Float,
    val y: Float,
    val peek: Int,
)

/**
 * 可停靠 / 拖动 / 四角缩放 / 捏合的固定尺寸临时悬浮窗（剪贴板悬浮窗、当前界面悬浮窗）
 * 的配置适配：两者设置模型字段一致，只是类型与常量分属各自配置。
 */
internal interface PinnedFloatSpec<S : Any> {
    val surfaceId: String
    val peekNone: Int
    val peekLeft: Int
    val peekRight: Int
    val peekWidthDp: Float
    val widthRange: ClosedFloatingPointRange<Float>
    val heightRange: ClosedFloatingPointRange<Float>

    fun widthDp(settings: S): Float

    fun heightDp(settings: S): Float

    fun coerced(settings: S): S

    fun withSize(
        settings: S,
        widthDp: Float,
        heightDp: Float,
    ): S

    fun placement(
        settings: S,
        landscape: Boolean,
    ): TempFloatPlacement

    fun withPlacement(
        settings: S,
        landscape: Boolean,
        placement: TempFloatPlacement,
    ): S
}

/**
 * 可停靠临时悬浮窗共享实现：同一套窗口 flags、停靠几何、拖动 / 四角缩放 / 捏合
 * 与边缘停靠结算（ui-guidelines §4.6）。子类只提供配置适配与卡片内容。
 */
internal abstract class PinnedTempFloatWindow<S : Any>(
    context: Context,
    initialSettings: S,
    protected val spec: PinnedFloatSpec<S>,
) : TempFloatWindow<S>(context, initialSettings) {

    override val surfaceId: String
        get() = spec.surfaceId

    /** 停靠侧：0 正常 / -1 左缘 / 1 右缘。停靠时窗口被推出屏幕，只留一段可见。 */
    protected val peekState = mutableIntStateOf(spec.peekNone)

    /** 底部动作条是否展开：点卡片切换，拖动 / 缩放起手即收。 */
    protected val barState = mutableStateOf(false)

    private var positionAnimator: ValueAnimator? = null

    @SuppressLint("RtlHardcoded")
    override fun layoutParams(): WindowManager.LayoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            // 停靠要把窗口挪到屏幕外，没有这个 flag 负坐标会被系统夹回屏内。
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        width = widthPx()
        height = heightPx()
        gravity = Gravity.LEFT or Gravity.TOP
        alpha = 1f
        val placement = spec.placement(settings, isLandscape)
        val (screenW, screenH) = screenBounds()
        val maxX = max(0, screenW - width)
        val maxY = max(0, screenH - height)
        x = if (placement.peek != spec.peekNone) {
            peekX(placement.peek, screenW, width)
        } else {
            (placement.x * maxX).roundToInt().coerceIn(0, maxX)
        }
        y = (placement.y * maxY).roundToInt().coerceIn(0, maxY)
    }

    override fun onShowStarted() {
        barState.value = false
    }

    override fun onWindowAlreadyShown() {
        applyGeometry()
    }

    override fun onWindowReady(v: FrameLayout) {
        applyGeometry()
        // 停靠态本来就只露一条，缩放进出等于把它挤成一条缝，直接静态呈现。
        if (peekState.intValue == spec.peekNone) playIntro(v)
    }

    override fun onWindowReset() {
        peekState.intValue = spec.peekNone
        barState.value = false
        positionAnimator?.cancel()
        positionAnimator = null
    }

    override fun onConfigurationChanged() {
        if (attached) applyGeometry()
    }

    /** 设置变化落库回调：宿主据此持久化。 */
    protected open fun onSettingsPersisted(settings: S) {}

    // ---- 几何 ----

    private fun peekPx(): Int = dp2px(spec.peekWidthDp)

    private fun widthPx(): Int = dp2px(spec.widthDp(settings))

    private fun heightPx(): Int = dp2px(spec.heightDp(settings))

    private fun peekX(
        side: Int,
        screenW: Int,
        width: Int,
    ): Int = when (side) {
        spec.peekLeft -> -(width - peekPx())
        spec.peekRight -> screenW - peekPx()
        else -> 0
    }

    private fun normalizeX(
        x: Int,
        maxX: Int,
    ): Float = if (maxX <= 0) 0f else (x.toFloat() / maxX).coerceIn(0f, 1f)

    private fun normalizeY(
        y: Int,
        maxY: Int,
    ): Float = if (maxY <= 0) 0f else (y.toFloat() / maxY).coerceIn(0f, 1f)

    private fun persistPlacement(
        x: Int,
        y: Int,
        maxX: Int,
        maxY: Int,
        peek: Int,
    ) {
        settings = spec.withPlacement(
            settings = settings,
            landscape = isLandscape,
            placement = TempFloatPlacement(
                x = normalizeX(x, maxX),
                y = normalizeY(y, maxY),
                peek = peek,
            ),
        )
        onSettingsPersisted(settings)
    }

    /**
     * 按设置落位并（可选）动画到目标。停靠侧只在设置里表达，窗口坐标由它派生：
     * 停靠左 = 左边移出屏外只留 peek 宽度，停靠右对称。
     */
    protected fun applyGeometry(animate: Boolean = false) {
        val v = root ?: return
        if (v.width <= 0 || v.height <= 0) {
            if (v.isAttachedToWindow) v.post { applyGeometry(animate) }
            return
        }
        val (screenW, screenH) = screenBounds()
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        lp.width = widthPx()
        lp.height = heightPx()
        val maxX = max(0, screenW - lp.width)
        val maxY = max(0, screenH - lp.height)
        val placement = spec.placement(settings, isLandscape)
        peekState.intValue = placement.peek
        val targetX = if (placement.peek != spec.peekNone) {
            peekX(placement.peek, screenW, lp.width)
        } else {
            (placement.x * maxX).roundToInt().coerceIn(0, maxX)
        }
        val targetY = (placement.y * maxY).roundToInt().coerceIn(0, maxY)
        if (animate) {
            animatePosition(v, lp, targetX, targetY)
        } else {
            lp.x = targetX
            lp.y = targetY
            wm.safeUpdateViewLayout(v, lp)
        }
    }

    private fun animatePosition(
        v: View,
        lp: WindowManager.LayoutParams,
        toX: Int,
        toY: Int,
    ) {
        positionAnimator?.cancel()
        val fromX = lp.x
        val fromY = lp.y
        if (fromX == toX && fromY == toY) {
            wm.safeUpdateViewLayout(v, lp)
            return
        }
        positionAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = motionMillis(MotionFamily.FloatingSnap).toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedFraction
                lp.x = (fromX + (toX - fromX) * f).roundToInt()
                lp.y = (fromY + (toY - fromY) * f).roundToInt()
                wm.safeUpdateViewLayout(v, lp)
            }
            start()
        }
    }

    // ---- 点按 / 停靠 ----

    protected fun handleTap() {
        if (peekState.intValue != spec.peekNone) {
            restoreFromPeek()
            return
        }
        barState.value = !barState.value
    }

    private fun restoreFromPeek() {
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val (screenW, screenH) = screenBounds()
        val maxX = max(0, screenW - lp.width)
        val maxY = max(0, screenH - lp.height)
        val x = if (peekState.intValue == spec.peekRight) maxX else 0
        persistPlacement(x, lp.y.coerceIn(0, maxY), maxX, maxY, spec.peekNone)
        applyGeometry(animate = true)
    }

    // ---- 拖动（绝对定位，避免窗口跟手后的局部坐标反馈抖动） ----

    private var dragStartX = 0
    private var dragStartY = 0
    private var dragStartScreen: Offset? = null
    private var dragScreenW = 0
    private var dragScreenH = 0

    protected fun beginMove(screen: Offset) {
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        barState.value = false
        // 停靠态起手拖动：先把卡片拉回屏内再跟手，否则手指拖半天窗口还在屏外。
        if (peekState.intValue != spec.peekNone) {
            val (screenW, screenH) = screenBounds()
            val maxX = max(0, screenW - lp.width)
            val maxY = max(0, screenH - lp.height)
            lp.x = if (peekState.intValue == spec.peekRight) maxX else 0
            lp.y = lp.y.coerceIn(0, maxY)
            peekState.intValue = spec.peekNone
            wm.safeUpdateViewLayout(v, lp)
        }
        positionAnimator?.cancel()
        positionAnimator = null
        dragStartX = lp.x
        dragStartY = lp.y
        dragStartScreen = screen
        // 每帧查 currentWindowMetrics 会拖慢跟手；起点缓存一次屏宽高即可。
        val (w, h) = screenBounds()
        dragScreenW = w
        dragScreenH = h
    }

    protected fun moveTo(screen: Offset) {
        val start = dragStartScreen ?: return
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val dx = (screen.x - start.x).roundToInt()
        val dy = (screen.y - start.y).roundToInt()
        val before = lp.changeSnapshot()
        lp.x = (dragStartX + dx).coerceIn(0, max(0, dragScreenW - lp.width))
        lp.y = (dragStartY + dy).coerceIn(0, max(0, dragScreenH - lp.height))
        // 手指原地抖动时 x/y 不变：跳过这笔跨进程调用（拖动是每帧一次）。
        if (lp.changeSnapshot().contentEquals(before)) return
        wm.safeUpdateViewLayout(v, lp)
    }

    /** 松手结算：贴近左右边缘就停靠（移出屏外只留可见段），否则就地保存位置。 */
    protected fun finishMove() {
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val (screenW, screenH) = screenBounds()
        val maxX = max(0, screenW - lp.width)
        val maxY = max(0, screenH - lp.height)
        val snap = dp2px(SNAP_DP)
        val peek = when {
            lp.x <= snap -> spec.peekLeft
            maxX - lp.x <= snap -> spec.peekRight
            else -> spec.peekNone
        }
        val visibleX = when (peek) {
            spec.peekLeft -> 0
            spec.peekRight -> maxX
            else -> lp.x.coerceIn(0, maxX)
        }
        persistPlacement(visibleX, lp.y.coerceIn(0, maxY), maxX, maxY, peek)
        applyGeometry(animate = true)
    }

    // ---- 四角缩放 ----

    private var resizeStartW = 0
    private var resizeStartH = 0
    private var resizeStartX = 0
    private var resizeStartY = 0
    private var resizeStartScreen: Offset? = null

    protected fun beginResize(
        corner: Int,
        screen: Offset,
    ) {
        val lp = root?.layoutParams as? WindowManager.LayoutParams ?: return
        barState.value = false
        resizeStartW = lp.width
        resizeStartH = lp.height
        resizeStartX = lp.x
        resizeStartY = lp.y
        resizeStartScreen = screen
    }

    protected fun resizeTo(
        corner: Int,
        screen: Offset,
    ) {
        val start = resizeStartScreen ?: return
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val (screenW, screenH) = screenBounds()
        val dx = (screen.x - start.x).roundToInt()
        val dy = (screen.y - start.y).roundToInt()
        val (minW, minH) = minSizePx()
        val maxW = screenW.coerceAtLeast(minW)
        val maxH = screenH.coerceAtLeast(minH)

        var w = resizeStartW
        var h = resizeStartH
        var x = resizeStartX
        var y = resizeStartY
        when (corner) {
            CORNER_TL -> {
                w -= dx
                h -= dy
                x += dx
                y += dy
            }

            CORNER_TR -> {
                w += dx
                h -= dy
                y += dy
            }

            CORNER_BL -> {
                w -= dx
                h += dy
                x += dx
            }

            else -> {
                w += dx
                h += dy
            }
        }
        w = w.coerceIn(minW, maxW)
        h = h.coerceIn(minH, maxH)
        // 左上 / 左侧拖拽时保持对角固定：尺寸被夹取后，位置跟着修正。
        if (corner == CORNER_TL || corner == CORNER_BL) {
            x = resizeStartX + (resizeStartW - w)
        }
        if (corner == CORNER_TL || corner == CORNER_TR) {
            y = resizeStartY + (resizeStartH - h)
        }
        val before = lp.changeSnapshot()
        lp.x = x.coerceIn(0, max(0, screenW - w))
        lp.y = y.coerceIn(0, max(0, screenH - h))
        lp.width = w
        lp.height = h
        // 尺寸被夹到上下限后不再变化：跳过这笔跨进程调用（拖动是每帧一次）。
        if (lp.changeSnapshot().contentEquals(before)) return
        settings = spec.withSize(settings, px2dp(w), px2dp(h))
        wm.safeUpdateViewLayout(v, lp)
    }

    protected fun finishResize() {
        settings = spec.coerced(settings)
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        val (screenW, screenH) = screenBounds()
        val maxX = max(0, screenW - lp.width)
        val maxY = max(0, screenH - lp.height)
        persistPlacement(
            x = lp.x.coerceIn(0, maxX),
            y = lp.y.coerceIn(0, maxY),
            maxX = maxX,
            maxY = maxY,
            peek = spec.peekNone,
        )
    }

    protected fun applyScale(zoom: Float) {
        val nextW = spec.widthDp(settings) * zoom
        val nextH = spec.heightDp(settings) * zoom
        if (abs(nextW - spec.widthDp(settings)) < MIN_SCALE_STEP_DP &&
            abs(nextH - spec.heightDp(settings)) < MIN_SCALE_STEP_DP
        ) {
            return
        }
        settings = spec.withSize(
            settings = settings,
            widthDp = nextW.coerceIn(spec.widthRange.start, spec.widthRange.endInclusive),
            heightDp = nextH.coerceIn(spec.heightRange.start, spec.heightRange.endInclusive),
        )
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        lp.width = widthPx()
        lp.height = heightPx()
        val (screenW, screenH) = screenBounds()
        lp.x = lp.x.coerceIn(0, max(0, screenW - lp.width))
        lp.y = lp.y.coerceIn(0, max(0, screenH - lp.height))
        wm.safeUpdateViewLayout(v, lp)
    }

    private fun minSizePx(): Pair<Int, Int> = dp2px(spec.widthRange.start) to dp2px(spec.heightRange.start)

    private fun px2dp(px: Int): Float = px / density

    private companion object {
        const val SNAP_DP = 24f

        /** 捏合时小于这个量不改尺寸：事件比帧密，逐帧改窗口会抖。 */
        const val MIN_SCALE_STEP_DP = 0.35f
    }
}
