package hunoia.luno.ui.component.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import hunoia.luno.ui.theme.DisabledAlpha

/**
 * 图标按钮形态的菜单触发器（顶栏 `⋮`、FAB、结果行操作按钮）。
 *
 * 与 [hunoia.luno.ui.component.PressIconButton] 的区别：菜单在**按下**时打开并 carry，
 * 不能挂 `clickable`（否则 UP 还会再触发一次点击、锚点被改写）；因此这里只画图标 +
 * `pressScale` 之外的命中区，按下反馈由菜单本身出现承担（ui-guidelines §4.4.1）。
 */
@Composable
fun LunoMenuButton(
    state: LunoMenuState,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else DisabledAlpha)
            .lunoMenuTrigger(state = state, enabled = enabled, inScrollable = false),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** [LunoMenuButton] 的图标快捷入口。 */
@Composable
fun LunoMenuIconButton(
    state: LunoMenuState,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    LunoMenuButton(state = state, modifier = modifier, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
        )
    }
}
