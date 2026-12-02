package hunoia.luno.ui.component.page

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.glassCapsule
import hunoia.luno.ui.theme.raisedSurfaceColor

/**
 * 越界指示：贴在顶 / 底边缘浮出的一枚胶囊，显示「松手会去哪一页」。
 *
 * 不用振动代替（振动说不出目标页），也不整页跟手：页面骨架在 pager 之外，
 * 两整页同时在场会出现第二个 haze source，违反 ui-guidelines §1 第 7 条。
 * 所以指示层只表达**方向 + 目标 + 是否已到触发点**，真正的转场发生在松手之后。
 *
 * [OverscrollIndicatorState.armed] 时换主色底 —— 这是「松手就进」的唯一信号，不靠文字提示。
 */
@Composable
internal fun OverscrollHintLayer(
    state: OverscrollIndicatorState,
    hazeState: HazeState?,
    edge: OverscrollEdge,
    modifier: Modifier = Modifier,
) {
    val hint = state.hint
    // 只在自己这一侧、且确实在越界时画。
    if (state.edge != edge || hint == null || state.progress <= 0f) return

    val progress by animateFloatAsState(
        targetValue = state.progress,
        animationSpec = tween(MotionSubtle),
        label = "overscrollHintProgress",
    )
    val armed = state.armed
    // 从边缘往屏幕里推一点，越接近触发点推得越深：像被手指带出来的。
    val lift = with(LocalDensity.current) { OverscrollHintSlide.toPx() } * progress
    val container = if (armed) {
        MaterialTheme.colorScheme.primary
    } else {
        // 抬升层：指示浮在页面内容之上，比页色高一档才看得出来（ui-guidelines §2.5）。
        raisedSurfaceColor()
    }
    val content = if (armed) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .padding(horizontal = PageGutter)
            .graphicsLayer {
                translationY = if (edge == OverscrollEdge.Top) -lift else lift
            }
            .alpha(progress)
            .clip(CapsuleShape)
            .then(if (hazeState != null) Modifier.glassCapsule(hazeState) else Modifier)
            // 有 haze 时胶囊自带底色；没有就自己铺一层，避免指示在纯色背景上完全透明。
            .then(if (hazeState == null) Modifier.background(container) else Modifier)
            .padding(horizontal = PageGutter, vertical = OverscrollHintVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = hint.icon.vector,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(OverscrollHintIconSize),
        )
        Spacer(Modifier.width(OverscrollHintGap))
        Text(
            text = hint.label,
            color = content,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 指示胶囊的尺寸与位移（不参与应用档位：它是手势反馈，不是面板 / 浮层）。 */
private val OverscrollHintIconSize = 18.dp
private val OverscrollHintGap = 8.dp
private val OverscrollHintVerticalPadding = 10.dp
private val OverscrollHintSlide = 12.dp
