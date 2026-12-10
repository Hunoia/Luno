package hunoia.luno.runtime.pointer

import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import hunoia.luno.bridge.ui.applyOverlayViewTreeOwners
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.windowManager
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.ui.component.PointerCursor
import hunoia.luno.ui.theme.MotionRipple
import hunoia.luno.ui.theme.SideGestureTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 点击脉冲小窗：指针会话收尾时全屏指针窗 / 主 overlay 会立刻拆掉，
 * 埋在那里的涟漪根本来不及显示。这里用独立、非触摸的小窗补一次点击反馈，
 * 既能看到涟漪，又不会挡住紧接着的无障碍点击。
 *
 * 只画脉冲（`pulseOnly`），不重复画光标本体。
 */
class PointerPulseOverlay(
    private val host: PointerOverlayHost,
    private val scope: CoroutineScope,
) {
    private var view: View? = null
    private var dismissGeneration = 0

    fun show(
        x: Float,
        y: Float,
        settings: GestureSettings.Pointer,
    ) {
        dismiss()
        val sizePx = pulseWindowSizePx(settings)
        val left = (x - sizePx / 2f).toInt()
        val top = (y - sizePx / 2f).toInt()
        val composeView = ComposeView(host.context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            applyOverlayViewTreeOwners(host)
            setContent {
                SideGestureTheme {
                    PointerCursor(
                        position = Offset(sizePx / 2f, sizePx / 2f),
                        settings = settings,
                        clickPulseKey = 1,
                        trailEnabled = false,
                        pulseOnly = true,
                    )
                }
            }
        }
        val lp = WindowManager.LayoutParams().apply {
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            format = PixelFormat.RGBA_8888
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            width = sizePx
            height = sizePx
            gravity = Gravity.START or Gravity.TOP
        }
        lp.x = left
        lp.y = top
        if (!host.context.windowManager().safeAddView(composeView, lp)) return
        view = composeView
        val generation = ++dismissGeneration
        // 涟漪时长 + 余量：等动画跑完再拆窗。
        scope.launch {
            delay(MotionRipple.toLong() + 80L)
            if (generation == dismissGeneration) dismiss()
        }
    }

    fun dismiss() {
        dismissGeneration += 1
        val current = view ?: return
        view = null
        host.context.removeWindow(current)
    }

    /** 小窗边长：覆盖涟漪最大扩散半径并留呼吸空间。 */
    private fun pulseWindowSizePx(settings: GestureSettings.Pointer): Int {
        // 涟漪最大扩散到约 4×半径 = 2×光标尺寸，窗口半边长需再大一圈。
        val dp = settings.cursorSizeDp * 5 + 48
        return with(host.context.resources.displayMetrics) { (dp * density).toInt() }
    }
}
