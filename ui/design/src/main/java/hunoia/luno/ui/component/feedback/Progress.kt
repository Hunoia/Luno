package hunoia.luno.ui.component.feedback

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import hunoia.luno.ui.theme.trackSurfaceColor

/**
 * 加载 / 进度指示器的唯一出口（ui-guidelines §4.5）。
 *
 * 非确定加载用 M3 1.5 Expressive 的 [LoadingIndicator]：在 `MaterialShapes` 形状序列之间
 * 旋转 + 连续变形。该 API 仍是实验性的，`@OptIn` 只留在本文件：页面 / feature 直接用
 * M3 指示器会被 `UiBoundaryTest` 拦截，避免加载形态再次分裂。
 *
 * 颜色默认取主题 primary；需要跟容器走时显式传色，不在这里猜。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LunoLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    LoadingIndicator(modifier = modifier, color = color)
}

/**
 * 确定进度条：轨道常驻，进度按 [progress]（0f..1f）绘制。
 *
 * 高度由调用方给（波浪需要实际高度，建议用 `ProgressBarHeight` token）；不要塞进
 * 固定 2–3dp 的自绘线槽位，否则波幅无处可去。
 */
@Composable
fun LunoLinearProgress(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = trackSurfaceColor(),
) {
    LinearWavyProgressIndicator(
        progress = progress,
        modifier = modifier,
        color = color,
        trackColor = trackColor,
    )
}
