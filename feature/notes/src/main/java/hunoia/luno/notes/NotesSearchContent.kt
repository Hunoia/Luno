package hunoia.luno.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.Note
import hunoia.luno.notes.R
import hunoia.luno.notes.markdown.cardText
import hunoia.luno.notes.markdown.searchSnippet
import hunoia.luno.ui.component.LunoCapsuleSearch
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.input.ClearFocusOnImeHidden
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.page.LunoPageRaw
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.swallowTouches
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockMaxWidth
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.PageGutter

/**
 * 笔记页内搜索（仿记账搜索）：搜索胶囊常驻，结果按「与列表同一排序」平铺。
 *
 * 数据走 [NotesCenter] 门面的 [hunoia.luno.config.model.records.NoteConfig.searchNotes]：
 * 标题 / 正文 contains（忽略大小写），归档不进结果。空输入只给提示，不摆结果占位。
 */
@Composable
internal fun NotesSearchContent(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(
        initialValue = NotesCenter.latestConfig(),
    )
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val untitled = stringResource(R.string.note_untitled)
    val results = remember(config, query) { config.searchNotes(query) }

    LunoPageRaw(modifier = modifier.fillMaxSize()) { env ->
        // 键盘收起后统一清焦点，本内容不自己 clearFocus（与记账搜索同口径）。
        ClearFocusOnImeHidden()
        // 搜索胶囊浮在结果列表之上、列表从它下面穿过：Haze 才有内容可糊（与主页停靠栏同观感）。
        val headerTopPadding = env.topPadding + DockCapsuleHeight + FilterRowVerticalPadding * 2
        Box(modifier = Modifier.fillMaxSize()) {
            LunoPageList(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                topPadding = headerTopPadding,
                bottomContentPadding = ContentBottom,
            ) {
                when {
                    query.isBlank() -> block(key = "note-search-idle") {
                        EmptyState(
                            message = stringResource(R.string.note_search_idle),
                            icon = hunoia.luno.ui.icon.LunoIcons.Search,
                        )
                    }

                    results.isEmpty() -> block(key = "note-search-empty") {
                        EmptyState(
                            message = stringResource(R.string.note_search_empty),
                            icon = hunoia.luno.ui.icon.LunoIcons.Search,
                        )
                    }

                    else -> section(key = "note-search-results") {
                        results.forEach { note ->
                            item(key = "note-search-${note.id}") { shape ->
                                NoteSearchRow(
                                    shape = shape,
                                    note = note,
                                    untitled = untitled,
                                    query = query,
                                    onClick = { onOpenNote(note.id) },
                                )
                            }
                        }
                    }
                }
            }
            // 搜索胶囊浮层：居中限宽与停靠栏 / 底栏搜索同几何；只拦胶囊矩形，胶囊外 gutter 透给列表。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(
                        top = env.topPadding + FilterRowVerticalPadding,
                        start = PageGutter,
                        end = PageGutter,
                        bottom = FilterRowVerticalPadding,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                LunoCapsuleSearch(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.note_search_hint),
                    onCancel = onDismiss,
                    cancelContentDescription = stringResource(R.string.note_search_cancel),
                    hazeState = env.hazeState,
                    focusRequester = focusRequester,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DockMaxWidth)
                        .height(DockCapsuleHeight)
                        .swallowTouches(),
                )
            }
        }
    }
}

/** 一条搜索结果：标题 + 命中片段 + 时间。 */
@Composable
private fun NoteSearchRow(
    shape: Shape,
    note: Note,
    untitled: String,
    query: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val texts = remember(note.title, note.body, query) { note.cardText() to note.searchSnippet(query) }
    val title = texts.first.title.ifEmpty { untitled }
    val snippet = texts.second
    LunoGroupItem(shape = shape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pressClickable(onClick = onClick)
                .padding(horizontal = NoteRowHorizontalPadding, vertical = NoteRowVerticalPadding),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (snippet.isNotEmpty()) {
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = CardInnerSpacing / 2),
                )
            }
            Text(
                text = formatNoteTime(note.updatedAtMillis),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = CardInnerSpacing / 2),
            )
        }
    }
}
