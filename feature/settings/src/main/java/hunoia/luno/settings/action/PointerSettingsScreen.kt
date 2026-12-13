package hunoia.luno.settings.action

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.defaults.GestureSettingsDefaults
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.GestureSettings
import hunoia.luno.config.model.PointerCursorStyle
import hunoia.luno.config.model.PointerTrailStyle
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.settings.R
import hunoia.luno.ui.component.PointerCursor
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.HairlineBorderWidth
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PaletteDotSize
import hunoia.luno.ui.theme.PointerPreviewHeight
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.toMarkColor
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 指针设置页：起始位置、移动手感、光标外观、拖尾。
 * 独立页面而非底部弹层：滑杆多，弹层会与下滑关闭抢手势、文案也挤。
 * 调整位置行按 [GestureSettings.Pointer.followTrigger] 打开「跟随偏移」或「初始位置」调整页。
 */
@Composable
fun PointerSettingsScreen(
    onBack: () -> Unit,
    onAdjustPosition: (follow: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val gesture by TuneConfig.gesture.collectAsStateWithLifecycle(initialValue = TuneConfig.latestGesture())
    val pointer = gesture.pointer
    var draft by remember(pointer) { mutableStateOf(pointer) }
    var showColorPicker by remember { mutableStateOf(false) }

    fun commit(next: GestureSettings.Pointer) {
        draft = next
        scope.launch { TuneConfig.updateGesture { it.copy(pointer = next) } }
    }

    LunoPage(
        title = stringResource(R.string.pointer_settings_title),
        onBack = onBack,
    ) {
        column {
            section(title = stringResource(R.string.pointer_group_start)) {
                switchRow(
                    title = stringResource(R.string.pointer_follow_trigger),
                    subtitle = stringResource(R.string.pointer_follow_trigger_hint),
                    checked = draft.followTrigger,
                    onCheckedChange = { checked -> commit(draft.copy(followTrigger = checked)) },
                )
                row(
                    icon = LunoIcons.Adjust,
                    title = stringResource(R.string.pointer_adjust_position),
                    subtitle = if (draft.followTrigger) {
                        stringResource(
                            R.string.pointer_follow_offset_summary,
                            (draft.followOffsetXRatio * 100).roundToInt(),
                            (draft.followOffsetYRatio * 100).roundToInt(),
                        )
                    } else {
                        stringResource(
                            R.string.pointer_initial_summary,
                            (draft.initialXRatio * 100).roundToInt(),
                            (draft.initialYRatio * 100).roundToInt(),
                        )
                    },
                    onClick = { onAdjustPosition(draft.followTrigger) },
                )
            }
            section(title = stringResource(R.string.pointer_group_motion)) {
                sliderRow(
                    value = draft.sensitivityX,
                    onValueChange = { draft = draft.copy(sensitivityX = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_sensitivity_x_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_sensitivity_x, it) },
                    valueRange = 0.5f..4f,
                )
                sliderRow(
                    value = draft.sensitivityY,
                    onValueChange = { draft = draft.copy(sensitivityY = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_sensitivity_y_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_sensitivity_y, it) },
                    valueRange = 0.5f..4f,
                )
                sliderRow(
                    value = draft.acceleration,
                    onValueChange = { draft = draft.copy(acceleration = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_acceleration_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_acceleration, it) },
                    valueRange = 0f..2f,
                )
            }
            section(title = stringResource(R.string.pointer_group_cursor)) {
                // 光标大小是 Int：本地浮点过渡，松手取整提交；预览跟随本地值即时变化。
                var localCursorSize by remember(draft.cursorSizeDp) {
                    mutableFloatStateOf(draft.cursorSizeDp.toFloat())
                }
                item(key = "pointer_cursor_preview") { shape ->
                    PointerPreviewCard(
                        settings = draft.copy(cursorSizeDp = localCursorSize.roundToInt()),
                        shape = shape,
                        hint = stringResource(R.string.pointer_cursor_preview_hint),
                    )
                }
                dropdownRow(
                    title = stringResource(R.string.pointer_cursor_style_plain),
                    options = PointerCursorStyle.entries.map { style ->
                        stringResource(
                            when (style) {
                                PointerCursorStyle.RING -> R.string.pointer_cursor_style_ring
                                PointerCursorStyle.RING_DOT -> R.string.pointer_cursor_style_ring_dot
                                PointerCursorStyle.CROSSHAIR -> R.string.pointer_cursor_style_crosshair
                                PointerCursorStyle.DOT -> R.string.pointer_cursor_style_dot
                                PointerCursorStyle.ARROW -> R.string.pointer_cursor_style_arrow
                            },
                        )
                    },
                    selectedIndex = PointerCursorStyle.entries.indexOf(draft.cursorStyle),
                    onSelect = { index ->
                        commit(draft.copy(cursorStyle = PointerCursorStyle.entries[index]))
                    },
                )
                sliderRow(
                    value = localCursorSize,
                    onValueChange = { localCursorSize = it },
                    onValueChangeFinished = {
                        commit(draft.copy(cursorSizeDp = localCursorSize.roundToInt()))
                    },
                    text = stringResource(id = R.string.pointer_cursor_size_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_cursor_size, it.roundToInt()) },
                    valueRange = 12f..64f,
                )
                sliderRow(
                    value = draft.cursorAlpha,
                    onValueChange = { draft = draft.copy(cursorAlpha = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_cursor_alpha_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_cursor_alpha, (it * 100).roundToInt()) },
                    valueRange = 0.2f..1f,
                )
                row(
                    title = stringResource(R.string.pointer_cursor_color_plain),
                    subtitle = if (draft.cursorColor.isUnset || draft.cursorColor.source == ColorSource.Theme) {
                        stringResource(R.string.pointer_cursor_color_theme)
                    } else {
                        stringResource(R.string.pointer_cursor_color_custom)
                    },
                    onClick = { showColorPicker = true },
                    trailing = {
                        Box(
                            modifier = Modifier
                                .size(PaletteDotSize)
                                .clip(CircleShape)
                                .background(draft.cursorColor.toMarkColor())
                                .border(HairlineBorderWidth, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        )
                    },
                )
                switchRow(
                    title = stringResource(R.string.pointer_cursor_contrast_plain),
                    subtitle = stringResource(R.string.pointer_cursor_contrast_hint),
                    checked = draft.cursorContrast,
                    onCheckedChange = { checked -> commit(draft.copy(cursorContrast = checked)) },
                )
                row(
                    icon = LunoIcons.Refresh,
                    title = stringResource(R.string.pointer_cursor_reset),
                    subtitle = stringResource(R.string.pointer_cursor_reset_hint),
                    onClick = {
                        commit(
                            draft.copy(
                                cursorStyle = PointerCursorStyle.RING,
                                cursorSizeDp = GestureSettingsDefaults.PointerCursorSizeDp,
                                cursorAlpha = GestureSettingsDefaults.PointerCursorAlpha,
                                cursorColor = ColorSpec.Unset,
                                cursorContrast = GestureSettingsDefaults.PointerCursorContrast,
                            ),
                        )
                    },
                )
            }
            section(title = stringResource(R.string.pointer_group_trail)) {
                switchRow(
                    title = stringResource(R.string.pointer_trail_enabled_plain),
                    subtitle = stringResource(R.string.pointer_trail_enabled_hint),
                    checked = draft.trailEnabled,
                    onCheckedChange = { checked -> commit(draft.copy(trailEnabled = checked)) },
                )
                dropdownRow(
                    title = stringResource(R.string.pointer_trail_style_plain),
                    options = PointerTrailStyle.entries.map { style ->
                        stringResource(
                            when (style) {
                                PointerTrailStyle.RIBBON -> R.string.pointer_trail_style_ribbon
                                PointerTrailStyle.GLOW -> R.string.pointer_trail_style_glow
                                PointerTrailStyle.DOTS -> R.string.pointer_trail_style_dots
                            },
                        )
                    },
                    selectedIndex = PointerTrailStyle.entries.indexOf(draft.trailStyle),
                    onSelect = { index -> commit(draft.copy(trailStyle = PointerTrailStyle.entries[index])) },
                    enabled = draft.trailEnabled,
                )
                sliderRow(
                    value = draft.trailLengthScale,
                    onValueChange = { draft = draft.copy(trailLengthScale = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_trail_length_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_trail_length, it) },
                    valueRange = 0.5f..2.5f,
                    enabled = draft.trailEnabled,
                )
                sliderRow(
                    value = draft.trailWidthScale,
                    onValueChange = { draft = draft.copy(trailWidthScale = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_trail_width_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_trail_width, it) },
                    valueRange = 0.4f..2f,
                    enabled = draft.trailEnabled,
                )
                sliderRow(
                    value = draft.trailAlpha,
                    onValueChange = { draft = draft.copy(trailAlpha = it) },
                    onValueChangeFinished = { commit(draft) },
                    text = stringResource(id = R.string.pointer_trail_alpha_plain),
                    valueDisplay = { stringResource(id = R.string.pointer_trail_alpha, (it * 100).roundToInt()) },
                    valueRange = 0.2f..1f,
                    enabled = draft.trailEnabled,
                )
                switchRow(
                    title = stringResource(R.string.pointer_trail_follow_cursor),
                    subtitle = stringResource(R.string.pointer_trail_follow_cursor_hint),
                    checked = draft.trailFollowCursorColor,
                    onCheckedChange = { checked -> commit(draft.copy(trailFollowCursorColor = checked)) },
                    enabled = draft.trailEnabled,
                )
                row(
                    icon = LunoIcons.Refresh,
                    title = stringResource(R.string.pointer_trail_reset),
                    subtitle = stringResource(R.string.pointer_trail_reset_hint),
                    onClick = {
                        commit(
                            draft.copy(
                                trailEnabled = GestureSettingsDefaults.PointerTrailEnabled,
                                trailStyle = PointerTrailStyle.RIBBON,
                                trailLengthScale = GestureSettingsDefaults.PointerTrailLengthScale,
                                trailWidthScale = GestureSettingsDefaults.PointerTrailWidthScale,
                                trailAlpha = GestureSettingsDefaults.PointerTrailAlpha,
                                trailFollowCursorColor = GestureSettingsDefaults.PointerTrailFollowCursorColor,
                            ),
                        )
                    },
                )
            }
        }
    }

    if (showColorPicker) {
        val scheme = MaterialTheme.colorScheme
        ColorPickerBottomSheet(
            onDismissRequest = { showColorPicker = false },
            initialSelection = draft.cursorColor.toInitialSelection(scheme, primaryFallback = true),
            onColorSelected = { selection ->
                commit(draft.copy(cursorColor = selection.toColorSpec(scheme)))
                showColorPicker = false
            },
        )
    }
}

/**
 * 光标实时预览：样式 / 大小 / 颜色 / 拖尾直接取自 draft，点一下播放一次点击脉冲。
 * 开启拖尾时沿 8 字轨迹循环，速度自然变化，能看出拖尾长度与形态。
 */
@Composable
private fun PointerPreviewCard(
    settings: GestureSettings.Pointer,
    shape: Shape,
    hint: String,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var pulseKey by remember { mutableIntStateOf(0) }
    var demoPosition by remember { mutableStateOf(Offset.Unspecified) }
    val density = LocalDensity.current
    LaunchedEffect(size, settings.trailEnabled) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val centerX = size.width / 2f
        // 略偏上：箭头从尖端向右下展开，给箭身留出空间。
        val centerY = size.height * 0.42f
        if (!settings.trailEnabled) {
            demoPosition = Offset(centerX, centerY)
            return@LaunchedEffect
        }
        val amplitudeX = size.width * 0.30f
        val amplitudeY = size.height * 0.13f
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val seconds = (now - startNanos) / 1_000_000_000f
                val phase = seconds * 2f * PI.toFloat() / PreviewLoopSeconds
                demoPosition = Offset(
                    x = centerX + amplitudeX * sin(phase),
                    y = centerY + amplitudeY * sin(phase) * cos(phase),
                )
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PointerPreviewHeight)
            .clip(shape)
            .background(cardSurfaceColor())
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures { pulseKey += 1 }
            },
    ) {
        if (size.width > 0 && size.height > 0) {
            val raw = if (demoPosition.x.isFinite() && demoPosition.y.isFinite()) {
                demoPosition
            } else {
                Offset(size.width / 2f, size.height / 2f)
            }
            // 箭头从尖端向右下展开：预览里把尖端往左上让一点，箭身就不会压到底部提示。
            val arrowShift = if (settings.cursorStyle == PointerCursorStyle.ARROW) {
                val radiusPx = settings.cursorSizeDp * density.density / 2f
                Offset(radiusPx * 0.8f, radiusPx * 1.2f)
            } else {
                Offset.Zero
            }
            val position = raw - arrowShift
            PointerCursor(
                position = position,
                modifier = Modifier.fillMaxSize(),
                settings = settings,
                clickPulseKey = pulseKey,
                trailEnabled = settings.trailEnabled,
            )
        }
        Text(
            text = hint,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = ListItemVerticalPadding),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val PreviewLoopSeconds = 4.5f
