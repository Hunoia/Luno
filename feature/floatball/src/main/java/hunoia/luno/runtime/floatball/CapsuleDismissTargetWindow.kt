package hunoia.luno.runtime.floatball

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.bridge.ui.removeWindow
import hunoia.luno.bridge.ui.safeAddView
import hunoia.luno.bridge.ui.windowManager
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.SideGestureTheme
import hunoia.luno.ui.theme.toMarkColor
import kotlin.math.roundToInt

/**
 * 收起球「拖到底部删除」的全屏穿透目标窗。
 *
 * 收起圆拖动开始时挂出（[onDrag] active=true），松手即摘——只在拖动期间短暂存在。
 * 触摸全部穿透（`FLAG_NOT_TOUCHABLE`）：球心命中判定由 [CapsuleDismissTarget] 纯几何做，
 * 窗口只负责画目标与命中态（放大 + 提亮 + 轻震）。
 *
 * 不读悬浮球 / 胶囊任何状态；色取**被拖那颗球**的球色（[ColorSpec]），随拖动来源变化。
 * **不画描边**：与胶囊本体同一口径，层级只靠底色区分（ui-guidelines §4.6）。
 */
internal class CapsuleDismissTargetWindow(
    private val context: Context,
) {

    private val wm: WindowManager get() = context.windowManager()

    private var root: FrameLayout? = null

    /** 目标是否处于命中态：画满亮色 + 放大。 */
    private val armed = mutableStateOf(false)

    /** 当前拖动来源的球色：拖动开始时下发。 */
    private val colorSpec = mutableStateOf(ColorSpec.Unset)

    val isShowing: Boolean get() = root != null

    @SuppressLint("RtlHardcoded")
    private fun layoutParams(): WindowManager.LayoutParams = WindowManager.LayoutParams().apply {
        type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        format = PixelFormat.TRANSLUCENT
        // 全屏但**不可触摸**：不挡应用，命中由纯几何判定。
        flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        width = WindowManager.LayoutParams.MATCH_PARENT
        height = WindowManager.LayoutParams.MATCH_PARENT
        gravity = Gravity.LEFT or Gravity.TOP
        x = 0
        y = 0
        windowAnimations = 0
    }

    /** 拖动中：active=true 保持窗口挂着并刷新命中态；false = 摘窗。 */
    fun onDrag(centerX: Float, centerY: Float, active: Boolean, ballColor: ColorSpec) {
        if (!active) {
            hide()
            return
        }
        colorSpec.value = ballColor
        show()
        updateArmed(centerX, centerY)
    }

    /**
     * 松手：球心是否落在目标上。返回 true = 已命中，宿主负责清队列；
     * 无论结果如何窗口都摘掉（拖动已结束）。
     */
    fun onDrop(centerX: Float, centerY: Float): Boolean {
        val hit = CapsuleDismissTarget.contains(
            x = centerX,
            y = centerY,
            screenWidthPx = DensityProvider.screenWidthPx,
            screenHeightPx = DensityProvider.screenHeightPx,
            density = DensityProvider.density,
        )
        hide()
        return hit
    }

    private fun updateArmed(centerX: Float, centerY: Float) {
        val hit = CapsuleDismissTarget.contains(
            x = centerX,
            y = centerY,
            screenWidthPx = DensityProvider.screenWidthPx,
            screenHeightPx = DensityProvider.screenHeightPx,
            density = DensityProvider.density,
        )
        if (hit && !armed.value) {
            root?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        armed.value = hit
    }

    private fun show() {
        if (root != null) return
        val (_, frame) = hunoia.luno.runtime.floatball.FloatBallLifecycleOwner.createWindowRoot(context) {
            SideGestureTheme {
                Content(armed = armed.value)
            }
        }
        if (!wm.safeAddView(frame, layoutParams())) return
        root = frame
        armed.value = false
    }

    private fun hide() {
        val frame = root ?: return
        root = null
        armed.value = false
        context.removeWindow(frame)
    }

    fun destroy() {
        hide()
    }

    @Composable
    private fun Content(armed: Boolean) {
        val accent = colorSpec.value.toMarkColor()
        // X 的颜色按球色亮度取黑 / 白：球色是浅色时白 X 会看不见（与胶囊行同一口径）。
        val contentColor = if (accent.luminance() > 0.5f) Color.Black else Color.White
        val sizeDp = CapsuleDismissTarget.SIZE_DP.dp
        val scale = if (armed) ArmedScale else 1f
        Box(modifier = Modifier.fillMaxSize()) {
            // 定位按屏幕像素：窗口原点 = 屏幕左上角（LAYOUT_IN_SCREEN），坐标直接可用。
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (
                                CapsuleDismissTarget.centerX(DensityProvider.screenWidthPx) -
                                    CapsuleDismissTarget.radiusPx(DensityProvider.density)
                                ).roundToInt(),
                            (
                                CapsuleDismissTarget.centerY(
                                    DensityProvider.screenHeightPx,
                                    DensityProvider.density,
                                ) - CapsuleDismissTarget.radiusPx(DensityProvider.density)
                                ).roundToInt(),
                        )
                    }
                    .size(sizeDp)
                    .scale(scale)
                    // 不画描边：层级只靠底色区分（§4.6）。底色 alpha 不跟胶囊的不透明度设置——
                    // 这是拖动期间的功能性提示，设成 0% 时也必须看得见。
                    .background(
                        if (armed) accent.copy(alpha = 0.95f) else accent.copy(alpha = 0.72f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LunoIcons.Close.vector,
                    contentDescription = stringResource(hunoia.luno.floatball.R.string.capsule_dismiss_target),
                    tint = contentColor.copy(alpha = 0.95f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }

    private companion object {
        /** 命中时的放大倍数。 */
        const val ArmedScale = 1.15f
    }
}
