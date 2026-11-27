package hunoia.luno.ui.component.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.theme.DisabledAlpha
import hunoia.luno.ui.theme.MenuInnerShape
import hunoia.luno.ui.theme.MenuItemHorizontalPadding
import hunoia.luno.ui.theme.MenuItemIconGap
import hunoia.luno.ui.theme.MenuItemIconSize
import hunoia.luno.ui.theme.MenuItemVerticalPadding
import hunoia.luno.ui.theme.MinInteractiveSize
import hunoia.luno.ui.theme.UiAppearance
import hunoia.luno.ui.theme.menuItemPressedColor

/**
 * [LunoDropdownMenu] 的菜单项（ui-guidelines §4.4.1）：文案、前 / 后图标、选中态、
 * 禁用与破坏性色在此统一。
 *
 * - **按下块**：手指滑过哪一行，哪一行铺 [menuItemPressedColor]（FlClash 同款灰块）；
 *   按下块优先于选中块，松手后回到选中态。
 * - **选中态**：选中块（`secondaryContainer`）+ 行尾对勾；[trailingIcon] 优先于对勾。
 * - **合并圆角**：相邻两个高亮块（按下 ∪ 选中）之间那一侧改成直角（`UiAppearance.menuInnerShape`），
 *   连续高亮读作「一整块」；两侧都不高亮时仍是 [MenuInnerShape]。
 * - **`keepsOpen`**：连续切换类（系统应用显示、网页卡缩放）选中后菜单保持打开，
 *   由 [LunoMenuState.commit] 统一处理；其余条目提交即关闭。
 * - 条目在菜单作用域外（如 M3 `ButtonGroup` 的溢出菜单）降级为普通可点行：
 *   不登记命中、不画按下块，行为与普通 `pressClickable` 行一致。
 */
@Composable
fun LunoDropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    isError: Boolean = false,
    keepsOpen: Boolean = false,
) {
    val scope = LocalLunoMenuScope.current
    val state = scope?.state
    val itemId = remember(state) { state?.allocateItemId() ?: -1 }
    val enabledState = rememberUpdatedState(enabled)
    val keepsOpenState = rememberUpdatedState(keepsOpen)
    val onClickState = rememberUpdatedState(onClick)
    val register = remember(state, itemId) {
        { bounds: Rect ->
            state?.registerItem(
                id = itemId,
                boundsInWindow = bounds,
                enabled = { enabledState.value },
                keepsOpen = { keepsOpenState.value },
                onClick = { onClickState.value() },
            )
        }
    }
    if (state != null) {
        DisposableEffect(state, itemId) {
            onDispose { state.unregisterItem(itemId) }
        }
    }

    val pressed = state != null && state.pressedId == itemId
    val highlighted = pressed || selected
    if (state != null) {
        // 合并圆角要读「相邻那一条是否高亮」，把高亮态存回状态里。
        SideEffect {
            if (state.highlighted[itemId] != highlighted) state.setHighlighted(itemId, highlighted)
        }
    }
    val merge = if (state != null && highlighted) {
        state.cornerMergeFor(itemId)
    } else {
        MenuCornerMerge(top = false, bottom = false)
    }
    val shape = if (merge.any) {
        UiAppearance.menuInnerShape(squareTop = merge.top, squareBottom = merge.bottom)
    } else {
        MenuInnerShape
    }

    val background = when {
        pressed -> menuItemPressedColor()
        selected -> MaterialTheme.colorScheme.secondaryContainer
        else -> Color.Transparent
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = DisabledAlpha)
        isError -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val hasTrailing = trailingIcon != null || selected
    val fallbackClick = if (state == null) {
        Modifier.pressClickable(enabled = enabled) { onClick() }
    } else {
        Modifier
    }
    val menuSemantics = if (state != null) {
        Modifier.semantics(mergeDescendants = true) {
            this.selected = selected
            if (enabled) {
                onClick {
                    state.commit(itemId)
                    true
                }
            }
        }
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MinInteractiveSize)
            .clip(shape)
            .background(background)
            .then(fallbackClick)
            .onGloballyPositioned { register(it.boundsInWindow()) }
            .then(menuSemantics)
            .padding(
                start = MenuItemHorizontalPadding,
                end = MenuItemHorizontalPadding,
                top = MenuItemVerticalPadding,
                bottom = MenuItemVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier.size(MenuItemIconSize),
                    contentAlignment = Alignment.Center,
                ) {
                    leadingIcon()
                }
                Spacer(modifier = Modifier.width(MenuItemIconGap))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 占满剩余宽度：`Row` 的 intrinsic 宽度会跳过带 weight 的子项，文案本身不能
            // 带 weight（否则卡片恒等于 MenuMinWidth、长文案永远省略）；用尾部 Spacer 把
            // trailing / 对勾顶到右缘。
            Spacer(modifier = Modifier.weight(1f))
            if (hasTrailing) {
                Spacer(modifier = Modifier.width(MenuItemIconGap))
                Box(
                    modifier = Modifier.size(MenuItemIconSize),
                    contentAlignment = Alignment.Center,
                ) {
                    if (trailingIcon != null) {
                        trailingIcon()
                    } else {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = contentColor,
                        )
                    }
                }
            }
        }
    }
}
