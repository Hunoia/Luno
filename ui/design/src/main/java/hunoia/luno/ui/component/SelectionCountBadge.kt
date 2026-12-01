package hunoia.luno.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import hunoia.luno.ui.theme.BadgeVerticalPadding
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.subtleSurfaceColor

/**
 * 选择态工具条的「已选 N」计数徽标：主色数字 + 小胶囊底。
 *
 * 数字的字号 / 颜色与原先的裸数字一致，只补一层背景；底片走 [subtleSurfaceColor]
 * （ui-guidelines §2.2 的「徽标底」token），随主题色阶变化。剪贴板与应用控制的选择
 * 工具条共用这一份，避免两页各写一处。
 *
 * [modifier] 由调用方给布局约束（如 `RowScope.weight(1f)` 把后面的动作推到右边）。
 */
@Composable
fun SelectionCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(CapsuleShape)
                .background(subtleSurfaceColor())
                .padding(horizontal = CardInnerSpacing, vertical = BadgeVerticalPadding),
        )
    }
}
