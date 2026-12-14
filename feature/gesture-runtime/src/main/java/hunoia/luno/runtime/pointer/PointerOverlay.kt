package hunoia.luno.runtime.pointer

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.bridge.ui.applyOverlayViewTreeOwners
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.bridge.ui.windowManager
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.ui.component.PointerCursor
import hunoia.luno.ui.theme.MotionFamily
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.ui.theme.motionMillis

/** 指针窗口宿主：由无障碍服务实现（成员全部来自 [hunoia.luno.runtime.gesture.GestureHost]）。 */
interface PointerOverlayHost :
    androidx.lifecycle.LifecycleOwner,
    androidx.lifecycle.ViewModelStoreOwner,
    androidx.savedstate.SavedStateRegistryOwner {
    val context: Context
}

/**
 * 全屏指针窗口（滑动触发/面板点选/悬浮球路径）：窗口自己收触摸，拖动映射给光标，
 * UP 时在光标落点回调一次点击然后关闭。
 */
class PointerOverlay(private val host: PointerOverlayHost) {
    private var overlayView: View? = null
    private var lastTouch = Offset.Unspecified
    private var lastTouchTime = 0L
    private var clickPulseKey = 0

    fun show(
        settings: GestureSettings.Pointer,
        onPointerAction: (Int, Int) -> Unit,
        onDismiss: () -> Unit,
    ) {
        closeImmediately()
        val wm = host.context.windowManager()
        // 跟随时先不画：首次 ACTION_DOWN 才是触发点，先闪一个初始位置会误导。
        val cursorPosition = mutableStateOf<Offset?>(
            if (settings.followTrigger) null else pointerInitialPosition(settings),
        )
        val clickPulse = mutableIntStateOf(clickPulseKey)
        val composeView = ComposeView(host.context).apply {
            setBackgroundColor(Color.TRANSPARENT)
            applyOverlayViewTreeOwners(host)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val down = Offset(event.rawX, event.rawY)
                        if (settings.followTrigger) {
                            cursorPosition.value = pointerFollowPosition(down, settings)
                        }
                        lastTouch = down
                        lastTouchTime = event.eventTime
                        true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val current = Offset(event.rawX, event.rawY)
                        val previous = lastTouch
                        val cursor = cursorPosition.value
                        if (previous != Offset.Unspecified && cursor != null) {
                            val elapsed = (event.eventTime - lastTouchTime).coerceIn(1L, 50L)
                            cursorPosition.value = movePointerCursor(cursor, current - previous, settings, elapsed)
                        }
                        lastTouch = current
                        lastTouchTime = event.eventTime
                        true
                    }

                    MotionEvent.ACTION_UP -> {
                        view.performClick()
                        val target = cursorPosition.value
                        close()
                        clickPulseKey += 1
                        clickPulse.intValue = clickPulseKey
                        if (target == null) {
                            onDismiss()
                        } else {
                            onPointerAction(target.x.toInt(), target.y.toInt())
                        }
                        true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        close()
                        onDismiss()
                        true
                    }

                    else -> true
                }
            }
            setContent {
                SideGestureTheme {
                    cursorPosition.value?.let { position ->
                        PointerCursor(
                            position = position,
                            modifier = Modifier,
                            settings = settings,
                            clickPulseKey = clickPulse.intValue,
                        )
                    }
                }
            }
        }
        if (!wm.safeAddView(composeView, createLayoutParams())) return
        overlayView = composeView
    }

    /** 退场：立即不可点，光标淡出（浮层家族时长）后拆窗（show 的同步重建路径仍走 [closeImmediately]）。 */
    fun close() {
        val view = overlayView ?: return
        overlayView = null
        lastTouch = Offset.Unspecified
        lastTouchTime = 0L
        (view.layoutParams as? WindowManager.LayoutParams)?.let { lp ->
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            host.context.windowManager().safeUpdateViewLayout(view, lp)
        }
        view.animate()
            .alpha(0f)
            .setDuration(motionMillis(MotionFamily.Overlay).toLong())
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { host.context.removeWindow(view) }
            .start()
    }

    fun closeImmediately() {
        val view = overlayView ?: return
        overlayView = null
        lastTouch = Offset.Unspecified
        lastTouchTime = 0L
        host.context.removeWindow(view)
    }

    private fun createLayoutParams(): WindowManager.LayoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        format = PixelFormat.RGBA_8888
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        width = DensityProvider.screenWidthPx
        height = DensityProvider.screenHeightPx
        gravity = Gravity.START or Gravity.TOP
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
}
