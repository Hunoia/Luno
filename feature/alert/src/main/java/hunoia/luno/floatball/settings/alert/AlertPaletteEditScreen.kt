package hunoia.luno.floatball.settings.alert

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.removePalette
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoDropdownRow
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.ColorPickerBottomSheet
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.component.sheet.toColorSpec
import hunoia.luno.ui.component.sheet.toInitialSelection
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.PaletteEditorStripHeight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import hunoia.luno.floatball.R as FloatBallR

/**
 * 名称落盘防抖（ms）：输入框每键落盘会把整份 actionSettings 重写一遍，中文 IME 组合期
 * 还会因为写盘回推与组合区刷新打架（丢字 / 光标跳）。停止输入后一次性写。
 */
private const val PaletteNameCommitDebounceMs = 400L

/**
 * 新建调色板 → 编辑页的等待窗口（ms）：写盘刚完成、配置流可能还没回推到本页，
 * 这里等一次真值再判定「已删除」，避免刚建好就被弹回管理页。
 */
private const val PaletteAppearWaitMs = 900L

/**
 * 到达提示·调色板编辑页（自定义）：名称、彩虹开关、1–10 色步进器、5×2 色块网格
 * （点选改色 / 长按锁定或复制色值 / 跨行拖拽）、渐变-硬分段、和谐色生成与彩虹参数。
 *
 * 颜色数量由步进器管理：增色按首个未锁定色生成，减色从末尾丢未锁定色；不再有
 * 「添加颜色 / 移除该色」两个入口（数量是唯一事实源）。
 */
@Composable
fun AlertPaletteEditScreen(
    paletteId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val editor = rememberAlertEditor()
    val palette = editor.library.palettes.firstOrNull { it.id == paletteId }

    LaunchedEffect(paletteId) {
        if (palette == null) {
            val appeared = withTimeoutOrNull(PaletteAppearWaitMs) {
                TuneConfig.action.first { current ->
                    current.floatBall.notificationCapsule.alertLibrary.palettes.any { it.id == paletteId }
                }
            }
            if (appeared == null) onBack() else editor.refresh()
        }
    }
    if (palette == null) return

    var editingColorIndex by remember { mutableIntStateOf(-1) }
    var nameDraft by remember(paletteId) { mutableStateOf(palette.name) }
    // 生成 / 增色时不被覆盖的下标（生成期 UI 态，不落盘）；彩虹模式无意义，随 id 重置。
    var lockedColors by remember(paletteId) { mutableStateOf(setOf<Int>()) }
    var leaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val colorLimitHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_color_limit)
    val lockedTooManyHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_shrink_locked)
    val hexCopiedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_hex_copied)
    val hexCopyFailedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_hex_copy_failed)

    fun updatePalette(transform: (AlertPalette) -> AlertPalette) {
        editor.updateLibrary { current ->
            current.copy(
                palettes = current.palettes.map { p ->
                    if (p.id == paletteId) transform(p) else p
                },
            )
        }
    }

    // 历史 / 外部导入的空色表：至少保留一色，否则步进器与渲染都没有可编辑对象。
    LaunchedEffect(paletteId, palette.colors.isEmpty()) {
        if (palette.colors.isEmpty()) {
            updatePalette { it.copy(colors = listOf(DefaultNewPaletteColor)) }
        }
    }

    /** 待落盘的名称：空 = 无改动（输入被清空时回落原名）。 */
    fun pendingName(): String? {
        val name = nameDraft.trim()
        return if (name.isNotEmpty() && name != palette.name) name else null
    }

    fun commitName() {
        val name = pendingName()
        if (name == null) {
            if (nameDraft.trim().isEmpty()) nameDraft = palette.name
            return
        }
        nameDraft = name
        updatePalette { it.copy(name = name) }
    }

    fun commitNameAndBack() {
        if (leaving) return
        leaving = true
        val name = pendingName()
        if (name == null) {
            onBack()
            return
        }
        scope.launch {
            persistLibraryNow { current ->
                current.copy(
                    palettes = current.palettes.map {
                        if (it.id == paletteId) it.copy(name = name) else it
                    },
                )
            }
            TuneConfig.syncActionSnapshot()
            onBack()
        }
    }

    fun confirmDelete() {
        if (leaving) return
        leaving = true
        scope.launch {
            persistLibraryNow { it.removePalette(paletteId) }
            clearIndicatorPaletteRefs(paletteId)
            TuneConfig.syncActionSnapshot()
            onBack()
        }
    }

    fun copyColorHex(index: Int) {
        val argb = palette.colors.getOrNull(index) ?: return
        val ok = ClipboardCenter.writeTextImmediate("#%06X".format(argb and 0xFFFFFF), "Luno color")
        showToast(if (ok) hexCopiedHint else hexCopyFailedHint)
    }

    fun decreaseCount() {
        val target = palette.colors.size - 1
        if (target < 1) return
        val result = shrinkPaletteColors(palette.colors, lockedColors, target)
        updatePalette { it.copy(colors = result.colors) }
        lockedColors = result.locked
        if (result.colors.size > target) showToast(lockedTooManyHint)
        if (editingColorIndex >= result.colors.size) editingColorIndex = -1
    }

    fun increaseCount() {
        val target = palette.colors.size + 1
        if (target > AlertLimits.MaxPaletteColors) return
        val next = growPaletteColors(palette.colors, lockedColors, target)
        if (next.size == palette.colors.size) return
        updatePalette { it.copy(colors = next) }
    }

    LaunchedEffect(nameDraft, palette.id) {
        if (pendingName() != null) {
            delay(PaletteNameCommitDebounceMs)
            commitName()
        }
    }

    BackHandler { commitNameAndBack() }

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_edit),
        onBack = { commitNameAndBack() },
        actions = {
            PressIconButton(onClick = { showDeleteConfirm = true }) {
                Icon(
                    imageVector = LunoIcons.Delete.vector,
                    contentDescription = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_delete,
                    ),
                )
            }
        },
        dialogs = {
            if (showDeleteConfirm) {
                ConfirmDialog(
                    title = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm_title,
                        palette.name,
                    ),
                    text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_delete_subtitle),
                    confirmLabel = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm,
                    ),
                    destructive = true,
                    onDismissRequest = { showDeleteConfirm = false },
                    onConfirm = {
                        showDeleteConfirm = false
                        confirmDelete()
                    },
                )
            }
        },
        sheets = {
            if (editingColorIndex >= 0) {
                val scheme = MaterialTheme.colorScheme
                val pickerArgb = palette.colors.getOrNull(editingColorIndex) ?: DefaultNewPaletteColor
                ColorPickerBottomSheet(
                    onDismissRequest = { editingColorIndex = -1 },
                    onCopyColor = { hex -> ClipboardCenter.writeTextImmediate(hex, "Luno color") },
                    initialSelection = ColorSpec(
                        source = ColorSource.Custom,
                        customColor = pickerArgb,
                    ).toInitialSelection(scheme = scheme, primaryFallback = false),
                    onColorSelected = { selection ->
                        val argb = selection.toColorSpec(scheme).customColor
                        updatePalette { p ->
                            val index = editingColorIndex
                                .coerceIn(0, p.colors.lastIndex.coerceAtLeast(0))
                            if (p.colors.isEmpty()) {
                                p
                            } else {
                                p.copy(colors = p.colors.toMutableList().also { it[index] = argb })
                            }
                        }
                        editingColorIndex = -1
                    },
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "basic") {
                    group {
                        item { shape ->
                            LunoInputRow(
                                label = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_name),
                                value = nameDraft,
                                onValueChange = { nameDraft = it },
                                placeholder = stringResource(
                                    FloatBallR.string.float_ball_capsule_alert_palette_default_name,
                                ),
                                shape = shape,
                                modifier = Modifier.onFocusChanged {
                                    if (!it.isFocused) commitName()
                                },
                            )
                        }
                        switchRow(
                            title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow),
                            subtitle = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_subtitle),
                            checked = palette.rainbow,
                            onCheckedChange = { checked -> updatePalette { it.copy(rainbow = checked) } },
                        )
                        if (!palette.rainbow) {
                            switchRow(
                                title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_hard_bands),
                                subtitle = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_hard_bands_subtitle),
                                checked = palette.hardBands,
                                onCheckedChange = { checked ->
                                    updatePalette { it.copy(hardBands = checked) }
                                },
                            )
                        }
                    }
                }
                if (!palette.rainbow) {
                    item(key = "colors") {
                        group(
                            title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_colors),
                            subtitle = colorLimitHint,
                        ) {
                            val allLocked = lockedColors.size >= palette.colors.size
                            val generateOptions = listOf(
                                stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_analogous),
                                stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_complementary),
                                stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_triadic),
                                stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_shades),
                            )
                            // 数量步进器：颜色数是唯一事实源，新增 / 移除不再单独存在。
                            item { shape ->
                                LunoGroupItem(shape = shape) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(CardInnerSpacing),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(
                                                    FloatBallR.string.float_ball_capsule_alert_palette_color_count_label,
                                                ),
                                                style = MaterialTheme.typography.titleMedium,
                                            )
                                            Text(
                                                text = stringResource(
                                                    FloatBallR.string.float_ball_capsule_alert_palette_color_count_value,
                                                    palette.colors.size,
                                                    AlertLimits.MaxPaletteColors,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        PressIconButton(
                                            onClick = ::decreaseCount,
                                            enabled = palette.colors.size > 1,
                                        ) {
                                            Icon(
                                                imageVector = LunoIcons.Remove.vector,
                                                contentDescription = stringResource(
                                                    FloatBallR.string.float_ball_capsule_alert_palette_color_less,
                                                ),
                                            )
                                        }
                                        PressIconButton(
                                            onClick = ::increaseCount,
                                            enabled = palette.colors.size < AlertLimits.MaxPaletteColors && !allLocked,
                                        ) {
                                            Icon(
                                                imageVector = LunoIcons.Add.vector,
                                                contentDescription = stringResource(
                                                    FloatBallR.string.float_ball_capsule_alert_palette_color_more,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                            item { shape ->
                                LunoGroupItem(shape = shape) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(CardInnerSpacing),
                                        verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                                    ) {
                                        PaletteStrip(
                                            colors = palette.colors
                                                .take(AlertLimits.MaxPaletteColors)
                                                .map { Color(it) },
                                            modifier = Modifier.fillMaxWidth(),
                                            height = PaletteEditorStripHeight,
                                            gradient = !palette.hardBands,
                                        )
                                        PaletteSwatchGrid(
                                            colors = palette.colors.take(AlertLimits.MaxPaletteColors),
                                            locked = lockedColors,
                                            onToggleLock = { index ->
                                                lockedColors = if (index in lockedColors) {
                                                    lockedColors - index
                                                } else {
                                                    lockedColors + index
                                                }
                                            },
                                            onSelect = { editingColorIndex = it },
                                            onCopyHex = ::copyColorHex,
                                            onMove = { from, to ->
                                                updatePalette { p ->
                                                    p.copy(
                                                        colors = movePaletteColor(p.colors, from, to),
                                                    )
                                                }
                                                lockedColors = remapLockedColors(lockedColors, from, to)
                                            },
                                        )
                                        Text(
                                            text = stringResource(
                                                FloatBallR.string.float_ball_capsule_alert_palette_colors_hint,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            item { shape ->
                                LunoDropdownRow(
                                    title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_generate),
                                    subtitle = stringResource(
                                        if (allLocked) {
                                            FloatBallR.string.float_ball_capsule_alert_palette_generate_locked_all
                                        } else {
                                            FloatBallR.string.float_ball_capsule_alert_palette_generate_subtitle
                                        },
                                    ),
                                    options = generateOptions,
                                    selectedIndex = -1,
                                    enabled = !allLocked,
                                    shape = shape,
                                    onSelect = { index ->
                                        val base = palette.colors.indices
                                            .firstOrNull { it !in lockedColors }
                                            ?.let { palette.colors.getOrNull(it) }
                                        if (base != null) {
                                            val next = generatePalette(
                                                baseArgb = base,
                                                algo = PaletteGenerateAlgo.entries[index],
                                                count = palette.colors.size,
                                            )
                                            updatePalette { p ->
                                                p.copy(
                                                    colors = p.colors.mapIndexed { i, c ->
                                                        if (i in lockedColors) c else next.getOrNull(i) ?: c
                                                    },
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else {
                    item(key = "rainbowParams") {
                        group(title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_params)) {
                            item { _ ->
                                PalettePreview(
                                    palette = palette,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(all = CardInnerSpacing),
                                )
                            }
                            item { shape ->
                                AlertKnobSlider(
                                    label = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_offset),
                                    value = palette.rainbowHueOffset,
                                    range = 0..359,
                                    display = { "${it.roundToInt()}°" },
                                    shape = shape,
                                    onCommit = { v ->
                                        updatePalette { p -> p.copy(rainbowHueOffset = v) }
                                    },
                                )
                            }
                            item { shape ->
                                AlertKnobSlider(
                                    label = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_sat_min),
                                    value = palette.rainbowSatMin,
                                    range = 0..100,
                                    display = { "${it.roundToInt()}%" },
                                    shape = shape,
                                    onCommit = { v ->
                                        updatePalette { p ->
                                            p.copy(rainbowSatMin = v.coerceAtMost(p.rainbowSatMax))
                                        }
                                    },
                                )
                            }
                            item { shape ->
                                AlertKnobSlider(
                                    label = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_sat_max),
                                    value = palette.rainbowSatMax,
                                    range = 0..100,
                                    display = { "${it.roundToInt()}%" },
                                    shape = shape,
                                    onCommit = { v ->
                                        updatePalette { p ->
                                            p.copy(rainbowSatMax = v.coerceAtLeast(p.rainbowSatMin))
                                        }
                                    },
                                )
                            }
                            item { shape ->
                                AlertKnobSlider(
                                    label = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_val_min),
                                    value = palette.rainbowValMin,
                                    range = 0..100,
                                    display = { "${it.roundToInt()}%" },
                                    shape = shape,
                                    onCommit = { v ->
                                        updatePalette { p ->
                                            p.copy(rainbowValMin = v.coerceAtMost(p.rainbowValMax))
                                        }
                                    },
                                )
                            }
                            item { shape ->
                                AlertKnobSlider(
                                    label = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_val_max),
                                    value = palette.rainbowValMax,
                                    range = 0..100,
                                    display = { "${it.roundToInt()}%" },
                                    shape = shape,
                                    onCommit = { v ->
                                        updatePalette { p ->
                                            p.copy(rainbowValMax = v.coerceAtLeast(p.rainbowValMin))
                                        }
                                    },
                                )
                            }
                            switchRow(
                                title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_rainbow_reverse),
                                checked = palette.rainbowReverse,
                                onCheckedChange = { checked ->
                                    updatePalette { it.copy(rainbowReverse = checked) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 新增颜色的起始色（与「新建调色板」的默认色一致）。 */
private val DefaultNewPaletteColor = 0xFFE53935.toInt()
