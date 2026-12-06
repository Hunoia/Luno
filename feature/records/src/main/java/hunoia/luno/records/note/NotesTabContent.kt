package hunoia.luno.records.note

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.displayTitle
import hunoia.luno.config.model.records.summaryText
import hunoia.luno.records.R
import hunoia.luno.records.domain.NotesCenter
import hunoia.luno.records.todo.TodoUndoBar
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.chunkedGroup
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.PageGutter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
private const val UndoBarMillis = 4_000L

/**
 * 笔记一级 tab 的内容：按最近更新倒序的便签列表。
 *
 * 只读列表 + 轻操作：点行进编辑页，长按归档（底部撤销条 4s 内可恢复）。
 * 归档页入口在主页顶栏（外壳负责导航），本内容不重复管理入口。
 */
@Composable
fun NotesTabContent(
    modifier: Modifier = Modifier,
    addRequest: Int = 0,
    onAddRequestHandled: () -> Unit = {},
    onNewNote: () -> Unit = {},
    onOpenNote: (String) -> Unit = {},
    state: LazyListState,
    undoBarBottomInset: Dp = 12.dp,
) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(
        initialValue = NotesCenter.latestConfig(),
    )
    val notes = remember(config) { config.active }
    val scope = rememberCoroutineScope()
    val untitled = stringResource(R.string.note_untitled)
    // 撤销条状态：noteId 与归档当时的展示标题（标题可能在归档后被改，只用于提示文案）。
    var undo by remember { mutableStateOf<Pair<String, String>?>(null) }

    // 功能球：调用方把请求数 +1，这里消费一次后归零。
    LaunchedEffect(addRequest) {
        if (addRequest > 0) {
            onNewNote()
            onAddRequestHandled()
        }
    }

    // 撤销计时归页面：同一键的新动作会重置 LaunchedEffect 重新计时。
    LaunchedEffect(undo) {
        val action = undo ?: return@LaunchedEffect
        delay(UndoBarMillis)
        if (undo === action) undo = null
    }

    fun archiveWithUndo(note: Note, label: String) {
        scope.launch {
            NotesCenter.setArchived(note.id, true)
            undo = note.id to label
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LunoPageList(
            modifier = Modifier.fillMaxSize(),
            state = state,
        ) {
            lazy {
                chunkedGroup(
                    items = notes,
                    keyPrefix = "note",
                    emptyContent = {
                        EmptyState(
                            message = stringResource(R.string.note_empty),
                            icon = LunoIcons.Description,
                            action = {
                                PressTextButton(onClick = onNewNote) {
                                    Text(stringResource(R.string.note_add))
                                }
                            },
                        )
                    },
                ) { shape, _, note ->
                    NoteRow(
                        shape = shape,
                        note = note,
                        untitled = untitled,
                        onOpen = { onOpenNote(note.id) },
                        onArchive = {
                            archiveWithUndo(note, note.displayTitle().ifEmpty { untitled })
                        },
                    )
                }
            }
        }

        // 撤销条：浮在内容层上方（LunoPage 之外），底部让位由宿主传入。
        AnimatedVisibility(
            visible = undo != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = PageGutter, end = PageGutter, bottom = undoBarBottomInset),
        ) {
            undo?.let { (noteId, label) ->
                TodoUndoBar(
                    message = stringResource(R.string.note_archived, label),
                    onUndo = {
                        scope.launch {
                            NotesCenter.setArchived(noteId, false)
                            if (undo?.first == noteId) undo = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 一条笔记：标题（或正文首行）+ 更新时间，第二行正文摘要。长按归档。 */
@Composable
private fun NoteRow(
    shape: Shape,
    note: Note,
    untitled: String,
    onOpen: () -> Unit,
    onArchive: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val title = note.displayTitle().ifEmpty { untitled }
    val summary = note.summaryText()
    LunoGroupItem(shape = shape) {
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(NoteRowTitleGap))
                Text(
                    text = formatNoteTime(note.updatedAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (summary.isNotEmpty()) {
                Spacer(Modifier.height(CardInnerSpacing / 2))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
