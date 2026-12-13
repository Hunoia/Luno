package hunoia.luno.config.model.data

import androidx.annotation.Keep
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.DirectionActions
import hunoia.luno.config.model.SinglePanelIds
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.singlePanelRefId
import hunoia.luno.core.AppContext
import hunoia.luno.core.data.R
import hunoia.luno.core.domain.GRID_PANEL_PARAM_PANEL_ID
import hunoia.luno.core.domain.GRID_PANEL_TYPE_ID
import hunoia.luno.core.domain.StoredAction
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.random.Random

private fun randomColor(): Int = (0xFF shl 24) or
    (Random.nextInt(256) shl 16) or
    (Random.nextInt(256) shl 8) or
    Random.nextInt(256)

@Serializable
@Keep
data class GestureButtonBounds(
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 0.06f,
    val height: Float = 1f,
)

object GestureButtonDefaults {
    const val ID_DEFAULT = "1"
    const val Enabled = true
    val Bounds = GestureButtonBounds(y = 0.50529f, height = 0.30311f)

    /**
     * 默认四扇区（起点 45°，顺序 [Up, Left, Down, Right]）下的默认动作：
     * 槽 0 = 上、槽 1 = 左、槽 2 = 下、槽 3 = 右。
     */
    val SlideActions = DirectionActions(
        mapOf(
            3 to StoredAction.of("accessibility.back"),
            0 to StoredAction.of("accessibility.recents"),
            2 to StoredAction.of("accessibility.notificationPanel"),
        ),
    )
    val LongSlideActions = DirectionActions()
    val SlideHoldActions = DirectionActions(
        mapOf(
            3 to StoredAction.of(
                GRID_PANEL_TYPE_ID,
                GRID_PANEL_PARAM_PANEL_ID to singlePanelRefId(SinglePanelIds.QUICK_LAUNCH),
            ),
        ),
    )
    val LongSlideHoldActions = DirectionActions(
        mapOf(3 to StoredAction.of("internal.quickSearch")),
    )
    const val Color = 0
    const val MirrorHorizontal = true
    val SlideTriggerDistance = DensityProvider.dp2px(30f)
    val LongSlideTriggerDistance = DensityProvider.dp2px(100f)
    const val LongPressTriggerDelayMs = 250L
    const val DoubleTapTriggerDelayMs = 300L
    const val SlideHoldTriggerDelayMs = 120L
    const val LongSlideHoldTriggerDelayMs = 120L

    /** false = 停留到点即触发（现状）；true = 到点只就绪，抬手才触发。 */
    const val HoldFireOnRelease = false

    /** 抬手模式下，停留就绪后往回滑松手＝取消，不落成普通滑动。默认开启。 */
    const val HoldCancelOnRetreat = true
    const val SlideVibrate = false
    const val LongSlideVibrate = false
    const val TapVibrate = false
    const val LongPressVibrate = false
    const val SlideHoldVibrate = false
    const val LongSlideHoldVibrate = false
    val Defaults = listOf(GestureButton(id = ID_DEFAULT))
}

@Serializable
@Keep
data class GestureButton(
    val id: String,
    val name: String = "",
    val bounds: GestureButtonBounds = GestureButtonDefaults.Bounds,
    val enabled: Boolean = GestureButtonDefaults.Enabled,
    val slideActions: DirectionActions = GestureButtonDefaults.SlideActions,
    val slideHoldActions: DirectionActions = GestureButtonDefaults.SlideHoldActions,
    val longSlideActions: DirectionActions = GestureButtonDefaults.LongSlideActions,
    val longSlideHoldActions: DirectionActions = GestureButtonDefaults.LongSlideHoldActions,
    val angle: GestureButtonAngle = GestureButtonAngle(),
    val tapActions: StoredAction? = null,
    val doubleTapActions: StoredAction? = null,
    val longPressActions: StoredAction? = null,
    val color: Int = GestureButtonDefaults.Color,
    val colorSource: ColorSource = ColorSource.Custom,
    val colorThemeKey: ThemeColorKey = ThemeColorKey.Primary,
    val mirrorHorizontal: Boolean = GestureButtonDefaults.MirrorHorizontal,
    val slideVibrate: Boolean = GestureButtonDefaults.SlideVibrate,
    val longSlideVibrate: Boolean = GestureButtonDefaults.LongSlideVibrate,
    val tapVibrate: Boolean = GestureButtonDefaults.TapVibrate,
    val longPressVibrate: Boolean = GestureButtonDefaults.LongPressVibrate,
    val slideHoldVibrate: Boolean = GestureButtonDefaults.SlideHoldVibrate,
    val longSlideHoldVibrate: Boolean = GestureButtonDefaults.LongSlideHoldVibrate,
    val slideTriggerDistance: Int = GestureButtonDefaults.SlideTriggerDistance,
    val longSlideTriggerDistance: Int = GestureButtonDefaults.LongSlideTriggerDistance,
    val longPressTriggerDelayMs: Long = GestureButtonDefaults.LongPressTriggerDelayMs,
    val doubleTapTriggerDelayMs: Long = GestureButtonDefaults.DoubleTapTriggerDelayMs,
    val slideHoldTriggerDelayMs: Long = GestureButtonDefaults.SlideHoldTriggerDelayMs,
    val longSlideHoldTriggerDelayMs: Long = GestureButtonDefaults.LongSlideHoldTriggerDelayMs,
    /**
     * 停留（短滑停留 / 长滑停留）的触发时机：false = 到点即触发，true = 到点只就绪、
     * 抬手才触发。抬手时按同一条件带重校验，滑远松手按普通滑动结算。
     */
    val holdFireOnRelease: Boolean = GestureButtonDefaults.HoldFireOnRelease,
    /**
     * 抬手模式下，停留已就绪后**往回滑**松手 = 取消整个手势，不再落成普通滑动；
     * 只有继续往外滑松手才按普通滑动结算。关闭则保留旧的「任何松手都按普通滑动兜底」。
     * 仅在 [holdFireOnRelease] 开启时有意义。
     */
    val holdCancelOnRetreat: Boolean = GestureButtonDefaults.HoldCancelOnRetreat,
) {

    /**
     * 远档阈值不得小于近档：否则短滑会落进 LongSlide 分支，而 SlideHold 因
     * `canTriggerSlide && !canTriggerLong` 恒不成立而永久失联（与 [SubGesture] 一致）。
     */
    val effectiveLongSlideTriggerDistance: Int
        get() = longSlideTriggerDistance.coerceAtLeast(slideTriggerDistance)

    val colorSpec: ColorSpec
        get() = ColorSpec(colorSource, colorThemeKey, color)

    companion object {
        const val ID_DEFAULT = GestureButtonDefaults.ID_DEFAULT
        val Defaults: List<GestureButton> get() = GestureButtonDefaults.Defaults

        fun create(name: String = ""): GestureButton {
            val colorInt = randomColor()
            return GestureButton(
                // 时间戳前缀保证按 id 排序仍近似创建顺序（UI 会 sortedBy { it.id }），
                // UUID 后缀避免同一毫秒内创建两个按钮时撞 id。
                id = "${System.currentTimeMillis()}-${UUID.randomUUID()}",
                name = name,
                color = colorInt,
            )
        }
    }

    val isDefault: Boolean = id == ID_DEFAULT
}

/** 按钮显示名：有名字用名字，否则取主题字符串（与 UI 侧 buttonTextCompose 同约定）。 */
fun GestureButton.resolveDisplayName(): String {
    if (name.isNotEmpty()) return name
    return AppContext.get().getString(R.string.gesture_button)
}

/**
 * 空名触钮（历史默认钮）在读路径补实名「触钮」：存量数据不改写，
 * 界面统一读 `name`，兜底不再各处分叉；不带数字，不会与自动命名的「触钮 N」撞名。
 */
internal fun GestureButton.withResolvedName(): GestureButton = if (name.isNotEmpty()) {
    this
} else {
    copy(name = AppContext.get().getString(R.string.gesture_button))
}
