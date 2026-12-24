package hunoia.luno.runtime.floatball

import android.content.Context
import androidx.compose.runtime.Composable
import hunoia.luno.config.model.ActivityFloatHeightRange
import hunoia.luno.config.model.ActivityFloatPeekLeft
import hunoia.luno.config.model.ActivityFloatPeekNone
import hunoia.luno.config.model.ActivityFloatPeekRight
import hunoia.luno.config.model.ActivityFloatPeekWidth
import hunoia.luno.config.model.ActivityFloatPlacement
import hunoia.luno.config.model.ActivityFloatSettings
import hunoia.luno.config.model.ActivityFloatWidthRange
import hunoia.luno.core.domain.ForegroundActivity

/**
 * 当前界面悬浮窗：部件「钉悬浮」拉起的实时小卡。
 *
 * 与 [ClipFloatWindow] 同一套窗口口径（同 flags、同拖动 / 四角缩放 / 捏合 / 边缘停靠，
 * 手势仲裁直接复用 [ClipFloatGesture]），差异只在交互与内容：
 * - 点一下 = 底部动作条（复制 / 关闭），再点收起；停靠态点一下恢复；
 * - 无长按提起 / 拖出投递（没有粘贴目标语义，[Handlers.liftable] 恒 false）；
 * - 内容不是窗口参数：卡片实时读 `ForegroundActivityHub`，前台切换即刷新。
 *
 * 生命周期同剪贴板悬浮窗（临时 Surface）：息屏 / 锁屏由宿主关闭，解锁不自动恢复；
 * 位置 / 尺寸 / 停靠侧只影响下一次打开（[ActivityFloatSettings]，横竖屏各一份）。
 */
internal class ActivityFloatWindow(
    context: Context,
    private val host: Host,
) : PinnedTempFloatWindow<ActivityFloatSettings>(context, ActivityFloatSettings(), ActivityFloatSpec) {

    interface Host {
        /** 复制点击时刻的最新前台组件名（null = 还没检测到界面，无事发生）。 */
        fun onCopy(activity: ForegroundActivity?)

        fun onClose()

        fun onSettingsChanged(settings: ActivityFloatSettings)
    }

    /** 已挂窗则只按新设置重摆几何（重复「钉悬浮」不重播进场动画）；否则建窗。 */
    fun show(newSettings: ActivityFloatSettings) {
        showWindow(newSettings.coerced())
    }

    override fun onSettingsPersisted(settings: ActivityFloatSettings) {
        host.onSettingsChanged(settings)
    }

    override fun onClosed() {
        host.onClose()
    }

    @Composable
    override fun TempFloatCard() {
        ActivityFloatCard(
            peekSide = peekState.intValue,
            barOpen = barState.value,
            resizable = peekState.intValue == ActivityFloatPeekNone,
            onTap = ::handleTap,
            onCopy = { activity ->
                barState.value = false
                host.onCopy(activity)
            },
            onClose = { close() },
            onMoveStart = ::beginMove,
            onMoveTo = ::moveTo,
            onMoveEnd = ::finishMove,
            onResizeStart = ::beginResize,
            onResizeTo = ::resizeTo,
            onResizeEnd = ::finishResize,
            onPinch = ::applyScale,
            onPinchEnd = ::finishResize,
        )
    }

    private object ActivityFloatSpec : PinnedFloatSpec<ActivityFloatSettings> {
        override val surfaceId = "activity-float"
        override val peekNone = ActivityFloatPeekNone
        override val peekLeft = ActivityFloatPeekLeft
        override val peekRight = ActivityFloatPeekRight
        override val peekWidthDp = ActivityFloatPeekWidth
        override val widthRange = ActivityFloatWidthRange
        override val heightRange = ActivityFloatHeightRange

        override fun widthDp(settings: ActivityFloatSettings): Float = settings.widthDp

        override fun heightDp(settings: ActivityFloatSettings): Float = settings.heightDp

        override fun coerced(settings: ActivityFloatSettings): ActivityFloatSettings = settings.coerced()

        override fun withSize(
            settings: ActivityFloatSettings,
            widthDp: Float,
            heightDp: Float,
        ): ActivityFloatSettings = settings.copy(widthDp = widthDp, heightDp = heightDp)

        override fun placement(
            settings: ActivityFloatSettings,
            landscape: Boolean,
        ): TempFloatPlacement = settings.placement(landscape).let { TempFloatPlacement(it.x, it.y, it.peek) }

        override fun withPlacement(
            settings: ActivityFloatSettings,
            landscape: Boolean,
            placement: TempFloatPlacement,
        ): ActivityFloatSettings = settings.withPlacement(
            landscape = landscape,
            placement = ActivityFloatPlacement(placement.x, placement.y, placement.peek),
        )
    }
}
