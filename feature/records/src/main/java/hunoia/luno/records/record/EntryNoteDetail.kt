package hunoia.luno.records.record

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.records.Entry
import hunoia.luno.config.model.records.EntryConfig
import hunoia.luno.config.model.records.EntryEvent
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.timelineOf
import hunoia.luno.notes.NotesCenter
import hunoia.luno.records.R
import hunoia.luno.records.common.rememberTodayEpochDay
import hunoia.luno.records.domain.EntryCenter
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.feedback.LunoUndoHost
import hunoia.luno.ui.component.feedback.rememberLunoUndoState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.sheet.AnchoredDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowTrailingGap
import hunoia.luno.ui.theme.SheetListMaxHeight
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.SubMinInteractiveSize
import hunoia.luno.ui.theme.TileInnerPadding
import hunoia.luno.ui.theme.toColor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 随记详情页：按天分组的时间轴卡片流，可按标签过滤；每条可点开编辑 / 删除，
 * 顶栏可直接记一条。
 *
 * 与笔记互转（保持双模型，不改表）：
 * - 随记 → 笔记：卡片「展开为笔记」在 `:feature:notes` 新建一条笔记（标题 = 记录项名，正文 = 随记文本）；
 * - 笔记 → 随记：顶栏「从笔记导入」选一条现有笔记，经 [noteToEntryImport] 追加为当前记录项的一条事件。
 */
@Composable
fun EntryNoteDetailScreen(
    entry: Entry,
    config: EntryConfig,
    onBack: () -> Unit,
    onEdit: (String) -> Unit = {},
    openRecord: Boolean = false,
) {
    val today = rememberTodayEpochDay()
    var filterTag by remember { mutableStateOf<String?>(null) }
    var showRecord by remember(entry.id) { mutableStateOf(openRecord) }
    LaunchedEffect(entry.id, openRecord) {
        if (openRecord) showRecord = true
    }
    var editingEventId by remember(entry.id) { mutableStateOf<String?>(null) }
    var showNotePicker by remember(entry.id) { mutableStateOf(false) }
    val timeline = remember(config, entry, filterTag) { config.timelineOf(entry.id, filterTag) }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val editingEvent = editingEventId?.let { id -> config.eventsOf(entry.id).firstOrNull { it.id == id } }
    val undo = rememberLunoUndoState<EntryEvent>()

    fun deleteEvent(ev: EntryEvent) {
        scope.launch {
            EntryCenter.removeEvent(ev.id)
            undo.offer(ev)
        }
    }

    fun undoDeleteEvent(ev: EntryEvent) {
        scope.launch { EntryCenter.addEvent(ev) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LunoPage(
            title = entry.name,
            onBack = onBack,
            bottomBar = { hazeState ->
                LunoActionBar(hazeState) {
                    LunoActionBarItem(
                        onClick = { onEdit(entry.id) },
                        icon = LunoIcons.Edit,
                        contentDescription = stringResource(R.string.entry_edit_title),
                    )
                    LunoActionBarItem(
                        onClick = { showNotePicker = true },
                        icon = LunoIcons.Description,
                        contentDescription = stringResource(R.string.entry_import_from_note),
                    )
                    LunoActionBarItem(
                        onClick = {
                            editingEventId = null
                            showRecord = true
                        },
                        icon = LunoIcons.Add,
                        contentDescription = stringResource(R.string.entry_note_add),
                        contentColor = entry.colorSpec.toColor(),
                    )
                }
            },
        ) {
            column(bottomContentPadding = ContentBottom) {
                if (entry.tags.isNotEmpty()) {
                    block {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PageGutter),
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        ) {
                            item {
                                TagChip(
                                    text = stringResource(R.string.entry_tag_all),
                                    selected = filterTag == null,
                                    onClick = { filterTag = null },
                                )
                            }
                            items(entry.tags) { tag ->
                                TagChip(
                                    text = "#$tag",
                                    selected = filterTag == tag,
                                    onClick = { filterTag = if (filterTag == tag) null else tag },
                                )
                            }
                        }
                    }
                }
                if (timeline.isEmpty()) {
                    block { EmptyState(message = stringResource(R.string.entry_note_empty)) }
                } else {
                    timeline.forEach { dayGroup ->
                        block { LunoSectionTitle(title = dayLabel(dayGroup.day, today)) }
                        block {
                            Column(verticalArrangement = Arrangement.spacedBy(TileInnerPadding)) {
                                dayGroup.events.forEach { ev ->
                                    LunoGroupItem(shape = LargeShape) {
                                        EntryNoteCard(
                                            entry = entry,
                                            event = ev,
                                            zone = zone,
                                            onClick = {
                                                editingEventId = ev.id
                                                showRecord = true
                                            },
                                            onLongClick = { deleteEvent(ev) },
                                            onExpand = {
                                                scope.launch {
                                                    val saved = NotesCenter.saveNote(null, entry.name, ev.text.orEmpty())
                                                    if (saved != null) showToast(R.string.entry_expand_to_note_saved)
                                                    onBack()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        LunoUndoHost(
            state = undo,
            actionLabel = stringResource(R.string.todo_undo_action),
            message = { stringResource(R.string.trend_record_deleted) },
            onUndo = ::undoDeleteEvent,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = PageGutter, end = PageGutter, bottom = ContentBottom),
        )
    }

    if (showNotePicker) {
        NotesImportDialog(
            onPick = { note ->
                showNotePicker = false
                val imported = noteToEntryImport(note) ?: return@NotesImportDialog
                scope.launch {
                    val ok = EntryCenter.addEvent(
                        EntryEvent.of(
                            entryId = entry.id,
                            ts = System.currentTimeMillis(),
                            text = imported.text,
                            day = today,
                        ),
                    )
                    when {
                        !ok -> showToast(R.string.trend_record_full)
                        imported.truncated -> showToast(R.string.entry_import_note_truncated)
                    }
                }
            },
            onDismiss = { showNotePicker = false },
        )
    }

    if (showRecord) {
        EntryRecordDialog(
            entry = entry,
            initialEvent = editingEvent,
            onDismiss = {
                showRecord = false
                editingEventId = null
            },
            onSave = { event ->
                scope.launch {
                    if (editingEvent == null) {
                        val ok = EntryCenter.addEvent(event)
                        if (!ok) showToast(R.string.trend_record_full)
                    } else {
                        EntryCenter.updateEvent(event)
                    }
                }
                showRecord = false
                editingEventId = null
            },
        )
    }
}

@Composable
private fun NotesImportDialog(
    onPick: (Note) -> Unit,
    onDismiss: () -> Unit,
) {
    val config by NotesCenter.config.collectAsStateWithLifecycle(initialValue = NotesCenter.latestConfig())
    val notes = config.active
    AnchoredDialog(onDismiss = onDismiss) { dismiss ->
        Text(
            text = stringResource(R.string.entry_import_note_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (notes.isEmpty()) {
            Text(
                text = stringResource(R.string.entry_import_note_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = SheetListMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                notes.forEach { note ->
                    val firstLine = note.body.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                    val preview = note.body.lineSequence()
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString(" ")
                        .take(60)
                    LunoSettingsRow(
                        title = note.title.ifBlank { firstLine },
                        subtitle = if (note.title.isNotBlank()) preview else "",
                        modifier = Modifier.fillMaxWidth(),
                        trailing = {},
                        shape = SmallShape,
                        onClick = {
                            onPick(note)
                            dismiss()
                        },
                    )
                }
            }
        }
        PressTextButton(
            onClick = dismiss,
            modifier = Modifier.align(Alignment.End),
        ) {
            Text(stringResource(hunoia.luno.design.R.string.cancel))
        }
    }
}

@Composable
private fun EntryNoteCard(
    entry: Entry,
    event: EntryEvent,
    zone: ZoneId,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onExpand: () -> Unit,
) {
    val instant = Instant.ofEpochMilli(event.ts).atZone(zone)
    val deleteLabel = stringResource(R.string.trend_entry_delete)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressCombinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = deleteLabel,
            )
            .padding(horizontal = PageGutter, vertical = RowTrailingGap),
        verticalArrangement = Arrangement.spacedBy(TileInnerPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = TIME_FORMAT.format(instant),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (event.isBackfill) {
                Spacer(Modifier.size(CardInnerSpacing))
                Text(
                    text = stringResource(R.string.entry_backfill),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.weight(1f))
            PressTextButton(
                onClick = onExpand,
                modifier = Modifier.heightIn(min = SubMinInteractiveSize),
            ) {
                Text(
                    text = stringResource(R.string.entry_expand_to_note),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        Text(
            text = event.text.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (event.tags.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                event.tags.forEach { tag ->
                    Text(
                        text = "#$tag",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TagChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = SubMinInteractiveSize)
            .clip(hunoia.luno.ui.theme.CapsuleShape)
            .background(if (selected) scheme.primary.copy(alpha = 0.16f) else scheme.surfaceVariant.copy(alpha = 0.5f))
            .pressClickable(onClick = onClick)
            .padding(horizontal = ListSpacing),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun dayLabel(day: Long, today: Long): String = when (day) {
    today -> stringResource(R.string.entry_day_today)

    today - 1 -> stringResource(R.string.entry_day_yesterday)

    else -> {
        val date = LocalDate.ofEpochDay(day)
        stringResource(R.string.entry_day_label, date.monthValue, date.dayOfMonth)
    }
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
