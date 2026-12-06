package hunoia.luno.records.note

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.displayTitle
import hunoia.luno.config.model.records.summaryText
import hunoia.luno.records.R
import hunoia.luno.records.domain.NotesCenter
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import kotlinx.coroutines.launch

/**
 * 归档笔记页：只读列表 + 逐条恢复（第一版不做批量恢复）。
 *
 * 归档内容不进默认列表也不进搜索范围；条目保持可恢复是「删除走归档」的唯一兑现点。
 */
@Composable
fun NotesArchiveScreen(onBack: () -> Unit) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(
        initialValue = NotesCenter.latestConfig(),
    )
    val notes = remember(config) { config.archivedNotes }
    val scope = rememberCoroutineScope()
    val untitled = stringResource(R.string.note_untitled)

    LunoPage(
        title = stringResource(R.string.note_archive_title),
        onBack = onBack,
    ) {
        list {
            if (notes.isEmpty()) {
                block {
                    EmptyState(
                        message = stringResource(R.string.note_archive_empty),
                        icon = LunoIcons.History,
                    )
                }
            } else {
                section {
                    notes.forEach { note ->
                        customRow(key = note.id) { shape ->
                            ArchivedNoteRow(
                                shape = shape,
                                note = note,
                                untitled = untitled,
                                onRestore = {
                                    scope.launch { NotesCenter.setArchived(note.id, false) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 一条归档笔记：标题 + 时间 + 摘要，行尾「恢复」。 */
@Composable
private fun ArchivedNoteRow(
    shape: Shape,
    note: Note,
    untitled: String,
    onRestore: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val title = note.displayTitle().ifEmpty { untitled }
    val summary = note.summaryText()
    LunoGroupItem(shape = shape) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = NoteRowHorizontalPadding,
                    vertical = NoteRowVerticalPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NoteRowTitleGap),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = formatNoteTime(note.updatedAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = CardInnerSpacing / 2),
                )
            }
            PressTextButton(onClick = onRestore) {
                Text(stringResource(R.string.note_unarchive))
            }
        }
    }
}
