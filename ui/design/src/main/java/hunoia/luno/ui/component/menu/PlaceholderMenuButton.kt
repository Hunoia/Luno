package hunoia.luno.ui.component.menu

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.design.R
import hunoia.luno.ui.icon.LunoIcons

/**
 * 占位插入按钮：菜单条目只显示调用方给的本地化含义，点选回调 token。
 *
 * 只负责菜单，不碰输入框；插入位置 / 光标处理由调用方决定，避免把
 * [NotificationPlaceholder] 和具体输入组件绑死。
 */
@Composable
fun PlaceholderMenuButton(
    placeholders: List<NotificationPlaceholder>,
    onPick: (NotificationPlaceholder) -> Unit,
) {
    if (placeholders.isEmpty()) return
    val state = rememberLunoMenuState()
    LunoMenuIconButton(
        state = state,
        icon = LunoIcons.Code,
        contentDescription = stringResource(R.string.insert_placeholder),
    )
    LunoDropdownMenu(state) {
        placeholders.forEach { placeholder ->
            LunoDropdownMenuItem(
                text = stringResource(placeholder.labelRes),
                onClick = { onPick(placeholder) },
            )
        }
    }
}
