package hunoia.luno.floatball.settings.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import hunoia.luno.config.model.AlertLimits
import hunoia.luno.config.model.AlertPalette
import hunoia.luno.config.model.rainbowRing
import hunoia.luno.config.model.relativeLuminance
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.PaletteCardStripHeight
import hunoia.luno.ui.theme.PaletteColorGap
import hunoia.luno.ui.theme.PaletteDotSize
import hunoia.luno.ui.theme.PaletteDotSpacing
import hunoia.luno.ui.theme.PaletteHexLabelHeight
import hunoia.luno.ui.theme.PalettePreviewHeight
import hunoia.luno.ui.theme.PaletteStripHeight
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlin.math.roundToInt

/** 5×2 网格的列数（两行最多 10 色）。 */
private const val PaletteColumns = 5

/**
 * 调色板缩略预览：非彩虹 = 一排 / 两排色点（最多 10 色），彩虹 = 色相环渐变条。
 *
 * 10 色时按 5 列换行，不缩小色点（设置行的前置槽位因此会占两行高）。
 */
@Composable
internal fun PalettePreview(
    palette: AlertPalette,
    modifier: Modifier = Modifier,
) {
    if (palette.rainbow) {
        val ring = palette.rainbowRing().map { Color(it) }
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(PalettePreviewHeight)
                .clip(CapsuleShape)
                .background(brush = Brush.horizontalGradient(ring + ring.first())),
        ) {}
        return
    }
    val colors = palette.colors.take(AlertLimits.MaxPaletteColors)
    if (colors.isEmpty()) {
        SingleColorDot(Color(0xFF9E9E9E), modifier)
        return
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(PaletteDotSpacing),
    ) {
        colors.chunked(PaletteColumns).forEach { rowColors ->
            Row(horizontalArrangement = Arrangement.spacedBy(PaletteDotSpacing)) {
                rowColors.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(PaletteDotSize)
                            .clip(CircleShape)
                            .background(Color(argb)),
                    )
                }
            }
        }
    }
}

/** 单色色点（「跟随动效颜色」预览用）。 */
@Composable
internal fun SingleColorDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(PaletteDotSize)
            .clip(CircleShape)
            .background(color),
    )
}

/**
 * 完整色带**示意**：硬分段 = 逐段硬切；渐变 / 彩虹 = 水平渐变（首尾相接）。
 * 管理卡、查看页与编辑页 hero 共用。色带按颜色表完整展开，不代表屏缘角度的真实采样；
 * 硬分段与播放同口径，渐变仅表示插值方向。
 */
@Composable
internal fun PaletteBands(
    palette: AlertPalette,
    modifier: Modifier = Modifier,
    height: Dp = PaletteStripHeight,
    shape: androidx.compose.ui.graphics.Shape = CapsuleShape,
) {
    val colors = if (palette.rainbow) {
        palette.rainbowRing()
    } else {
        palette.colors.take(AlertLimits.MaxPaletteColors)
    }
    if (colors.isEmpty()) {
        Row(
            modifier = modifier
                .height(height)
                .clip(shape)
                .background(trackSurfaceColor()),
        ) {}
        return
    }
    val gradient = palette.rainbow || !palette.hardBands
    if (gradient && colors.size > 1) {
        val ring = colors.map { Color(it) }
        Row(
            modifier = modifier
                .height(height)
                .clip(shape)
                .background(brush = Brush.horizontalGradient(ring + ring.first())),
        ) {}
    } else {
        Row(
            modifier = modifier
                .height(height)
                .clip(shape),
            horizontalArrangement = Arrangement.spacedBy(PaletteColorGap),
        ) {
            colors.forEach { argb ->
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color(argb)))
            }
        }
    }
}

/** 紧凑色条预览（选择行右侧）：彩虹 = 渐变条，其余 = 最多 10 段。 */
@Composable
internal fun PaletteSwatchStrip(
    palette: AlertPalette,
    modifier: Modifier = Modifier,
) {
    PaletteBands(
        palette = palette,
        modifier = modifier.width(PaletteStripHeight * 3),
        height = PaletteStripHeight,
    )
}

/** 逐色硬分段条（编辑页顶部效果条；[gradient] 时改为插值渐变）。 */
@Composable
internal fun PaletteStrip(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    height: Dp = PaletteStripHeight,
    gradient: Boolean = false,
) {
    val list = colors.ifEmpty { listOf(Color(0xFF9E9E9E)) }
    if (gradient && list.size > 1) {
        Row(
            modifier = modifier
                .height(height)
                .clip(CapsuleShape)
                .background(brush = Brush.horizontalGradient(list + list.first())),
        ) {}
    } else {
        Row(
            modifier = modifier
                .height(height)
                .clip(CapsuleShape),
            horizontalArrangement = Arrangement.spacedBy(PaletteColorGap),
        ) {
            list.forEach { color ->
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(color))
            }
        }
    }
}

/**
 * 调色板大卡（单列全宽，photoo 同款）：上部大色带 + 下部名称 / 副信息 + 右侧操作。
 * [subtitle] 由调用方给（分类 · N 色 · 模式）；[trailing] 放收藏 / 分享。
 */
@Composable
internal fun PaletteCard(
    palette: AlertPalette,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val fallbackSubtitle = if (palette.rainbow) {
        stringResource(R.string.float_ball_capsule_alert_palette_rainbow)
    } else {
        val count = stringResource(
            R.string.float_ball_capsule_alert_palette_color_count,
            palette.colors.size,
        )
        if (palette.hardBands) {
            "$count · ${stringResource(R.string.float_ball_capsule_alert_palette_hard_bands)}"
        } else {
            count
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(LargeShape)
            .background(if (selected) scheme.primaryContainer else trackSurfaceColor())
            .then(
                if (onClick != null) {
                    Modifier.pressClickable(onClick = onClick, role = Role.Button)
                } else {
                    Modifier
                },
            )
            .padding(CardInnerSpacing),
    ) {
        PaletteBands(
            palette = palette,
            modifier = Modifier.fillMaxWidth(),
            height = PaletteCardStripHeight,
            shape = LargeShape,
        )
        Spacer(Modifier.height(CardInnerSpacing))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = palette.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle ?: fallbackSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing?.invoke()
        }
    }
}

/** 收藏 / 取消收藏的卡片尾按钮。 */
@Composable
internal fun PaletteFavoriteButton(
    favorite: Boolean,
    onClick: () -> Unit,
) {
    PressIconButton(onClick = onClick) {
        Icon(
            imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = stringResource(
                if (favorite) {
                    R.string.float_ball_capsule_alert_palette_unfavorite
                } else {
                    R.string.float_ball_capsule_alert_palette_favorite
                },
            ),
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 编辑页单色块：点击取色；[locked] 时右下角显示锁角标。
 */
@Composable
internal fun PaletteSwatch(
    color: Color,
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(LargeShape)
            .background(color)
            .border(
                width = CanvasStrokeWidth,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = LargeShape,
            )
            .pressClickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        if (locked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(SubMinInteractiveSize / 2)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = stringResource(R.string.float_ball_capsule_alert_palette_unlock),
                    tint = Color.White,
                    modifier = Modifier.size(CompactControlIconSize),
                )
            }
        }
    }
}

/**
 * 编辑页色块网格：5 列 × 最多 2 行（10 色），每格下方标 HEX。
 *
 * 拖拽用绝对位移映射到行列槽位（不依赖单元格重排后的实时 bounds，避免越拖越偏）：
 * 目标列 = 起始列 + round(dx / 列节距)，目标行 = 起始行 + round(dy / 行节距)；
 * 松手落盘一次 [onMove]。长按先弹菜单（锁定 / 复制色值），继续拖动则收起菜单转拖拽。
 */
@Composable
internal fun PaletteSwatchGrid(
    colors: List<Int>,
    locked: Set<Int>,
    onToggleLock: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onCopyHex: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var preview by remember(colors) {
        mutableStateOf(colors.mapIndexed { i, c -> PaletteSwatchItem(i, c) })
    }
    var draggingUid by remember { mutableStateOf<Int?>(null) }
    var dragFromIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var menuForUid by remember { mutableStateOf<Int?>(null) }
    var clickBlockedUid by remember { mutableStateOf<Int?>(null) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gap = CardInnerSpacing
        val cellWidth = (maxWidth - gap * (PaletteColumns - 1)) / PaletteColumns
        // 大字体下 labelSmall 的行高会变大；格子跟着长高，HEX 不被裁切。
        val hexLabelHeight = with(density) {
            MaterialTheme.typography.labelSmall.lineHeight.toDp()
        }.coerceAtLeast(PaletteHexLabelHeight)
        val cellHeight = cellWidth + hexLabelHeight
        val rows = ((preview.size + PaletteColumns - 1) / PaletteColumns).coerceAtLeast(1)
        val gridHeight = cellHeight * rows + gap * (rows - 1)
        val pitchX = with(density) { (cellWidth + gap).toPx() }
        val pitchY = with(density) { (cellHeight + gap).toPx() }

        fun beginDrag(uid: Int) {
            draggingUid = uid
            dragFromIndex = preview.indexOfFirst { it.uid == uid }
            dragOffset = Offset.Zero
        }

        fun applyDrag(total: Offset) {
            val uid = draggingUid ?: return
            if (preview.isEmpty()) return
            val startCol = dragFromIndex % PaletteColumns
            val startRow = dragFromIndex / PaletteColumns
            val targetCol = (startCol + (total.x / pitchX).roundToInt())
                .coerceIn(0, PaletteColumns - 1)
            val targetRow = (startRow + (total.y / pitchY).roundToInt())
                .coerceIn(0, rows - 1)
            val target = (targetRow * PaletteColumns + targetCol)
                .coerceIn(0, preview.lastIndex)
            val current = preview.indexOfFirst { it.uid == uid }
            if (current < 0) return
            if (current != target) {
                preview = preview.toMutableList().apply { add(target, removeAt(current)) }
            }
            val residualX = total.x - (targetCol - startCol) * pitchX
            val residualY = total.y - (targetRow - startRow) * pitchY
            dragOffset = Offset(
                x = residualX.coerceIn(-pitchX / 2f, pitchX / 2f),
                y = residualY.coerceIn(-pitchY / 2f, pitchY / 2f),
            )
        }

        fun endDrag() {
            val uid = draggingUid
            if (uid != null) {
                val to = preview.indexOfFirst { it.uid == uid }
                if (dragFromIndex >= 0 && to >= 0 && dragFromIndex != to) {
                    onMove(dragFromIndex, to)
                }
            }
            draggingUid = null
            dragFromIndex = -1
            dragOffset = Offset.Zero
        }

        Box(modifier = Modifier.fillMaxWidth().height(gridHeight)) {
            preview.forEachIndexed { index, item ->
                val dragging = item.uid == draggingUid
                val col = index % PaletteColumns
                val row = index / PaletteColumns
                key(item.uid) {
                    Column(
                        modifier = Modifier
                            .offset(
                                x = (cellWidth + gap) * col,
                                y = (cellHeight + gap) * row,
                            )
                            .size(cellWidth, cellHeight)
                            .zIndex(if (dragging) 2f else 0f)
                            .graphicsLayer {
                                if (dragging) {
                                    translationX = dragOffset.x
                                    translationY = dragOffset.y
                                    scaleX = 1.08f
                                    scaleY = 1.08f
                                }
                            }
                            .pointerInput(item.uid) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (awaitLongPressOrCancellation(down.id) == null) {
                                        return@awaitEachGesture
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuForUid = item.uid
                                    clickBlockedUid = item.uid
                                    try {
                                        var total = Offset.Zero
                                        var started = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                change.consume()
                                                break
                                            }
                                            total += change.positionChange()
                                            if (!started) {
                                                if (total.getDistance() <= viewConfiguration.touchSlop) {
                                                    continue
                                                }
                                                started = true
                                                menuForUid = null
                                                beginDrag(item.uid)
                                            }
                                            change.consume()
                                            applyDrag(total)
                                        }
                                        if (started) endDrag()
                                    } finally {
                                        if (clickBlockedUid == item.uid) clickBlockedUid = null
                                    }
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PaletteSwatch(
                            color = Color(item.argb),
                            locked = item.uid in locked,
                            onClick = { if (clickBlockedUid != item.uid) onSelect(item.uid) },
                            modifier = Modifier.size(cellWidth),
                        )
                        Text(
                            text = "#%06X".format(item.argb and 0xFFFFFF),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.height(hexLabelHeight),
                        )
                        val swatchMenu = rememberLunoMenuState()
                        LaunchedEffect(menuForUid) {
                            if (menuForUid == item.uid) swatchMenu.openAt(null) else swatchMenu.dismiss()
                        }
                        LaunchedEffect(swatchMenu.isOpen) {
                            if (!swatchMenu.isOpen && menuForUid == item.uid) menuForUid = null
                        }
                        LunoDropdownMenu(state = swatchMenu) {
                            LunoDropdownMenuItem(
                                text = stringResource(
                                    if (item.uid in locked) {
                                        R.string.float_ball_capsule_alert_palette_unlock
                                    } else {
                                        R.string.float_ball_capsule_alert_palette_lock
                                    },
                                ),
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (item.uid in locked) {
                                            Icons.Default.LockOpen
                                        } else {
                                            Icons.Default.Lock
                                        },
                                        contentDescription = null,
                                    )
                                },
                                onClick = { onToggleLock(item.uid) },
                            )
                            LunoDropdownMenuItem(
                                text = stringResource(R.string.float_ball_capsule_alert_palette_copy_color),
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                onClick = { onCopyHex(item.uid) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 拖拽中的稳定条目：uid = 落盘下标（重复 ARGB 也能区分）。 */
private class PaletteSwatchItem(val uid: Int, val argb: Int)

/**
 * 分类设置页的「调色板」行：缩略预览（无调色板 = 单色回退）+ 当前名 + 点进选择页。
 */
@Composable
internal fun AlertPaletteSettingsRow(
    palette: AlertPalette?,
    fallbackColor: Color,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    LunoSettingsRow(
        title = stringResource(R.string.float_ball_capsule_alert_palette),
        subtitle = palette?.name
            ?: stringResource(R.string.float_ball_capsule_alert_palette_none),
        shape = shape,
        leading = {
            if (palette != null) {
                PalettePreview(palette)
            } else {
                SingleColorDot(fallbackColor)
            }
        },
        onClick = onClick,
    )
}

/** 文本色：按背景亮度选黑 / 白（查看页 / 导出卡共用口径）。 */
internal fun contentColorFor(argb: Int): Color = if (relativeLuminance(argb) > 0.55) Color(0xFF111111) else Color(0xFFF5F5F5)
