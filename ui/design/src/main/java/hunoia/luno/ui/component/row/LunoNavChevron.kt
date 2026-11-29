package hunoia.luno.ui.component.row

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconSize

/**
 * 行尾「进入下级」的唯一指示符：尖角 `>`（[LunoIcons.ChevronRight]，RTL 自动朝左）。
 *
 * 只表示「这一行点了会进下一级 / 展开选择」，不表示方向；方向语义（角度刻度、手势方向、
 * 图标候选）仍用 `ArrowForward`，两者不要互换。`LunoSettingsRow` 的默认行尾、下拉行、
 * 动作库行尾等统一走这里，避免各页各画一个箭头。
 */
@Composable
fun LunoNavChevron(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentDescription: String? = null,
    size: Dp = RowIconSize,
) {
    Icon(
        imageVector = LunoIcons.ChevronRight.vector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size).then(modifier),
    )
}
