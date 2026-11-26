package hunoia.luno.ui.component.row

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hunoia.luno.ui.theme.MotionContentIn
import hunoia.luno.ui.theme.MotionSwapOut
import hunoia.luno.ui.theme.expandContentSpec

/**
 * 展开 / 收起内容的唯一实现：可收起组头、可展开动作卡共用。
 *
 * 高度走 [expandContentSpec]（弹簧），透明度只做尾段淡入淡出：**卡内行（大卡分割线风格）
 * 没有自己的背景**，纯裁切会在收缩途中露出一条「没有卡底的部分行」，看起来像闪一下；
 * 淡出把这段藏掉。组卡折叠分区与可展开卡片共用本实现，两处必须一模一样。
 *
 * 收起时内容保留到动画播完（`AnimatedVisibility` 的语义），播完整个节点退出布局，
 * 父级 `Arrangement.spacedBy` 不会在空容器两侧多留一道缝。
 */
@Composable
fun LunoExpandableContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = expanded,
        modifier = modifier,
        enter = expandVertically(animationSpec = expandContentSpec()) +
            fadeIn(tween(MotionContentIn)),
        exit = shrinkVertically(animationSpec = expandContentSpec()) +
            fadeOut(tween(MotionSwapOut)),
    ) {
        content()
    }
}
