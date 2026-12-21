package hunoia.luno.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.notes.NotesCenter
import hunoia.luno.notes.R
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListItemVerticalPadding
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.tnum

/**
 * 记录中心的笔记聚合卡（与记账卡同组双列）：条数 + 最近更新时间。
 *
 * 只读（写入走笔记 tab 与编辑页），点卡进笔记 tab。
 */
@Composable
fun NotesSummaryTile(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(
        initialValue = NotesCenter.latestConfig(),
    )
    val notes = remember(config) { config.active }
    val scheme = MaterialTheme.colorScheme
    LunoGroupItem(shape = LargeShape, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .pressClickable(onClick = onOpen)
                .padding(horizontal = RowLeadingGap, vertical = ListItemVerticalPadding),
            // 与记账卡等高时，三段内容分居上 / 中 / 下，两卡「大数字」自然对齐。
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.note_title),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(R.plurals.note_count_short, notes.size, notes.size),
                style = MaterialTheme.typography.titleLarge.tnum(),
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (notes.isEmpty()) {
                    stringResource(R.string.note_empty)
                } else {
                    // 置顶会把「最近更新」排到非首位：这里取全量最大更新时间，不读 first()。
                    stringResource(
                        R.string.note_latest,
                        formatNoteTime(notes.maxOf { it.updatedAtMillis }),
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
