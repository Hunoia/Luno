package hunoia.luno.ui.component.input
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.SliderInnerPadding
import hunoia.luno.ui.theme.SliderRowMinHeight
import hunoia.luno.ui.theme.SliderThumbWidth
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
private fun SliderSurface(
    text: String,
    modifier: Modifier = Modifier,
    shape: Shape = LargeShape,
    valueDisplay: String? = null,
    sliderValueHint: Pair<String, String>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 外形走组内条目容器：分段风格是独立圆角块，大卡分割线风格由组卡片托底并补分割线。
    LunoGroupItem(shape = shape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SliderRowMinHeight)
                .padding(vertical = ListItemVerticalPadding),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = SliderInnerPadding)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                if (valueDisplay != null) {
                    Spacer(modifier = Modifier.width(CardInnerSpacing))
                    Text(
                        text = valueDisplay,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
            if (sliderValueHint != null) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = SliderInnerPadding)
                        .fillMaxWidth(),
                ) {
                    Text(
                        modifier = Modifier.align(Alignment.CenterStart),
                        text = sliderValueHint.first,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Text(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        text = sliderValueHint.second,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
            content()
        }
    }
}

@Composable
fun LunoTextSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    shape: Shape = LargeShape,
    enabled: Boolean = true,
    sliderValueHint: Pair<String, String>? = null,
    valueDisplay: (@Composable (Float) -> String)? = null,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int? = null,
) {
    // 拖动中的实时值。外部 value 在 onValueChangeFinished 之前不变（松手才落盘），
    // 标签读它会冻住。这里挂 LunoSlider 自己的 localValue，即 steps 量化 /
    // range 钳制后滑块实际显示的那一份。
    var liveValue by remember { mutableFloatStateOf(value) }

    SliderSurface(
        modifier = modifier,
        shape = shape,
        text = text,
        valueDisplay = valueDisplay?.invoke(liveValue),
        sliderValueHint = sliderValueHint,
    ) {
        LunoSlider(
            modifier = Modifier.padding(horizontal = SliderInnerPadding),
            enabled = enabled,
            value = value,
            onValueChange = onValueChange,
            onLiveValueChange = { liveValue = it },
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
        )
    }
}

/**
 * 滑杆共享状态管线：量程 / 档数变化重建 [rememberSliderState]，外部受控值在非拖动时回写，
 * 拖动期间跳过回写（外部可能松手才落盘）。[LunoSlider] 与颜色滑块共用这一份实现。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberLunoSliderState(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    interactionSource: MutableInteractionSource,
    onSyncedValue: ((Float) -> Unit)? = null,
): SliderState {
    val coerced = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val sliderState = key(valueRange, steps) {
        rememberSliderState(
            value = coerced,
            steps = steps,
            trackRange = valueRange,
        )
    }
    var isDragging by remember { mutableStateOf(false) }
    val latestSynced by rememberUpdatedState(onSyncedValue)
    LaunchedEffect(coerced) {
        if (!isDragging) {
            sliderState.value = coerced
            latestSynced?.invoke(coerced)
        }
    }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> isDragging = true
                is DragInteraction.Stop -> isDragging = false
                is PressInteraction.Release, is PressInteraction.Cancel -> isDragging = false
            }
        }
    }
    return sliderState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LunoSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int? = null,
    onLiveValueChange: ((Float) -> Unit)? = null,
) {
    val coercedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val interactionSource = remember { MutableInteractionSource() }
    val stepCount = steps ?: 0
    val safeOnValueChange by rememberUpdatedState(onValueChange)
    val safeOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val safeOnLiveValueChange by rememberUpdatedState(onLiveValueChange)
    // M3 1.5.0 起 stateless Slider 已弃用：拖动中的值由 SliderState 持有。外部 value 在
    // onValueChangeFinished 之前不变（松手才落盘），两者靠共享 helper 里的 LaunchedEffect 对齐。
    val sliderState = rememberLunoSliderState(
        value = coercedValue,
        valueRange = valueRange,
        steps = stepCount,
        interactionSource = interactionSource,
        onSyncedValue = { safeOnLiveValueChange?.invoke(it) },
    )

    Box(modifier = modifier) {
        Slider(
            state = sliderState,
            onValueChange = { value ->
                safeOnLiveValueChange?.invoke(value)
                safeOnValueChange(value)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            onValueChangeFinished = safeOnValueChangeFinished,
            interactionSource = interactionSource,
        )
        if (enabled) {
            // M3 Slider 自带「点轨道跳值」与按下即改值；这里用上层手势层接管：
            // 只有横向拖动才改值，点击不跳值，竖向 / 交叉轴滑动不消费、交给父级滚动。
            // 无障碍调整仍走底层 Slider 的 semantics，不受这层影响。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .horizontalSliderDrag(
                        valueRange = valueRange,
                        steps = stepCount,
                        currentValue = { sliderState.value },
                        interactionSource = interactionSource,
                        onValueChange = { value ->
                            sliderState.value = value
                            safeOnLiveValueChange?.invoke(value)
                            safeOnValueChange(value)
                        },
                        onValueChangeFinished = { safeOnValueChangeFinished?.invoke() },
                    ),
            )
        }
    }
}

/** 滑杆只接受横向拖动：点按不跳值，竖向 / 交叉轴先过阈值时不消费、交给父级滚动。 */
internal fun Modifier.horizontalSliderDrag(
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    currentValue: () -> Float,
    interactionSource: MutableInteractionSource,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    /**
     * 行程换算要扣掉的拇指宽度。必须与调用方**实际画出来的**圆点直径一致：
     * 默认 [SliderThumbWidth] 对应 M3 自带拇指；自绘圆点（如颜色滑杆用
     * `HueBarTouchHeight`）必须显式传入，否则两端各差半个宽度，圆点追不上手指。
     */
    thumbWidth: Dp = SliderThumbWidth,
): Modifier = pointerInput(valueRange, steps, interactionSource, thumbWidth) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val press = PressInteraction.Press(down.position)
        interactionSource.tryEmit(press)
        val baseValue = currentValue()
        val start = down.position
        // M3 轨道两端各留半个 thumb，拖动映射要扣掉，否则指尖没到边值就到底。
        val trackPx = (size.width - thumbWidth.toPx()).coerceAtLeast(1f)
        var dragging = false
        var dragStart: DragInteraction.Start? = null
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.changedToUp()) {
                if (dragging) change.consume()
                break
            }
            val dx = change.position.x - start.x
            val dy = change.position.y - start.y
            if (!dragging) {
                val slop = viewConfiguration.touchSlop
                if (abs(dx) < slop && abs(dy) < slop) continue
                // 交叉轴先过阈值：不消费，父级 verticalScroll 继续接管。
                if (abs(dy) > abs(dx)) {
                    interactionSource.tryEmit(PressInteraction.Cancel(press))
                    return@awaitEachGesture
                }
                dragging = true
                dragStart = DragInteraction.Start()
                interactionSource.tryEmit(dragStart)
            }
            change.consume()
            val raw = baseValue + dx / trackPx * (valueRange.endInclusive - valueRange.start)
            onValueChange(snapToRange(raw, valueRange, steps))
        }
        if (dragging) {
            dragStart?.let { interactionSource.tryEmit(DragInteraction.Stop(it)) }
            onValueChangeFinished()
        }
        interactionSource.tryEmit(PressInteraction.Release(press))
    }
}

internal fun snapToRange(
    raw: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
): Float {
    val clamped = raw.coerceIn(range.start, range.endInclusive)
    if (steps <= 0) return clamped
    val span = range.endInclusive - range.start
    if (span <= 0f) return range.start
    val interval = span / (steps + 1)
    return (range.start + ((clamped - range.start) / interval).roundToInt() * interval)
        .coerceIn(range.start, range.endInclusive)
}
