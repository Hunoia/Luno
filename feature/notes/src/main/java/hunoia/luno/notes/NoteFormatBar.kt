package hunoia.luno.notes

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.input.ModalImeFreeze
import hunoia.luno.ui.component.swallowTouches
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.BottomBarPadding
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CompactControlIconSize
import hunoia.luno.ui.theme.CompactToolbarHeight
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.ToolbarIconGap
import hunoia.luno.ui.theme.blurCapsuleBackground

/**
 * 笔记正文的格式动作。图标与文案只在这里登记一次，声明顺序即工具条的横向排列顺序。
 */
internal enum class NoteFormatAction(
    @StringRes val labelRes: Int,
    val icon: LunoIcon,
) {
    Heading(R.string.note_format_heading, LunoIcons.TextFields),
    Bold(R.string.note_format_bold, LunoIcons.FormatBold),
    Italic(R.string.note_format_italic, LunoIcons.FormatItalic),
    Strike(R.string.note_format_strike, LunoIcons.FormatStrikethrough),
    List(R.string.note_format_list, LunoIcons.FormatListBulleted),
    Task(R.string.note_format_task, LunoIcons.Checklist),
    Link(R.string.note_format_link, LunoIcons.Link),
    Quote(R.string.note_format_quote, LunoIcons.FormatQuote),
    Code(R.string.note_format_code, LunoIcons.Code),
    CodeBlock(R.string.note_format_code_block, LunoIcons.DataObject),
    Divider(R.string.note_format_divider, LunoIcons.HorizontalRule),
}

/**
 * 编辑态底部格式工具条（ui-guidelines §4.8 紧凑图标工具条）。
 *
 * 全部动作排成一行横向滚动，窄屏露出下一项作为滚动提示，不另做“更多”菜单。
 *
 * **键盘抬升**：自身只承担 `navigationBars` 底部让位，键盘高度用逐帧 `offset` 抬起，
 * 不写进实测高度——`LunoPage` 会把底栏实测高度回传给内容，而内容又挂了
 * `pageImePadding()`，两边都算 IME 就会多留一整块空白。
 */
@Composable
internal fun NoteFormatBar(
    hazeState: HazeState?,
    onAction: (NoteFormatAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val navigationBars = WindowInsets.navigationBars
    val ime = WindowInsets.ime
    val imeFrozen = ModalImeFreeze.active
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .offset {
                val lift = if (imeFrozen) {
                    0
                } else {
                    (ime.getBottom(density) - navigationBars.getBottom(density)).coerceAtLeast(0)
                }
                IntOffset(0, -lift)
            }
            .windowInsetsPadding(navigationBars.only(WindowInsetsSides.Bottom))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = PageGutter, end = PageGutter, bottom = BottomBarPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 只拦截胶囊矩形：胶囊外空白仍然透给正文，不挡滚动 / 点击。挂在背景层，
        // 不抢内容层的横向拖动（滚动容器覆盖胶囊整个矩形，事件本来也不会漏到底下）。
        Box {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .swallowTouches()
                    .blurCapsuleBackground(hazeState),
            )
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                Row(
                    modifier = Modifier
                        // 裁到胶囊：横向滚动时首尾项不会画进透明圆角外。
                        .clip(CapsuleShape)
                        .horizontalScroll(rememberScrollState())
                        .padding(TileInnerPadding),
                    horizontalArrangement = Arrangement.spacedBy(ToolbarIconGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NoteFormatAction.entries.forEach { action ->
                        LunoIconButton(
                            icon = action.icon,
                            contentDescription = stringResource(action.labelRes),
                            onClick = { onAction(action) },
                            modifier = Modifier.size(CompactToolbarHeight),
                            tint = contentColor,
                            iconSize = CompactControlIconSize,
                        )
                    }
                }
            }
        }
    }
}
