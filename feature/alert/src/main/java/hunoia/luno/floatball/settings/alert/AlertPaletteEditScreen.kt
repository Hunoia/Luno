package hunoia.luno.floatball.settings.alert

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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.model.ColorSource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.GradientMode
import hunoia.luno.config.model.alert.removePalette
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.EditDiscardDialog
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.rememberEditDraft
import hunoia.luno.ui.component.page.rememberEditPageGuard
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import hunoia.luno.floatball.R as FloatBallR

/**
 * 新建调色板 → 编辑页的等待窗口（ms）：写盘刚完成、配置流可能还没回推到本页，
 * 这里等一次真值再判定「已删除」，避免刚建好就被弹回管理页。
 */
private const val PaletteAppearWaitMs = 900L

private val AlertPaletteDraftSaver = Saver<AlertPalette, Any>(
    save = { JsonSerializer.encodeToString(it) },
    restore = { raw ->
        runCatching {
            JsonSerializer.decodeFromString<AlertPalette>(raw as String)
        }.getOrNull()
    },
)

/**
 * 到达提示·调色板编辑页（自定义）：名称、1–10 色步进器、5×2 色块网格
 * （点选改色 / 长按锁定或复制色值 / 跨行拖拽）、渐变方式（硬分段 / 平滑 / 线性光 / OKLab / 色相环）、
 * 和谐色生成。彩虹不再是独立模式，由「色相环」生成器一键铺满。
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
    val persistedPalette = editor.library.palettes.firstOrNull { it.id == paletteId }

    LaunchedEffect(paletteId) {
        if (persistedPalette == null) {
            val appeared = withTimeoutOrNull(PaletteAppearWaitMs) {
                TuneConfig.action.first { current ->
                    current.floatBall.notificationCapsule.alertLibrary.palettes.any { it.id == paletteId }
                }
            }
            if (appeared == null) onBack() else editor.refresh()
        }
    }
    if (persistedPalette == null) return

    val defaultNewPaletteColor = MaterialTheme.colorScheme.primary.toArgb()
    val draftState = rememberEditDraft(
        paletteId,
        saver = AlertPaletteDraftSaver,
    ) {
        if (persistedPalette.colors.isEmpty()) {
            persistedPalette.copy(colors = listOf(defaultNewPaletteColor))
        } else {
            persistedPalette
        }
    }
    val palette = draftState.draft
    var editingColorIndex by remember { mutableIntStateOf(-1) }
    // 生成 / 增色时不被覆盖的下标（生成期 UI 态，不落盘）；随 id 重置。
    var lockedColors by remember(paletteId) { mutableStateOf(setOf<Int>()) }
    var saving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val editGuard = rememberEditPageGuard(
        dirty = draftState.dirty,
        enabled = !saving,
        onBack = onBack,
    )

    val colorLimitHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_color_limit)
    val lockedTooManyHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_shrink_locked)
    val hexCopiedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_hex_copied)
    val hexCopyFailedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_hex_copy_failed)
    val gradientModeOptions = listOf(
        stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_hard),
        stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_srgb),
        stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_linear),
        stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_oklab),
        stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_hue),
    )

    fun updatePalette(transform: (AlertPalette) -> AlertPalette) {
        draftState.update(transform)
    }

    fun save() {
        if (saving) return
        val current = draftState.draft
        val target = current.copy(name = current.name.trim().ifEmpty { draftState.initial.name })
        if (target == draftState.initial) {
            onBack()
            return
        }
        saving = true
        scope.launch {
            try {
                editor.commitLibrary { currentLibrary ->
                    currentLibrary.copy(
                        palettes = currentLibrary.palettes.map {
                            if (it.id == paletteId) target else it
                        },
                    )
                }
                TuneConfig.syncActionSnapshot()
                draftState.commit()
                onBack()
            } finally {
                saving = false
            }
        }
    }

    fun confirmDelete() {
        if (saving) return
        saving = true
        scope.launch {
            try {
                editor.commitLibrary { it.removePalette(paletteId) }
                clearIndicatorPaletteRefs(paletteId)
                TuneConfig.syncActionSnapshot()
                onBack()
            } finally {
                saving = false
            }
        }
    }

    fun copyColorHex(index: Int) {
        val argb = palette.colors.getOrNull(index) ?: return
        val ok = ClipboardCenter.writeTextImmediate("#%06X".format(argb and 0xFFFFFF), hunoia.luno.clipboard.ClipboardCenter.COLOR_LABEL)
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

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_edit),
        onBack = editGuard.guardedBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = ::save,
                    icon = LunoIcons.Save,
                    contentDescription = stringResource(hunoia.luno.design.R.string.save),
                    contentColor = MaterialTheme.colorScheme.primary,
                    enabled = !saving,
                )
            }
        },
        actions = {
            PressIconButton(
                onClick = { if (!saving) showDeleteConfirm = true },
                enabled = !saving,
            ) {
                Icon(
                    imageVector = LunoIcons.Delete.vector,
                    contentDescription = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_delete,
                    ),
                )
            }
        },
        dialogs = {
            EditDiscardDialog(editGuard)
            if (showDeleteConfirm) {
                ConfirmDialog(
                    title = stringResource(
                        FloatBallR.string.float_ball_capsule_alert_palette_delete_confirm_title,
                        draftState.initial.name,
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
                val pickerArgb = palette.colors.getOrNull(editingColorIndex) ?: defaultNewPaletteColor
                ColorPickerBottomSheet(
                    onDismissRequest = { editingColorIndex = -1 },
                    onCopyColor = { hex -> ClipboardCenter.writeTextImmediate(hex, hunoia.luno.clipboard.ClipboardCenter.COLOR_LABEL) },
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
                                value = palette.name,
                                onValueChange = { name ->
                                    if (!saving) updatePalette { it.copy(name = name) }
                                },
                                placeholder = stringResource(
                                    FloatBallR.string.float_ball_capsule_alert_palette_default_name,
                                ),
                                shape = shape,
                            )
                        }
                        item { shape ->
                            LunoDropdownRow(
                                title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_mode),
                                subtitle = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gradient_mode_subtitle),
                                options = gradientModeOptions,
                                selectedIndex = palette.gradientMode.ordinal,
                                shape = shape,
                                onSelect = { index ->
                                    updatePalette { it.copy(gradientMode = GradientMode.entries[index]) }
                                },
                            )
                        }
                    }
                }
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
                            stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_split),
                            stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_tetradic),
                            stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_mono),
                            stringResource(FloatBallR.string.float_ball_capsule_alert_palette_gen_huering),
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
                                        mode = palette.gradientMode,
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
            }
        }
    }
}
