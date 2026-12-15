package hunoia.luno.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.Note
import hunoia.luno.notes.NotesCenter
import hunoia.luno.notes.R
import hunoia.luno.notes.markdown.cardText
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.rememberLunoUndoState
import hunoia.luno.ui.component.input.pageImePadding
import hunoia.luno.ui.component.page.LunoPageRaw
import hunoia.luno.ui.component.page.bindTopBarExpand
import hunoia.luno.ui.component.page.rememberOverscrollOpen
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.GridCellSpacing
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.appHazeSource
import kotlinx.coroutines.launch

/** 置顶小图钉尺寸（卡内行内标识，不改变标题行高）。 */
private val PinIconSize = 14.dp

/**
 * 笔记一级 tab 的内容：双列瀑布流，按最近更新倒序。
 *
 * 卡片高度随标题 / 正文行数错落（与剪贴板同型：`LazyVerticalStaggeredGrid(Fixed(2))`）。
 * 只读列表 + 轻操作：点卡进编辑页，长按归档（底部撤销条 4s 内可恢复）。
 * 归档页入口在主页顶栏（外壳负责导航），本内容不重复管理入口。
 * 搜索是页内展开态（外壳隐藏顶栏，内容顶到状态栏下方），与记账 tab 同一条交互。
 */
@Composable
fun NotesTabContent(
    modifier: Modifier = Modifier,
    addRequest: Int = 0,
    onAddRequestHandled: () -> Unit = {},
    searchActive: Boolean = false,
    onSearchActiveChange: (Boolean) -> Unit = {},
    onNewNote: () -> Unit = {},
    onOpenNote: (String) -> Unit = {},
    state: LazyStaggeredGridState,
    undoBarBottomInset: Dp = ListItemVerticalPadding,
) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(
        initialValue = NotesCenter.latestConfig(),
    )
    val notes = remember(config) { config.active }
    val scope = rememberCoroutineScope()
    val untitled = stringResource(R.string.note_untitled)
    // 撤销条状态：noteId 与归档当时的展示标题（标题可能在归档后被改，只用于提示文案）。
    val undo = rememberLunoUndoState<Pair<String, String>>()

    // 功能球：调用方把请求数 +1，这里消费一次后归零。
    LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            onNewNote()
            onAddRequestHandled()
        }
    }

    // 顶栏搜索按钮：展开页内搜索态（外壳隐藏顶栏，内容顶到状态栏下方）。
    BackHandler(enabled = searchActive) { onSearchActiveChange(false) }

    fun archiveWithUndo(note: Note, label: String) {
        scope.launch {
            NotesCenter.setArchived(note.id, true)
            undo.offer(note.id to label)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (searchActive) {
            NotesSearchContent(
                modifier = Modifier.fillMaxSize(),
                onDismiss = { onSearchActiveChange(false) },
                onOpenNote = onOpenNote,
            )
        } else {
            LunoPageRaw(modifier = Modifier.fillMaxSize()) { env ->
                // 瀑布流自持滚动：顶栏展开 / 收拢与越界下拉都要自己接到本容器的 state 上。
                env.bindTopBarExpand(state)
                val hazeState = env.hazeState
                val scrollConnection = env.nestedScrollConnection
                val overscrollSpec = env.overscrollOpen
                val overscrollIndicator = env.overscrollIndicator
                val overscroll = if (overscrollSpec != null && overscrollIndicator != null) {
                    rememberOverscrollOpen(state, overscrollSpec, overscrollIndicator)
                } else {
                    Modifier
                }
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    state = state,
                    modifier = Modifier
                        .fillMaxSize()
                        // 输入弹窗打开时冻结 IME 让位，背后瀑布流不跟着键盘动（§3.2-7）。
                        .pageImePadding()
                        .then(
                            if (hazeState != null) Modifier.appHazeSource(hazeState) else Modifier,
                        )
                        .then(
                            if (scrollConnection != null) {
                                Modifier.nestedScroll(scrollConnection)
                            } else {
                                Modifier
                            },
                        )
                        .then(overscroll),
                    contentPadding = PaddingValues(
                        start = PageGutter,
                        end = PageGutter,
                        top = env.topPadding,
                        bottom = env.bottomPadding + ContentBottom,
                    ),
                    // 双列瀑布流的行列间距用网格 cell 的 4dp（比列表 16dp 紧凑一档）。
                    verticalItemSpacing = GridCellSpacing,
                    horizontalArrangement = Arrangement.spacedBy(GridCellSpacing),
                ) {
                    if (notes.isEmpty()) {
                        item(key = "note_empty", span = StaggeredGridItemSpan.FullLine) {
                            EmptyState(
                                message = stringResource(R.string.note_empty),
                                icon = LunoIcons.Description,
                                action = {
                                    PressTextButton(onClick = onNewNote) {
                                        Text(stringResource(R.string.note_add))
                                    }
                                },
                            )
                        }
                    } else {
                        items(notes, key = { it.id }) { note ->
                            Box(Modifier.fillMaxWidth().animateItem()) {
                                NoteCard(
                                    note = note,
                                    untitled = untitled,
                                    onOpen = { onOpenNote(note.id) },
                                    onArchive = {
                                        archiveWithUndo(note, note.cardText().title.ifEmpty { untitled })
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 撤销条：浮在内容层上方（LunoPage 之外），底部让位由宿主传入。
        LunoUndoHost(
            state = undo,
            actionLabel = stringResource(R.string.todo_undo_action),
            message = { (_, label) -> stringResource(R.string.note_archived, label) },
            onUndo = { (noteId, _) ->
                scope.launch { NotesCenter.setArchived(noteId, false) }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = PageGutter, end = PageGutter, bottom = undoBarBottomInset),
        )
    }
}

/**
 * 一张笔记卡：标题最多两行、正文预览最多六行、时间置底。长按归档。
 *
 * 时间不放标题行：双列窄卡里标题会被时间挤到四五个字。
 * 卡片文本按 `(title, body)` remember：重组不重复解析（表格列也不随滚动反复算）。
 */
@Composable
private fun NoteCard(
    note: Note,
    untitled: String,
    onOpen: () -> Unit,
    onArchive: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val texts = remember(note.title, note.body) { note.cardText() }
    val title = texts.title.ifEmpty { untitled }
    val preview = texts.preview
    LunoGroupItem(shape = LargeShape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressCombinedClickable(
                    onClick = onOpen,
                    onLongClickLabel = stringResource(R.string.note_archive),
                    onLongClick = onArchive,
                )
                .padding(
                    horizontal = NoteRowHorizontalPadding,
                    vertical = NoteRowVerticalPadding,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note.pinned) {
                    Icon(
                        imageVector = LunoIcons.PushPin.vector,
                        contentDescription = stringResource(R.string.note_pinned),
                        tint = scheme.primary,
                        modifier = Modifier.size(PinIconSize),
                    )
                    Spacer(Modifier.width(CardInnerSpacing / 2))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (preview.isNotEmpty()) {
                Spacer(Modifier.height(CardInnerSpacing / 2))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(CardInnerSpacing))
            Text(
                text = formatNoteTime(note.updatedAtMillis),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}
