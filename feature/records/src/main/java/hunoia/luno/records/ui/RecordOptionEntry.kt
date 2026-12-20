package hunoia.luno.records.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.RowIconBadgeSize
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.TileInnerPadding

/**
 * 记录 / 待办编辑弹窗输入框下方的单行入口（待办截止 / 提醒、计数时间 / 备注共用）。
 *
 * 无底色可点区 + 圆形图标底 + 简短值 / 预览 + 可选清除键；展开态图标底加浅主色圆底。
 * 按内容宽度排布（空态只占 48dp 命中区），清除键用 36×48 紧凑命中区，和主点击区相邻且命中区不重叠。
 */
@Composable
internal fun RecordOptionEntry(
    imageVector: ImageVector,
    label: String?,
    expanded: Boolean,
    active: Boolean,
    labelColor: Color,
    onClick: () -> Unit,
    onClickLabel: String,
    onClear: (() -> Unit)?,
    clearLabel: String?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier.heightIn(min = MinInteractiveSize),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = MinInteractiveSize)
                .heightIn(min = MinInteractiveSize)
                .pressClickable(onClickLabel = onClickLabel, onClick = onClick),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(RowIconBadgeSize)
                    .clip(CircleShape)
                    .background(
                        if (expanded) scheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = imageVector,
                    contentDescription = null,
                    modifier = Modifier.size(CompactControlIconSize),
                    tint = if (expanded || active) scheme.primary else scheme.onSurfaceVariant,
                )
            }
            if (label != null) {
                Spacer(Modifier.width(TileInnerPadding))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onClear != null && clearLabel != null) {
            PressIconButton(
                onClick = onClear,
                modifier = Modifier
                    .width(SubMinInteractiveSize)
                    .heightIn(min = MinInteractiveSize),
            ) {
                Icon(
                    imageVector = LunoIcons.Close.vector,
                    contentDescription = clearLabel,
                    modifier = Modifier.size(CompactControlIconSize),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
