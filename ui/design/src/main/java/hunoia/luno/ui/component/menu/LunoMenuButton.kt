package hunoia.luno.ui.component.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.DisabledAlpha

/**
 * 菜单触发按钮：内容 + 按下即开（[lunoMenuTrigger]）+ 禁用置灰。
 *
 * 与 [hunoia.luno.ui.component.PressIconButton] 的区别：菜单在**按下**时打开并 carry，
 * 不能挂 `clickable`（否则 UP 还会再触发一次点击、锚点被改写）；按下反馈由菜单本身
 * 出现承担（ui-guidelines §4.4.1）。
 *
 * 默认 `inScrollable = true`（100ms 内滑过 touch slop 让给父级列表滚动，不展开）：
 * 顶栏与列表行内的 ⋮ 用同一套默认值，行内起手滑动不再误触打开菜单；
 * 宿主确定不在滚动容器里（如停靠栏）才显式传 `inScrollable = false` 立即展开。
 */
@Composable
fun LunoMenuButton(
    state: LunoMenuState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    inScrollable: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else DisabledAlpha)
            .lunoMenuTrigger(state = state, enabled = enabled, inScrollable = inScrollable),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** [LunoMenuButton] 的图标快捷入口。 */
@Composable
fun LunoMenuIconButton(
    state: LunoMenuState,
    icon: LunoIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    inScrollable: Boolean = true,
    tint: Color = LocalContentColor.current,
    /** 非空时覆盖默认 24dp 图标尺寸（紧凑工具条用 `CompactControlIconSize`）。 */
    iconSize: Dp? = null,
) {
    LunoMenuButton(state = state, modifier = modifier, enabled = enabled, inScrollable = inScrollable) {
        Icon(
            imageVector = icon.vector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = if (iconSize != null) Modifier.size(iconSize) else Modifier,
        )
    }
}
