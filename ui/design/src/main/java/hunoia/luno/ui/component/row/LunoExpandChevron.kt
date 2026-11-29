package hunoia.luno.ui.component.row

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.icon.LunoIcons

/**
 * 可展开内容的唯一箭头实现：**收起 = 朝右，展开 = 朝下**。
 *
 * 图标本体是向下的 [LunoIcons.ExpandMore]，收起态旋转 -90° 得到朝右。
 * 全库所有「展开 / 收起」箭头都走这里，不要在调用点各写一套角度：
 * 同一语义出现「一处朝下 / 上、一处朝右 / 下」就是这里漏了统一。
 */
@Composable
fun LunoExpandChevron(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentDescription: String? = null,
    size: Dp = RowIconSize,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = tween(MotionSubtle),
        label = "lunoExpandChevron",
    )
    Icon(
        imageVector = LunoIcons.ExpandMore.vector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation },
    )
}
