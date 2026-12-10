package hunoia.luno.runtime.pointer

import androidx.compose.ui.geometry.Offset
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.clampPointerPoint
import hunoia.luno.config.model.followPoint
import hunoia.luno.config.model.initialPoint
import kotlin.math.hypot

/** 光标初始位置：不跟随 / 无触点时的归一化落点。 */
fun pointerInitialPosition(
    settings: GestureSettings.Pointer,
): Offset {
    val point = settings.initialPoint(DensityProvider.screenWidthPx, DensityProvider.screenHeightPx)
    return Offset(point.x, point.y)
}

/** 跟随触发点：叠加按四分区镜像后的偏移，再夹进屏内。 */
fun pointerFollowPosition(
    trigger: Offset,
    settings: GestureSettings.Pointer,
): Offset {
    val point = settings.followPoint(
        triggerX = trigger.x,
        triggerY = trigger.y,
        screenWidthPx = DensityProvider.screenWidthPx,
        screenHeightPx = DensityProvider.screenHeightPx,
    )
    return Offset(point.x, point.y)
}

/** 有触点且开启跟随时落 [pointerFollowPosition]，否则退回配置的初始位置。 */
fun pointerStartPosition(settings: GestureSettings.Pointer, trigger: Offset?): Offset = if (settings.followTrigger && trigger != null && trigger.x.isFinite() && trigger.y.isFinite()) {
    pointerFollowPosition(trigger, settings)
} else {
    pointerInitialPosition(settings)
}

/**
 * 指针移动映射：低速精修、高速快移（precisionFactor），叠加灵敏度与加速曲线。
 *
 * 速度按「位移 / 两次事件间隔」计算（px/ms），再换算到 60Hz 参考帧：
 * 同一段手指轨迹无论触控采样率是 60Hz 还是 120Hz，光标位移都一致。
 * 手指挪动 1px，光标挪动 sensitivity × precision × (1 + acceleration×speed) px。
 */
fun movePointerCursor(
    position: Offset,
    dragAmount: Offset,
    settings: GestureSettings.Pointer,
    elapsedMs: Long,
): Offset {
    val delta = pointerDragDelta(dragAmount, elapsedMs, settings)
    if (delta == Offset.Zero) return position
    return clampPointerPosition(position + delta)
}

/** 纯映射（不夹屏）：便于单测采样率无关性与加速曲线。 */
internal fun pointerDragDelta(
    dragAmount: Offset,
    elapsedMs: Long,
    settings: GestureSettings.Pointer,
): Offset {
    val distance = hypot(dragAmount.x, dragAmount.y)
    if (distance < 0.1f) return Offset.Zero
    val dtMs = elapsedMs.coerceIn(1L, 50L).toFloat()
    // px/ms 换算回 60Hz 参考帧的「每帧位移」，保持旧手感标定。
    val referenceDistance = distance / dtMs * ReferenceFrameMs
    val precisionFactor = 0.38f + (referenceDistance / PrecisionDistancePx).coerceIn(0f, 1f) * 0.62f
    val factor = 1f + settings.acceleration * (referenceDistance / AccelerationDistancePx).coerceAtMost(2f)
    return Offset(
        x = dragAmount.x * settings.sensitivityX * precisionFactor * factor,
        y = dragAmount.y * settings.sensitivityY * precisionFactor * factor,
    )
}

private const val ReferenceFrameMs = 16.7f
private const val PrecisionDistancePx = 36f
private const val AccelerationDistancePx = 80f

fun clampPointerPosition(position: Offset): Offset {
    val point = clampPointerPoint(
        x = position.x,
        y = position.y,
        screenWidthPx = DensityProvider.screenWidthPx,
        screenHeightPx = DensityProvider.screenHeightPx,
    )
    return Offset(point.x, point.y)
}
