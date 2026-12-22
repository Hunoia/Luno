package hunoia.luno.ui.component.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeState
import hunoia.luno.ui.component.LunoSearchField
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.swallowTouches
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetBottomBarHeight
import hunoia.luno.ui.theme.SheetBottomBarIconSize
import hunoia.luno.ui.theme.SheetBottomBarItemGap
import hunoia.luno.ui.theme.SheetBottomBarItemSize
import hunoia.luno.ui.theme.blurCapsule

/**
 * Sheet 悬浮底栏族（ui-guidelines §4.4）：卡片底的一枚**悬浮模糊胶囊**，比页面动作底栏矮
 * （[SheetBottomBarHeight] = 44，页面是 60）。挂在 [LunoSheet] 的 `bottomBar` 槽里，
 * 正文从胶囊底下穿过、胶囊采正文做毛玻璃——与页面底栏同一套 `blurCapsule`。
 *
 * 两档形态：
 * - [SheetBottomSearch]：常显搜索 / 输入胶囊（宽通栏，内部 [LunoSearchField]），搜索是主功能的
 *   sheet 用（图标选择、调色板、选 Activity…）；
 * - [SheetBottomActions] + [SheetBottomActionItem]：紧凑图标动作胶囊（靠右），放复制 / 分享 /
 *   固定这类**内容级工具按钮**（页面级保存 / 确认 / 删除仍在内建顶栏）。
 *
 * 调用方要把它计入滚动内容底部让位（[hunoia.luno.ui.theme.SheetContentBottomPadding]）。
 */
@Composable
fun SheetBottomSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter)
            .padding(bottom = PageGutter)
            .height(SheetBottomBarHeight)
            .swallowTouches()
            .blurCapsule(hazeState),
    ) {
        LunoSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = placeholder,
            focusRequester = focusRequester,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * 悬浮工具动作胶囊（靠右）：[SheetBottomActionItem] 一排共用一枚模糊胶囊，一次 ≤ 若干枚。
 * 破坏性动作不进这里（留在内建顶栏，走两段式内联确认）。
 */
@Composable
fun SheetBottomActions(
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter)
            .padding(bottom = PageGutter),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Row(
            modifier = Modifier
                .height(SheetBottomBarHeight)
                .swallowTouches()
                .blurCapsule(hazeState),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SheetBottomBarItemGap),
            content = content,
        )
    }
}

/** 工具动作胶囊里的一枚紧凑图标钮：36dp 槽居中一颗 20dp 图标（紧凑档 §4.8）。 */
@Composable
fun SheetBottomActionItem(
    icon: LunoIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    PressIconButton(
        onClick = onClick,
        modifier = modifier.size(SheetBottomBarItemSize),
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Icon(
            imageVector = icon.vector,
            contentDescription = contentDescription,
            modifier = Modifier.size(SheetBottomBarIconSize),
        )
    }
}
