package hunoia.luno.runtime.overlay

import androidx.compose.ui.geometry.Offset
import hunoia.luno.config.model.data.GestureButton
/**
 * 一个手势按钮窗口的标识。[mirrored] 区分同一按钮的主/镜像窗口 —— 镜像窗口的 windowButton
 * 与主窗口字段完全相同，只能靠这个显式标记区分；窗口身份由 (sourceButton.id, mirrored) 决定。
 */
internal data class GestureButtonWindowTarget(
    val sourceButton: GestureButton,
    val windowButton: GestureButton,
    val mirrored: Boolean = false,
)

interface GestureOverlayCallbacks {
    /**
     * 子手势模式切换。进入时给识别初始点 [center] 与整个子手势 [subGesture]
     * （其 [hunoia.luno.config.model.data.SubGesture.angle] 边界 / 主题色 / 短长滑范围供
     * overlay 以初始点为圆心绘制角度示意）；退出时 [inSubGesture] 为 false、
     * [subGesture] 为 null。
     *
     * [releaseEntry] = 手指已抬起才进入会话（抬手触发 / 面板点选 / 悬浮球点按）：
     * 这时窗口要接管第二次按下，用全屏触摸窗；按着进入时窗口只做视觉，保持小方块。
     */
    fun onSubGestureModeChanged(
        inSubGesture: Boolean,
        center: Offset,
        subGesture: hunoia.luno.config.model.data.SubGesture?,
        releaseEntry: Boolean = false,
    )

    /**
     * 子手势会话内重新按下：判定圆心已换到 [center]，示意跟着搬过去（不改窗口形态）。
     * 默认空实现：不画示意的宿主不关心。
     */
    fun onSubGestureCenterChanged(center: Offset) {}

    fun onActionPanelOverlayChanged(show: Boolean)

    /**
     * 触钮滑动指示条是否占用主 overlay（显示期间需要全屏 buffer）。
     * 默认空实现：其余宿主不关心这条视觉反馈。
     */
    fun onSwipeIndicatorVisibilityChanged(visible: Boolean) {}

    /** 请求挂上全屏音量触摸窗：滑动（非停留）手势触发，把调节区扩到全屏，触发的那次拖动结束后任意位置再拖仍能调节。 */
    fun onVolumeScrubOverlayRequested(config: hunoia.luno.config.model.data.VolumeScrubConfig)

    /**
     * 请求挂上最近应用滚轮窗：状态已 activate（含列表/布局/锚点），窗口渲染共享
     * [hunoia.luno.runtime.recentspicker.RecentsPickerState] 并接管抬手后的滚动/点选。
     */
    fun onRecentsPickerOverlayRequested(state: hunoia.luno.runtime.recentspicker.RecentsPickerState)

    /** 请求收掉最近应用滚轮窗（按住类触发的系统级取消路径）。 */
    fun onRecentsPickerOverlayDismissed()

    /** 指针桥：按住类触发的面板内光标走 start→end/actionAtPosition；其余入口（滑动/面板点选/悬浮球/动作分发）走 show 挂全屏指针窗口。 */
    fun onPointerStart(settings: hunoia.luno.config.model.GestureSettings.Pointer): Boolean
    fun onPointerShow(settings: hunoia.luno.config.model.GestureSettings.Pointer): Boolean
    fun onPointerEnd()
    fun onPointerActionAtPosition(x: Int, y: Int)

    /**
     * ActionPanel 是否正在显示：用于把主 overlay 在隐藏时收成 1x1，避免常驻一块什么都不画的全屏 RGBA_8888 buffer。
     * 与 [onActionPanelOverlayChanged] 是两件事：后者管面板交互时那个临时的可触摸空窗口。
     */
    fun onActionPanelVisibilityChanged(visible: Boolean)

    fun onAction(
        action: hunoia.luno.core.domain.StoredAction,
        sourceButton: GestureButton?,
        touchPosition: androidx.compose.ui.geometry.Offset,
        /** 触发这次动作的识别结果；面板点选等非直接触发为 null。 */
        decision: hunoia.luno.gesture.GestureDecision.Trigger?,
        /**
         * 启动类动作的小窗落点：手势直发 = [touchPosition]，动作面板 = 面板打开时的触点。
         * 与 [touchPosition] 分开，避免影响 `accessibility.tap` 的真实点击位置。
         */
        launchAnchor: androidx.compose.ui.geometry.Offset = touchPosition,
        /** 面板打开时的前台应用快照：全屏浮层会挡住无障碍窗口，执行「当前应用」时用它。 */
        foregroundHint: String? = null,
    )
}
