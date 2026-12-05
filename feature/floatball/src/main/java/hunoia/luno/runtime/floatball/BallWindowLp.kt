package hunoia.luno.runtime.floatball

import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import hunoia.luno.runtime.overlay.safeUpdateViewLayout
import hunoia.luno.ui.theme.SideGestureTheme
import kotlin.math.roundToInt

/** 球窗 / 胶囊窗共用的窗口装配件：参数全是显式传入，不携带状态。 */

/**
 * 球 / 胶囊共用的 overlay 基础 LP。
 *
 * `windowAnimations = 0` 是硬要求：合并窗口（球 + 胶囊同一个 overlay 窗口）在球态与
 * 胶囊态之间改宽高 / xy，厂商 ROM 的默认窗口过渡会把这次 relayout 播成「从旧 frame
 * 滑到新 frame」——收起时表现为球从远离屏缘的位置侧滑到边缘，展开时反过来。两态
 * 必须共用同一份基础 LP，不能只在胶囊 LP 上关：合并窗口实际总是先以球 LP 创建
 * （`refreshSlotWindows` → `attachAnimated`），之后胶囊几何只是改同一个 LP。
 *
 * 带 LAYOUT_IN_SCREEN：LP 坐标固定以物理屏左上角为原点，不随状态栏显隐在
 * 「状态栏下沿 / 屏幕顶」之间切换 —— 否则状态栏一隐，系统把窗口整体上移，
 * 下一帧复测原点再写回 LP，表现为球上下跳一下再回原位。
 *
 * 贴物理屏边：默认 cutout 模式会把越入挖孔的窗口整体挪进安全区，
 * 横屏挖孔在左侧时表现为球 / 胶囊离左边空一段（面板窗已显式 ALWAYS，所以它正常）。
 */
@SuppressLint("RtlHardcoded")
private fun overlayBaseLayoutParams() = WindowManager.LayoutParams().apply {
    type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    format = PixelFormat.TRANSLUCENT
    flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    layoutInDisplayCutoutMode =
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    gravity = Gravity.LEFT or Gravity.TOP
    x = 0
    y = 0
    windowAnimations = 0
}

/** 球窗 LP：ballPx 见方、LEFT|TOP。不加 LAYOUT_NO_LIMITS —— 球必须完整在屏内，
 *  靠正常窗口边界 + 夹取就够。 */
@SuppressLint("RtlHardcoded")
internal fun ballLayoutParams(ballPx: Int) = overlayBaseLayoutParams().apply {
    width = ballPx
    height = ballPx
}

/** 共享胶囊窗 LP：宽高由调用方按「内容区 + 中侧/上下辉光余量」推出来，
 *  LEFT|TOP 手工按球的锚定边贴边。与球窗共用基础 LP，保证 LP 原点与过渡策略一致。 */
@SuppressLint("RtlHardcoded")
internal fun capsuleLayoutParams(widthPx: Int, heightPx: Int) = overlayBaseLayoutParams().apply {
    width = widthPx
    height = heightPx
    // 展开态点胶囊外空白处收起：只收 ACTION_OUTSIDE 事件，不吞触摸（点击照常落到下层应用）。
    flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
}

/**
 * 软隐藏第一步：hidden=true 立即置不可点（防误触，视觉淡出由调用方在 view alpha 上播，
 * lp alpha 收底延后到淡出完成）；hidden=false 恢复可点并把 lp alpha 抬回 1（视觉淡入
 * 由调用方从 0 起播）。旗标无变化不写窗：软隐藏路径会被面板事件反复触发。
 */
internal fun applyBallTouchFlags(view: View, wm: WindowManager, hidden: Boolean) {
    val lp = view.layoutParams as? WindowManager.LayoutParams ?: return
    val alreadyHidden = (lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0
    if (hidden) {
        if (alreadyHidden) return
        lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    } else {
        if (!alreadyHidden && lp.alpha == 1f) return
        lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        lp.alpha = 1f
    }
    wm.safeUpdateViewLayout(view, lp)
}

/** 淡出完成的收底：lp alpha 归 0（旗标已在隐藏第一步置过）。 */
internal fun settleBallWindowAlpha(view: View, wm: WindowManager) {
    val lp = view.layoutParams as? WindowManager.LayoutParams ?: return
    if (lp.alpha == 0f) return
    lp.alpha = 0f
    wm.safeUpdateViewLayout(view, lp)
}

/**
 * 实测 LP 坐标系原点在屏幕上的 y（LAYOUT_IN_SCREEN 下应为 0；部分 ROM 仍以状态栏下沿
 * 为原点，作为兜底保留）。测得后总是回调；调用方自己判断是否需要重写窗口。
 */
internal fun postMeasureLpOriginY(
    currentView: () -> View?,
    onMeasured: (Int) -> Unit,
) {
    val target = currentView() ?: return
    target.post {
        val live = currentView() ?: return@post
        val location = IntArray(2)
        live.getLocationOnScreen(location)
        val measured = location[1] - ((live.layoutParams as? WindowManager.LayoutParams)?.y ?: 0)
        onMeasured(measured)
    }
}

/**
 * 球态几何一次写完：宽高 + 屏幕坐标同一次 `updateViewLayout`。
 *
 * 拆成两次（先尺寸、后位置）时，只要有一次 relayout 落到别的帧，球就会带着旧 frame
 * 露一帧——收起 / 展开切态时的「位置跳动」就是这条。胶囊几何早就是一次写完
 * （`BallCapsuleWindow.applyCapsuleGeometry`），球态不能例外。
 */
internal fun writeBallRect(
    view: View,
    wm: WindowManager,
    screenX: Float,
    screenDisplayY: Float,
    lpOriginY: Int,
    ballPx: Int,
) {
    val lp = view.layoutParams as? WindowManager.LayoutParams ?: return
    val nextX = screenX.roundToInt()
    val nextY = (screenDisplayY - lpOriginY).roundToInt().coerceAtLeast(0)
    val size = ballPx.coerceAtLeast(1)
    if (lp.width == size && lp.height == size && lp.x == nextX && lp.y == nextY) return
    lp.width = size
    lp.height = size
    lp.x = nextX
    lp.y = nextY
    wm.safeUpdateViewLayout(view, lp)
}

/**
 * 球窗坐标落 LP（只写位置，尺寸不动）：`screenX` / `screenDisplayY` 是屏幕空间的球顶
 * 位置（显示 y 已含键盘让位），LP y = 屏幕值 − [lpOriginY]，不越 LP 原点；不变更不写窗。
 *
 * 拖动跟手每帧只改位置，尺寸在挂窗时已经落好，不需要付整份 rect 的比较。
 */
internal fun writeBallPosition(
    view: View,
    wm: WindowManager,
    screenX: Float,
    screenDisplayY: Float,
    lpOriginY: Int,
) {
    val lp = view.layoutParams as? WindowManager.LayoutParams ?: return
    val nextX = screenX.roundToInt()
    val nextY = (screenDisplayY - lpOriginY).roundToInt().coerceAtLeast(0)
    if (lp.x == nextX && lp.y == nextY) return
    lp.x = nextX
    lp.y = nextY
    wm.safeUpdateViewLayout(view, lp)
}

/** 球窗 Compose 外壳：全屏 Box 居中放 [face]，尺寸随 ballPx。 */
@Composable
internal fun BallWindowContent(ballPx: Int, face: @Composable (Dp) -> Unit) {
    SideGestureTheme {
        val density = LocalDensity.current
        val size = with(density) { ballPx.toDp() }
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            face(size)
        }
    }
}
