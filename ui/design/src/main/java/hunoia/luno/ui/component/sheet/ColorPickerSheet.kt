package hunoia.luno.ui.component.sheet

import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import hunoia.luno.bridge.system.PaletteExtractor
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.ThemeColorKey
import hunoia.luno.config.model.UiAppearancePresets
import hunoia.luno.design.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.input.rememberControlledTextFieldState
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ColorWheelSize
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.displayNameRes
import hunoia.luno.ui.theme.resolveColor
import hunoia.luno.ui.theme.shiftTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt
import android.graphics.Color as AndroidColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerBottomSheet(
    onDismissRequest: () -> Unit,
    onColorSelected: (ColorSelection) -> Unit,
    initialSelection: ColorSelection = ColorSelection.Custom(MaterialTheme.colorScheme.primary),
    /**
     * 复制色值：由调用方注入剪贴板写入（组件库不直接碰平台剪贴板 API，
     * 也不依赖数据层的单口）。为 null 时不展示复制按钮。
     */
    onCopyColor: ((String) -> Unit)? = null,
    /** 初始明度偏移（HCT tone ±）；仅 [onToneOffsetSelected] 非空时生效。 */
    initialToneOffset: Int = 0,
    /** 非空时显示「明度偏移」滑杆（[UiAppearancePresets.LayerToneOffset]），确定时回传。 */
    onToneOffsetSelected: ((Int) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val startColor = when (initialSelection) {
        is ColorSelection.Custom -> initialSelection.color
        is ColorSelection.Theme -> initialSelection.key.resolveColor(scheme)
    }

    var selectedTab by remember(initialSelection) {
        mutableStateOf(if (initialSelection is ColorSelection.Theme) 1 else 0)
    }
    var selectedThemeKey by remember(initialSelection) {
        mutableStateOf((initialSelection as? ColorSelection.Theme)?.key)
    }
    var toneOffset by remember(initialToneOffset) { mutableIntStateOf(initialToneOffset) }
    // 标准色板 / 提取色板里点选的色（ARGB）；点主题色或动圆盘/滑块时清除，让对应控件重新主导。
    var swatchArgb by remember(initialSelection) { mutableStateOf<Int?>(null) }
    var alpha by remember(initialSelection) { mutableFloatStateOf(startColor.alpha) }
    var hue by remember(initialSelection) { mutableFloatStateOf(0f) }
    var saturation by remember(initialSelection) { mutableFloatStateOf(0f) }
    var value by remember(initialSelection) { mutableFloatStateOf(1f) }

    LaunchedEffect(initialSelection) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(startColor.toArgb(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        alpha = startColor.alpha
    }

    val hsvColor by remember { derivedStateOf { Color.hsv(hue, saturation, value) } }
    val resolvedColor by remember(hsvColor, alpha) { derivedStateOf { hsvColor.copy(alpha = alpha) } }
    val previewBase = when (selectedTab) {
        1 -> selectedThemeKey?.resolveColor(scheme) ?: resolvedColor
        else -> swatchArgb?.let { Color(it) } ?: resolvedColor
    }
    // 明度偏移只改预览与输出，不改底下的 HSV 状态：切 tab / 再开选择器不串味。
    val previewColor = previewBase.shiftTone(if (onToneOffsetSelected != null) toneOffset else 0)
    val previewHex = remember(previewColor) { formatHex(previewColor) }
    // 确认可用性：主题档要选了角色、自定义档恒可选（色轮 / 标准色 / 提取色都在此档）。
    val confirmEnabled = when (selectedTab) {
        1 -> selectedThemeKey != null
        else -> true
    }

    // 色板点选后把 HSV / alpha 一并对齐：否则同屏的色轮 / 滑杆仍停在旧值，
    // 随手调一下明度或透明度就会跳回上一个自定义色。
    fun selectSwatch(argb: Int) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        alpha = AndroidColor.alpha(argb) / 255f
        swatchArgb = argb
        selectedTab = 0
    }

    fun confirm() {
        val selection = when (selectedTab) {
            1 -> {
                val key = selectedThemeKey ?: return
                ColorSelection.Theme(key)
            }

            else -> {
                val argb = swatchArgb
                if (argb != null) ColorSelection.Custom(Color(argb)) else ColorSelection.Custom(resolvedColor)
            }
        }
        RecentColors.push(selection.toArgb(scheme))
        onColorSelected(selection)
        onToneOffsetSelected?.invoke(toneOffset)
        onDismissRequest()
    }

    var hexField by remember(initialSelection) { mutableStateOf(formatHex(startColor)) }
    var hexFocused by remember { mutableStateOf(false) }

    // 圆盘/滑块/主题 tab 改变预览色时同步 hex；正在输入时不打断用户。
    LaunchedEffect(previewHex, hexFocused) {
        if (!hexFocused) hexField = previewHex
    }

    fun applyHex(digits: String) {
        if (digits.length != 6 && digits.length != 8) return
        val argb = runCatching { AndroidColor.parseColor("#$digits") }.getOrNull() ?: return
        swatchArgb = null
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        alpha = AndroidColor.alpha(argb) / 255f
        selectedTab = 0
    }

    // 输入框走 TextFieldState（foundation 1.13 起 value/onValueChange 重载弃用）：归一化仍在
    // 这里做，回写由桥接负责（外部值 → state，state 变化 → onValueChange）。
    val hexState = rememberControlledTextFieldState(hexField) { raw ->
        val digits = raw.uppercase(Locale.ROOT)
            .filter { it.isDigit() || it in 'A'..'F' }
            .take(8)
        // 主题 tab 里编辑 hex：先把自定义态对齐到当前预览色再切回，
        // 保证自定义 tab 的圆盘/滑块与输入框内容一致。
        if (selectedTab == 1) {
            val base = previewColor
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(base.toArgb(), hsv)
            hue = hsv[0]
            saturation = hsv[1]
            value = hsv[2]
            alpha = base.alpha
            selectedTab = 0
        }
        hexField = "#$digits"
        applyHex(digits)
    }

    val context = LocalContext.current
    val copiedHint = stringResource(R.string.color_picker_copied)

    val scrollState = rememberScrollState()

    LunoSheet(
        onDismissRequest = onDismissRequest,
        // 动作区在顶部（FlClash sheet 同款）：复制 / 确认进悬浮顶栏胶囊，
        // 关闭走遮罩、返回键与下拉。
        title = stringResource(R.string.color_picker_title),
        actions = {
            if (onCopyColor != null) {
                PressIconButton(
                    onClick = {
                        onCopyColor.invoke(previewHex)
                        showToast(copiedHint)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.color_picker_copy),
                    )
                }
            }
            PressIconButton(
                enabled = confirmEnabled,
                onClick = ::confirm,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.confirm),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    // 内建顶栏是 overlay：首项要主动让开手柄 + 工具行，上滑后再从顶栏后穿过。
                    .padding(
                        top = SheetContentTopPadding,
                        bottom = ListItemVerticalPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(ListSpacing),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ListSpacing),
                ) {
                    Box(
                        modifier = Modifier
                            .size(MinInteractiveSize)
                            .clip(CircleShape)
                            .background(color = previewColor, shape = CircleShape)
                            .border(
                                width = CanvasStrokeWidth,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                    )
                    BasicTextField(
                        state = hexState,
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { hexFocused = it.isFocused },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                        ),
                        decorator = TextFieldDecorator { innerTextField ->
                            Box(
                                modifier = Modifier
                                    .clip(LargeShape)
                                    .background(cardSurfaceColor())
                                    .padding(
                                        horizontal = PageGutter,
                                        vertical = ListItemVerticalPadding,
                                    ),
                            ) {
                                innerTextField()
                            }
                        },
                    )
                }

                // 最近使用色（进程内 MRU，跨页共享）：点选即作为待定自定义色。
                val recent = RecentColors.snapshot()
                if (recent.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        recent.take(12).forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(SubMinInteractiveSize)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(CanvasStrokeWidth, scheme.outlineVariant, CircleShape)
                                    .pressClickable(
                                        onClick = { selectSwatch(argb) },
                                        role = Role.Button,
                                    ),
                            ) {}
                        }
                    }
                }

                // 两档 chip（4 档合并）：主题色一档；自定义一档 = 色轮 + 标准色板同屏，
                // 提取（图片/壁纸）是自定义档内的入口行。chip 不再横滚。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                ) {
                    listOf(
                        stringResource(R.string.color_picker_custom_tab) to 0,
                        stringResource(R.string.color_picker_theme_tab) to 1,
                    ).forEach { (label, index) ->
                        val selected = selectedTab == index
                        Box(
                            modifier = Modifier
                                .heightIn(min = MinInteractiveSize)
                                .clip(CircleShape)
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .pressClickable(onClick = { selectedTab = index }, role = Role.Button)
                                .padding(horizontal = PageGutter),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }

                Crossfade(
                    targetState = selectedTab,
                    label = "colorPickerTab",
                ) { tab ->
                    when (tab) {
                        1 -> Column(
                            verticalArrangement = Arrangement.spacedBy(ListSpacing),
                        ) {
                            ThemeColorPalette(
                                selectedKey = selectedThemeKey,
                                onSelect = {
                                    selectedThemeKey = it
                                    swatchArgb = null
                                },
                            )
                        }

                        else -> Column(
                            verticalArrangement = Arrangement.spacedBy(ListSpacing),
                        ) {
                            StandardColorPalette(
                                selectedArgb = swatchArgb,
                                onSelect = ::selectSwatch,
                            )
                            CustomColorContent(
                                hue = hue,
                                saturation = saturation,
                                value = value,
                                alpha = alpha,
                                onHueSaturationChanged = { newHue, newSaturation ->
                                    hue = newHue
                                    saturation = newSaturation
                                    swatchArgb = null
                                },
                                onValueChanged = {
                                    value = it
                                    swatchArgb = null
                                },
                                onAlphaChanged = {
                                    alpha = it
                                    swatchArgb = null
                                },
                            )
                            ExtractColorEntry(onSelect = ::selectSwatch)
                        }
                    }
                }

                // 明度偏移（容器色阶专用）：在所选颜色上做 HCT tone ± 微调，预览实时反映。
                if (onToneOffsetSelected != null) {
                    val toneRange = UiAppearancePresets.LayerToneOffset
                    ColorSlider(
                        value = toneOffset.toFloat(),
                        onValueChange = { toneOffset = it.roundToInt() },
                        brush = Brush.horizontalGradient(
                            listOf(
                                previewBase.shiftTone(toneRange.first),
                                previewBase.shiftTone(toneRange.last),
                            ),
                        ),
                        label = stringResource(id = R.string.color_picker_tone),
                        valueText = if (toneOffset > 0) "+$toneOffset" else toneOffset.toString(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomColorContent(
    hue: Float,
    saturation: Float,
    value: Float,
    alpha: Float,
    onHueSaturationChanged: (hue: Float, saturation: Float) -> Unit,
    onValueChanged: (Float) -> Unit,
    onAlphaChanged: (Float) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        HsvWheelPicker(
            hue = hue,
            saturation = saturation,
            value = value,
            onHueSaturationChanged = onHueSaturationChanged,
            modifier = Modifier.size(ColorWheelSize),
        )

        // 渐变 Brush 按色相/饱和度缓存：拖动明度时不重建。
        val valueBrush = remember(hue, saturation) {
            Brush.horizontalGradient(
                colors = listOf(Color.Black, Color.hsv(hue, saturation, 1f)),
            )
        }
        ColorSlider(
            value = value,
            onValueChange = onValueChanged,
            brush = valueBrush,
            label = stringResource(R.string.color_picker_value),
            valueText = "${(value * 100).roundToInt()}%",
        )

        val opaque = Color.hsv(hue, saturation, value)
        val alphaBrush = remember(opaque) {
            Brush.horizontalGradient(
                colors = listOf(opaque.copy(alpha = 0f), opaque.copy(alpha = 1f)),
            )
        }
        ColorSlider(
            value = alpha,
            onValueChange = onAlphaChanged,
            brush = alphaBrush,
            label = stringResource(R.string.color_picker_alpha),
            valueText = "${(alpha * 100).roundToInt()}%",
            checker = true,
        )
    }
}

@Composable
private fun ThemeColorPalette(
    selectedKey: ThemeColorKey?,
    onSelect: (ThemeColorKey) -> Unit,
) {
    val keys = ThemeColorKey.entries
    ColorSwatchGrid(count = keys.size) { index, cardModifier ->
        val themeKey = keys[index]
        val color = themeKey.resolveColor()
        ColorSwatchCard(
            color = color,
            name = stringResource(id = themeKey.displayNameRes),
            hex = formatHex(color),
            selected = selectedKey == themeKey,
            onClick = { onSelect(themeKey) },
            modifier = cardModifier,
        )
    }
}

/** alpha = 255 时输出 `#RRGGBB`，否则输出 `#AARRGGBB`。 */
private fun formatHex(color: Color): String {
    val argb = color.toArgb()
    val a = AndroidColor.alpha(argb)
    val r = AndroidColor.red(argb)
    val g = AndroidColor.green(argb)
    val b = AndroidColor.blue(argb)
    return if (a == 255) {
        String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b)
    } else {
        String.format(Locale.ROOT, "#%02X%02X%02X%02X", a, r, g, b)
    }
}

// ---------------------------------------------------------------- 最近使用色

/**
 * 进程内最近使用色（MRU，上限 [Max]，跨页共享）。不落盘：取色器是高频轻交互，
 * 持久化交给调用方（写入自定义调色板 / 配置）承担，这里只做会话内记忆。
 */
internal object RecentColors {
    const val Max = 12
    private val items = mutableListOf<Int>()

    fun snapshot(): List<Int> = items.toList()

    fun push(argb: Int) {
        synchronized(this) {
            items.remove(argb)
            items.add(0, argb)
            while (items.size > Max) items.removeAt(items.size - 1)
        }
    }
}

// ---------------------------------------------------------------- 标准色板

/** Material 500 主色 + 中性灰：ARGB 与色名资源成对，卡片要同时显示两者。 */
private data class StandardSwatch(val argb: Int, val nameRes: Int)

private val StandardMaterialColors: List<StandardSwatch> = listOf(
    StandardSwatch(0xFFF44336.toInt(), R.string.color_picker_swatch_red),
    StandardSwatch(0xFFE91E63.toInt(), R.string.color_picker_swatch_pink),
    StandardSwatch(0xFF9C27B0.toInt(), R.string.color_picker_swatch_purple),
    StandardSwatch(0xFF673AB7.toInt(), R.string.color_picker_swatch_deep_purple),
    StandardSwatch(0xFF3F51B5.toInt(), R.string.color_picker_swatch_indigo),
    StandardSwatch(0xFF2196F3.toInt(), R.string.color_picker_swatch_blue),
    StandardSwatch(0xFF03A9F4.toInt(), R.string.color_picker_swatch_light_blue),
    StandardSwatch(0xFF00BCD4.toInt(), R.string.color_picker_swatch_cyan),
    StandardSwatch(0xFF009688.toInt(), R.string.color_picker_swatch_teal),
    StandardSwatch(0xFF4CAF50.toInt(), R.string.color_picker_swatch_green),
    StandardSwatch(0xFF8BC34A.toInt(), R.string.color_picker_swatch_light_green),
    StandardSwatch(0xFFCDDC39.toInt(), R.string.color_picker_swatch_lime),
    StandardSwatch(0xFFFFEB3B.toInt(), R.string.color_picker_swatch_yellow),
    StandardSwatch(0xFFFFC107.toInt(), R.string.color_picker_swatch_amber),
    StandardSwatch(0xFFFF9800.toInt(), R.string.color_picker_swatch_orange),
    StandardSwatch(0xFFFF5722.toInt(), R.string.color_picker_swatch_deep_orange),
    StandardSwatch(0xFF795548.toInt(), R.string.color_picker_swatch_brown),
    StandardSwatch(0xFF9E9E9E.toInt(), R.string.color_picker_swatch_grey),
    StandardSwatch(0xFF607D8B.toInt(), R.string.color_picker_swatch_blue_grey),
    StandardSwatch(0xFF000000.toInt(), R.string.color_picker_swatch_black),
    StandardSwatch(0xFFFFFFFF.toInt(), R.string.color_picker_swatch_white),
)

@Composable
private fun StandardColorPalette(
    selectedArgb: Int?,
    onSelect: (Int) -> Unit,
) {
    ColorSwatchGrid(count = StandardMaterialColors.size) { index, cardModifier ->
        val swatch = StandardMaterialColors[index]
        ColorSwatchCard(
            color = Color(swatch.argb),
            name = stringResource(swatch.nameRes),
            hex = formatHex(Color(swatch.argb)),
            selected = selectedArgb == swatch.argb,
            onClick = { onSelect(swatch.argb) },
            modifier = cardModifier,
        )
    }
}

// ---------------------------------------------------------------- 提取

@Composable
private fun ExtractColorEntry(
    onSelect: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var swatches by remember { mutableStateOf<List<Int>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val extractingFailed = stringResource(R.string.color_picker_extract_failed)
    // 壁纸直读（WallpaperManager.getDrawable）Android 14 起必抛 SecurityException，
    // Android 13 返回系统默认壁纸：只有持有「所有文件访问」的 app 才能读到真实壁纸。
    // 授权状态在 onResume 重查（从系统设置页授权回来时刷新），见 Permissions 同款模式。
    val lifecycleOwner = LocalLifecycleOwner.current
    var permTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val wallpaperAllowed = remember(permTick) { Environment.isExternalStorageManager() }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    PaletteExtractor.extractFromUri(context, uri)
                }
                busy = false
                if (result.isNullOrEmpty()) showToast(extractingFailed) else swatches = result
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListSpacing),
    ) {
        Text(
            text = stringResource(R.string.color_picker_extract_entry),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            PressIconButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
            ) {
                Icon(Icons.Default.Image, contentDescription = stringResource(R.string.color_picker_extract_image))
            }
            PressIconButton(
                enabled = wallpaperAllowed && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            PaletteExtractor.extractFromWallpaper(context)
                        }
                        busy = false
                        if (result.isNullOrEmpty()) showToast(extractingFailed) else swatches = result
                    }
                },
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = stringResource(R.string.color_picker_extract_wallpaper))
            }
        }
        if (!wallpaperAllowed) {
            Text(
                text = stringResource(R.string.color_picker_extract_wallpaper_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            Text(
                text = stringResource(R.string.color_picker_extract_busy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (swatches.isNotEmpty()) {
            val shown = swatches.take(10)
            ColorSwatchGrid(count = shown.size) { index, cardModifier ->
                val argb = shown[index]
                ColorSwatchCard(
                    color = Color(argb),
                    name = stringResource(R.string.color_picker_extract_swatch, index + 1),
                    hex = formatHex(Color(argb)),
                    selected = false,
                    onClick = { onSelect(argb) },
                    modifier = cardModifier,
                )
            }
        }
    }
}
