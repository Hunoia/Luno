package hunoia.luno.runtime.floatball

import android.content.Context
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import hunoia.luno.bridge.ui.safeUpdateViewLayout
import hunoia.luno.config.model.ClipFloatHeightRange
import hunoia.luno.config.model.ClipFloatPeekLeft
import hunoia.luno.config.model.ClipFloatPeekNone
import hunoia.luno.config.model.ClipFloatPeekRight
import hunoia.luno.config.model.ClipFloatPeekWidth
import hunoia.luno.config.model.ClipFloatPlacement
import hunoia.luno.config.model.ClipFloatSettings
import hunoia.luno.config.model.ClipFloatWidthRange
import hunoia.luno.config.model.ClipKind
import java.io.File
import kotlin.math.roundToInt

/** 悬浮窗里展示的一条剪贴板内容；图片文件已解析成本地副本。 */
internal data class ClipFloatContent(
    val id: String,
    val kind: ClipKind,
    val text: String,
    val imagePath: String?,
    val mime: String?,
    val imageFile: File?,
    /**
     * true = 临时内容（识屏工具条「悬浮显示」），不对应剪贴板历史条目。
     *
     * 只影响收尾：图片副本在关窗时删除；复制/粘贴仍走普通路径。
     */
    val temporary: Boolean = false,
)

/**
 * 剪贴板悬浮窗：用户显式钉到屏幕的一条文本 / 图片。
 *
 * 交互口径（ui-guidelines §4.6）：
 * - 内容区拖动 = 移窗；四角 36dp 内起手 = 直接调宽高（不画示意手柄）；双指捏合 = 等比缩放；
 * - 点一下 = 底部动作条（复制 / 关闭），再点一次收起；
 * - 长按 = 提起态（描边高亮 + 轻震，不做几何放大）；此后拖动 = 卡片本身跟手移动，
 *   松手按落点投递并回到提起位置，不关窗；松手不动 = 动作条；
 * - 停靠态只露一条：点按恢复 / 直接拖动恢复并继续移窗，不进入长按投递；
 * - 靠近左右边缘松手 = 停靠：卡片移出屏外，只留 [ClipFloatPeekWidth]；点一下可见段恢复。
 *
 * 窗口是临时 Surface：息屏 / 锁屏由宿主关闭，解锁不自动恢复；位置 / 尺寸 / 停靠侧
 * 只影响下一次打开。
 */
internal class ClipFloatWindow(
    context: Context,
    private val host: Host,
) : PinnedTempFloatWindow<ClipFloatSettings>(context, ClipFloatSettings(), ClipFloatSpec) {

    interface Host {
        fun onSendAt(
            content: ClipFloatContent,
            x: Int,
            y: Int,
        )

        fun onCopy(content: ClipFloatContent)

        fun onClose()

        fun onSettingsChanged(settings: ClipFloatSettings)
    }

    private val contentState = mutableStateOf<ClipFloatContent?>(null)

    /** 最近一次展示的内容：关窗时据此清掉临时副本（[ClipFloatContent.temporary]）。 */
    private var transientContent: ClipFloatContent? = null

    /** 提起态（长按后、尚未拖出）：只影响描边与轻微放大。 */
    private val liftState = mutableStateOf(false)

    override fun isShowing(): Boolean = attached && contentState.value != null

    fun show(
        newContent: ClipFloatContent,
        newSettings: ClipFloatSettings,
    ) {
        showWindow(
            newSettings = newSettings.coerced(),
            onBeforeShow = {
                liftState.value = false
                // 换内容：旧的临时副本（如果上一条是临时内容）就此作废，不必等关窗。
                transientContent?.takeIf { it.temporary && it.imageFile != newContent.imageFile }
                    ?.imageFile?.let { runCatching { it.delete() } }
                transientContent = newContent
                contentState.value = newContent
            },
        )
    }

    override fun onWindowAddFailed() {
        contentState.value = null
    }

    override fun onWindowReset() {
        super.onWindowReset()
        contentState.value = null
        liftState.value = false
        // 临时内容没有历史条目兜底：窗口没了就该把副本删掉，别把缓存留成垃圾。
        transientContent?.takeIf { it.temporary }?.let { old ->
            old.imageFile?.let { runCatching { it.delete() } }
        }
        transientContent = null
    }

    override fun onSettingsPersisted(settings: ClipFloatSettings) {
        host.onSettingsChanged(settings)
    }

    override fun onClosed() {
        host.onClose()
    }

    @Composable
    override fun TempFloatCard() {
        val content = contentState.value ?: return
        ClipFloatCard(
            content = content,
            peekSide = peekState.intValue,
            barOpen = barState.value,
            lifted = liftState.value,
            resizable = peekState.intValue == ClipFloatPeekNone,
            liftable = peekState.intValue == ClipFloatPeekNone,
            onTap = ::handleTap,
            onLiftStart = ::beginLift,
            onLiftCancel = ::cancelLift,
            onLiftRelease = ::endDragOut,
            onLiftMoveStart = ::beginLiftMove,
            onLiftMove = ::moveLift,
            onMoveStart = ::beginMove,
            onMoveTo = ::moveTo,
            onMoveEnd = ::finishMove,
            onResizeStart = ::beginResize,
            onResizeTo = ::resizeTo,
            onResizeEnd = ::finishResize,
            onPinch = ::applyScale,
            onPinchEnd = ::finishResize,
            onCopy = {
                barState.value = false
                host.onCopy(content)
            },
            onClose = { close() },
        )
    }

    // ---- 提起态与投递移动 ----

    private var liftStartX = 0
    private var liftStartY = 0
    private var liftMoved = false

    /** 长按提起：只切描边 + 轻震，不缩放窗口根。窗口尺寸 == 卡片尺寸，放大必被裁。 */
    private fun beginLift() {
        liftState.value = true
        liftMoved = false
        val lp = root?.layoutParams as? WindowManager.LayoutParams
        liftStartX = lp?.x ?: 0
        liftStartY = lp?.y ?: 0
    }

    /** 提起被取消（二指按下 / ACTION_CANCEL）：没完成的投递不落位，回退到提起前位置。 */
    private fun cancelLift() {
        liftState.value = false
        if (!liftMoved) return
        liftMoved = false
        val v = root ?: return
        val lp = v.layoutParams as? WindowManager.LayoutParams ?: return
        lp.x = liftStartX
        lp.y = liftStartY
        wm.safeUpdateViewLayout(v, lp)
    }

    /**
     * 长按后越过阈值：卡片本身跟着手指移动，松手投递。
     *
     * 与普通拖动移窗的区别只在松手结算：这里不写位置，松手 `onSendAt` 后回到提起前的位置，
     * 卡片继续保留。
     */
    private fun beginLiftMove(screen: Offset) {
        liftMoved = true
        beginMove(screen)
    }

    private fun moveLift(screen: Offset) {
        moveTo(screen)
    }

    private fun endDragOut(screen: Offset) {
        val content = contentState.value ?: return
        liftState.value = false
        liftMoved = false
        barState.value = false
        // 投递不落位：settings 仍是提起前的位置，按 FloatingSnap 动画回去。
        applyGeometry(animate = true)
        host.onSendAt(content, screen.x.roundToInt(), screen.y.roundToInt())
    }

    private object ClipFloatSpec : PinnedFloatSpec<ClipFloatSettings> {
        override val surfaceId = "clip-float"
        override val peekNone = ClipFloatPeekNone
        override val peekLeft = ClipFloatPeekLeft
        override val peekRight = ClipFloatPeekRight
        override val peekWidthDp = ClipFloatPeekWidth
        override val widthRange = ClipFloatWidthRange
        override val heightRange = ClipFloatHeightRange

        override fun widthDp(settings: ClipFloatSettings): Float = settings.widthDp

        override fun heightDp(settings: ClipFloatSettings): Float = settings.heightDp

        override fun coerced(settings: ClipFloatSettings): ClipFloatSettings = settings.coerced()

        override fun withSize(
            settings: ClipFloatSettings,
            widthDp: Float,
            heightDp: Float,
        ): ClipFloatSettings = settings.copy(widthDp = widthDp, heightDp = heightDp)

        override fun placement(
            settings: ClipFloatSettings,
            landscape: Boolean,
        ): TempFloatPlacement = settings.placement(landscape).let { TempFloatPlacement(it.x, it.y, it.peek) }

        override fun withPlacement(
            settings: ClipFloatSettings,
            landscape: Boolean,
            placement: TempFloatPlacement,
        ): ClipFloatSettings = settings.withPlacement(
            landscape = landscape,
            placement = ClipFloatPlacement(placement.x, placement.y, placement.peek),
        )
    }
}
