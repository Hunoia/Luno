package hunoia.luno.ui.home
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aaron.compose.ktx.onSingleClick
import hunoia.luno.R
import hunoia.luno.config.model.GestureButton
import hunoia.luno.config.model.GlobalGestureZone
import hunoia.luno.config.model.SubGesture
import hunoia.luno.gesture.settings.global.globalZoneLabel
import hunoia.luno.ui.component.buttonTextCompose
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.BadgeIconSize
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.toMarkColor
enum class GesturePanelSection {
    TouchButton,
    SubGesture,
    GlobalZone,
}

@Composable
fun GesturePanel(
    gestureButtons: List<GestureButton>,
    subGestures: List<SubGesture>,
    globalZones: List<GlobalGestureZone> = emptyList(),
    expandedSection: GesturePanelSection?,
    onExpandedChange: (GesturePanelSection?) -> Unit,
    onGestureButtonClick: (GestureButton) -> Unit,
    onSubGestureClick: (String) -> Unit,
    onGlobalZoneClick: (String) -> Unit = {},
    onGestureCheckedChange: (GestureButton, Boolean) -> Unit,
    onSubCheckedChange: (SubGesture, Boolean) -> Unit,
    onGlobalZoneCheckedChange: (GlobalGestureZone, Boolean) -> Unit = { _, _ -> },
    onGlobalZoneRename: (GlobalGestureZone) -> Unit = {},
    onAddGesture: () -> Unit,
    onAddSub: () -> Unit,
    onAddGlobalZone: () -> Unit = {},
    onMarkColorClick: (Any) -> Unit,
    onGestureButtonRename: (GestureButton) -> Unit = {},
    onSubGestureRename: (SubGesture) -> Unit = {},
) {
    group(title = stringResource(R.string.home_section_gesture)) {
        SectionHeader(
            title = stringResource(id = hunoia.luno.core.data.R.string.gesture_button),
            expanded = expandedSection == GesturePanelSection.TouchButton,
            addContentDescription = stringResource(id = R.string.add_gesture_button),
            onToggle = { expanded ->
                onExpandedChange(if (expanded) GesturePanelSection.TouchButton else null)
            },
            onAdd = onAddGesture,
        )
        if (expandedSection == GesturePanelSection.TouchButton) {
            gestureButtons.forEach { button ->
                val markColor = button.colorSpec.toMarkColor()
                switchRow(
                    key = button.id,
                    title = button.buttonTextCompose(),
                    checked = button.enabled,
                    onCheckedChange = { onGestureCheckedChange(button, it) },
                    onClick = { onGestureButtonClick(button) },
                    leading = {
                        Row(
                            // Row 默认 Top 对齐，颜色圆(20dp) 与铅笔(24dp) 高度不同会错位，显式居中。
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RenameIcon(onClick = { onGestureButtonRename(button) })
                            Box(
                                modifier = Modifier
                                    .size(MarkColorSize)
                                    .background(color = markColor, shape = CircleShape)
                                    .pressClickable(onClick = { onMarkColorClick(button) }),
                            )
                        }
                    },
                )
            }
        }
        SectionHeader(
            title = stringResource(id = hunoia.luno.gesture.R.string.sub_gesture),
            expanded = expandedSection == GesturePanelSection.SubGesture,
            addContentDescription = stringResource(id = R.string.add_sub_gesture),
            onToggle = { expanded ->
                onExpandedChange(if (expanded) GesturePanelSection.SubGesture else null)
            },
            onAdd = onAddSub,
        )
        if (expandedSection == GesturePanelSection.SubGesture) {
            subGestures.forEach { gesture ->
                switchRow(
                    key = gesture.id,
                    title = gesture.name,
                    checked = gesture.enabled,
                    onCheckedChange = { onSubCheckedChange(gesture, it) },
                    onClick = { onSubGestureClick(gesture.id) },
                    leading = {
                        Row(
                            // 同上：显式居中，避免颜色圆与铅笔错位。
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RenameIcon(onClick = { onSubGestureRename(gesture) })
                            Box(
                                modifier = Modifier
                                    .size(MarkColorSize)
                                    .background(
                                        color = gesture.colorSpec.toMarkColor(),
                                        shape = CircleShape,
                                    )
                                    .pressClickable(onClick = { onMarkColorClick(gesture) }),
                            )
                        }
                    },
                )
            }
        }
        SectionHeader(
            title = stringResource(id = hunoia.luno.gesture.R.string.gesture_global_zone),
            expanded = expandedSection == GesturePanelSection.GlobalZone,
            addContentDescription = stringResource(id = hunoia.luno.gesture.R.string.gesture_global_zone_add),
            onToggle = { expanded ->
                onExpandedChange(if (expanded) GesturePanelSection.GlobalZone else null)
            },
            onAdd = onAddGlobalZone,
        )
        if (expandedSection == GesturePanelSection.GlobalZone) {
            globalZones.forEachIndexed { index, zone ->
                switchRow(
                    key = zone.id,
                    title = globalZoneLabel(zone, index),
                    checked = zone.enabled,
                    onCheckedChange = { onGlobalZoneCheckedChange(zone, it) },
                    onClick = { onGlobalZoneClick(zone.id) },
                    leading = {
                        RenameIcon(onClick = { onGlobalZoneRename(zone) })
                    },
                )
            }
        }
    }
}

/**
 * 一个可折叠分区头：组内一行。展开 / 收起的分区行由调用方按 `expanded` 条件注册，
 * 组 DSL 自动按实际行数算分段形状。
 */
@Composable
private fun LunoGroupScope.SectionHeader(
    title: String,
    expanded: Boolean,
    addContentDescription: String,
    onToggle: (Boolean) -> Unit,
    onAdd: () -> Unit,
) {
    row(
        title = title,
        onClick = { onToggle(!expanded) },
        leading = { SectionArrow(expanded = expanded) },
        trailing = {
            SmallIconAction(
                imageVector = Icons.Filled.Add,
                contentDescription = addContentDescription,
                onClick = onAdd,
                // 分组头右侧空间充足：放大命中区（原 24dp 太小）与图标，去掉点击高亮
                touchSize = 40.dp,
                iconSize = 20.dp,
            )
        },
    )
}

/** 折叠箭头：折叠 -90°、展开 0°（与全库折叠组的旋转区间一致）。 */
@Composable
private fun SectionArrow(expanded: Boolean) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        label = "GestureSectionArrowRotation",
    )
    Icon(
        imageVector = Icons.Filled.ArrowDropDown,
        contentDescription = null,
        modifier = Modifier
            .size(RowIconSize)
            .graphicsLayer { rotationZ = rotation },
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RenameIcon(onClick: () -> Unit) {
    SmallIconAction(
        imageVector = Icons.Filled.Edit,
        contentDescription = stringResource(R.string.rename),
        onClick = onClick,
    )
}

@Composable
private fun SmallIconAction(
    imageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    touchSize: Dp = RowIconSize,
    iconSize: Dp = BadgeIconSize,
) {
    // 铅笔与颜色圆间距仅 8dp，两个 48dp 目标无法共存：行内图标保持 24dp，
    // 分组头右侧的添加按钮由调用方传更大的 touchSize。
    // 统一关 ripple：行本身已经 indication = null，图标再亮一下会显得脏。
    Box(
        modifier = Modifier
            .size(touchSize)
            .onSingleClick(enableRipple = false) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            // 命中区放大后图标仍要与行尾箭头对齐：把多出来的边距补到右侧
            modifier = Modifier
                .size(iconSize)
                .offset(x = (touchSize - RowIconSize) / 2),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
