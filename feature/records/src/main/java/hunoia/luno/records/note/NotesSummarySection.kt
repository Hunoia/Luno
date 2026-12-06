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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.records.R
import hunoia.luno.records.domain.NotesCenter
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.theme.CardInnerSpacing

/**
 * 记录中心的笔记聚合卡：条数 + 最近更新时间一行摘要，点按进笔记 tab。
 *
 * 只读（写入走笔记 tab 与编辑页），照记账 / 待办「摘要 + 轻操作」的中心口径。
 */
@Composable
fun NotesSummarySection(onOpen: () -> Unit) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(
        initialValue = NotesCenter.latestConfig(),
    )
    val notes = remember(config) { config.active }
    val scheme = MaterialTheme.colorScheme
    group(title = stringResource(R.string.note_title)) {
        item { shape ->
            LunoGroupItem(shape = shape) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressClickable(onClick = onOpen)
                        .padding(horizontal = NoteRowHorizontalPadding, vertical = CardInnerSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.note_count_summary, notes.size),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (notes.isEmpty()) {
                                stringResource(R.string.note_empty)
                            } else {
                                stringResource(
                                    R.string.note_latest,
                                    formatNoteTime(notes.first().updatedAtMillis),
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
