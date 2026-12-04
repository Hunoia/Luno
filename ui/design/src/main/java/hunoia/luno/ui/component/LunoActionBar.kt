package hunoia.luno.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeState
import hunoia.luno.ui.component.input.ModalImeFreeze
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.LunoMenuState
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.ActionBarHeight
import hunoia.luno.ui.theme.ActionBarItemGap
import hunoia.luno.ui.theme.ActionBarItemSize
import hunoia.luno.ui.theme.BottomBarIconSize
import hunoia.luno.ui.theme.BottomBarPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.blurCapsuleBackground

/**
 * 页面底部**动作底栏**：一颗靠右收窄的模糊胶囊装页面的主操作与次要操作
 * （保存 / 新建 / 试播 / 测试 / 编辑）。
 *
 * 替代右下角 FAB：FAB 是悬浮的一个点，胶囊是「一条可放多动作的底栏」，且高度由
 * [hunoia.luno.ui.component.page.LunoPage] 实测回传给内容层，页面不再写固定留白常量。
 *
 * 几何与主页三球停靠栏同源：外高 [ActionBarHeight] = `DockCapsuleHeight` 60、内容高
 * [ActionBarItemSize] = `DockTabHeight` 52、槽距 [ActionBarItemGap] = `DockGap` 6，
 * 图标 `BottomBarIconSize` 30——单动作时胶囊正好 60×60，与导航球是同一个对象；
 * 差异只有对齐：停靠栏居中，这里靠右（右边缘贴 `PageGutter`）。
 *
 * 约定：
 * - 主操作放最右（拇指热区），次要操作依次向左，一次最多三个；
 * - **破坏性操作不进底栏**（删除 / 清空），留在顶栏或 `⋮` 菜单，避开误触；
 * - 键盘弹出时整条上移（IME ∪ 导航栏 inset 自己承担），没有可用动作也常显，
 *   避免内容底部留白随可用动作跳变。
 */
@Composable
fun LunoActionBar(
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    // 输入弹窗打开期间冻结 IME 让位：模态弹窗背后底栏不跟随键盘上移（§3.2-7）。
    val imeFrozen = ModalImeFreeze.active
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .only(WindowInsetsSides.Bottom)
                    .union(
                        if (imeFrozen) {
                            WindowInsets(0, 0, 0, 0)
                        } else {
                            WindowInsets.ime.only(WindowInsetsSides.Bottom)
                        },
                    ),
            )
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = PageGutter, end = PageGutter, bottom = BottomBarPadding),
        horizontalAlignment = Alignment.End,
    ) {
        // 模糊作装饰背景层、内容层叠在上面：胶囊内动作的中文名 / 长按气泡可以溢出，
        // 不会被模糊层的裁切切掉（同冻结管理页的字母条）。
        //
        // swallowTouches 只挂在这颗**内容宽**的胶囊上，不挂通栏容器：常态胶囊靠右收窄，
        // 通栏吃事件会把胶囊左侧的空白 gutter 也挡住，下层列表在那片区域点不到。
        // 只拦胶囊矩形（与主页停靠栏 `HomeDock` 同一契约），胶囊外空白透到列表。
        Box(
            modifier = Modifier.swallowTouches(),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .blurCapsuleBackground(hazeState),
            )
            Row(
                modifier = Modifier
                    .padding(TileInnerPadding)
                    .height(ActionBarHeight - TileInnerPadding * 2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ActionBarItemGap),
                content = content,
            )
        }
    }
}

/**
 * 底栏胶囊内的一个动作：52×52 槽位里居中一颗 30dp 图标钮，不带容器背景
 * （图标直接落在模糊胶囊上），默认 `onSurfaceVariant`。
 */
@Composable
fun LunoActionBarItem(
    onClick: () -> Unit,
    icon: LunoIcon,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    // 槽位显式固定 52×52：M3 IconButton / minimumInteractiveComponentSize 的 48 下限
    // 不再决定胶囊宽度，单动作时槽位 + 内边距正好 60×60。
    PressIconButton(
        onClick = onClick,
        modifier = modifier.size(ActionBarItemSize),
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor),
    ) {
        Icon(imageVector = icon.vector, contentDescription = contentDescription, modifier = Modifier.size(BottomBarIconSize))
    }
}

/** 底栏内的菜单动作：点按展开 [state] 驱动的菜单，不自带 onClick。 */
@Composable
fun LunoActionBarMenu(
    state: LunoMenuState,
    icon: LunoIcon,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    LunoMenuButton(state = state, modifier = modifier.size(ActionBarItemSize), enabled = enabled) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Icon(imageVector = icon.vector, contentDescription = contentDescription, modifier = Modifier.size(BottomBarIconSize))
        }
    }
}
