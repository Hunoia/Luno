package hunoia.luno.records.note

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import hunoia.luno.bridge.system.launchUrl
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.normalized
import hunoia.luno.records.R
import hunoia.luno.records.domain.NotesCenter
import hunoia.luno.records.note.markdown.MarkdownParser
import hunoia.luno.records.note.markdown.livePreviewTransformation
import hunoia.luno.records.note.markdown.markdownReadingItems
import hunoia.luno.records.note.markdown.rememberMarkdownPreviewPalette
import hunoia.luno.records.note.markdown.sourceHighlightTransformation
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuDivider
import hunoia.luno.ui.component.menu.LunoMenuIconButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.page.LunoPageScope
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.CardInnerSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.commonmark.node.Document

/** 输入停止多久后落盘：与习惯编辑同一手感。 */
private const val AutoSaveDebounceMillis = 400L

/** 切模式前等键盘收起的兜底；正常情况 `imeVisible` 翻转即返回。 */
private const val ImeSettleTimeoutMillis = 900L

/** 笔记页面视图：源码 / 实时预览 / 阅读（与 Obsidian 的三种模式同型）。 */
internal enum class NoteViewMode { Source, LivePreview, Reading }

/** 格式菜单里需要「包裹选区」的对称标记；语言无关，不落资源。 */
private const val MarkdownBoldMarker = "**"
private const val MarkdownItalicMarker = "*"
private const val MarkdownStrikeMarker = "~~"
private const val MarkdownCodeMarker = "`"

private data class FormatItem(val label: String, val token: String, val wrapSelection: Boolean = false)

/**
 * 笔记编辑 / 阅读页（[noteId] 为空 = 新建）。
 *
 * 三种模式：
 * - 源码：纯 Markdown 源码 + 语法着色；
 * - 实时预览（默认）：可编辑，非当前行隐藏语法标记、按主题渲染；
 * - 阅读：只读渲染（标题、列表、任务、引用、代码块、表格）。
 *
 * **即时保存**：没有保存按钮。字段改动防抖 400ms 写盘，返回 / 系统返回 / onStop 都先 flush；
 * 新建笔记在内容首次非空时立即创建（空内容退出不落库，之后清空也保留最后有效内容）。
 * 删除走归档（顶栏 ⋮ + 确认，破坏性操作不进底栏，§3.2 第 11 / 12 条）。
 */
@Composable
fun NoteEditScreen(
    noteId: String?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val writeMutex = remember { Mutex() }
    val saveJob = remember { JobRef() }
    val modeJob = remember { JobRef() }
    val state = remember(noteId) { NoteEditorState() }

    var modeOrdinal by rememberSaveable { mutableIntStateOf(NoteViewMode.LivePreview.ordinal) }
    var lastEditOrdinal by rememberSaveable { mutableIntStateOf(NoteViewMode.LivePreview.ordinal) }
    val mode = NoteViewMode.entries[modeOrdinal]
    val lastEditMode = NoteViewMode.entries[lastEditOrdinal]

    var showArchiveConfirm by remember { mutableStateOf(false) }
    var formatInsert by remember { mutableStateOf<String?>(null) }
    var formatWrap by remember { mutableStateOf(false) }

    val menuState = rememberLunoMenuState()
    val formatMenuState = rememberLunoMenuState()
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible by rememberImeVisible()
    val context = LocalContext.current

    LaunchedEffect(noteId) {
        // 新建笔记没有可读的旧内容，首帧即允许写盘。
        val id = noteId ?: run {
            state.loaded = true
            return@LaunchedEffect
        }
        NotesCenter.noteById(id)?.let { note ->
            state.title = note.title
            state.body = note.body
            state.savedTitle = note.title
            state.savedBody = note.body
            state.savedId = note.id
        }
        state.loaded = true
    }

    /**
     * 把当前草稿写盘；没有新内容或归一化后全空时是 no-op。
     *
     * 比较用归一化文本：保存会把 trim / 截断后的值写回，拿原始输入比会永远「脏」。
     * 空内容保留最后有效内容（`saveNote` 拒写空内容），清空后重进会看到上次保存的文本。
     */
    suspend fun flush() {
        if (!state.loaded) return
        writeMutex.withLock {
            val draft = Note(
                id = state.savedId.orEmpty(),
                title = state.title,
                body = state.body,
                createdAtMillis = 0L,
                updatedAtMillis = 0L,
            ).normalized()
            if (draft.title.isEmpty() && draft.body.isEmpty()) return
            if (draft.title == state.savedTitle && draft.body == state.savedBody) return
            val saved = NotesCenter.saveNote(state.savedId, state.title, state.body) ?: return
            state.savedId = saved.id
            state.savedTitle = saved.title
            state.savedBody = saved.body
        }
    }

    fun scheduleSave() {
        saveJob.job?.cancel()
        saveJob.job = scope.launch {
            delay(AutoSaveDebounceMillis)
            flush()
        }
    }

    fun flushNow() {
        saveJob.job?.cancel()
        saveJob.job = scope.launch { flush() }
    }

    fun handleBack() {
        saveJob.job?.cancel()
        scope.launch {
            flush()
            onBack()
        }
    }

    /**
     * 切模式。编辑 → 阅读先把键盘收完再换内容（ui-guidelines §3.2-7：不在 IME 下滑途中拆输入框）；
     * 源码 ↔ 实时预览共用同一个输入框，只换显示变换，不需要等键盘。
     */
    fun requestMode(target: NoteViewMode) {
        if (target == mode) return
        modeJob.job?.cancel()
        if (target == NoteViewMode.Reading) {
            // 阅读态不组合输入框；丢弃未消费的格式插入，避免下次回来时落到错误位置。
            formatInsert = null
            formatWrap = false
            keyboard?.hide()
            modeJob.job = scope.launch {
                withTimeoutOrNull(ImeSettleTimeoutMillis) {
                    snapshotFlow { imeVisible }.first { !it }
                }
                modeOrdinal = NoteViewMode.Reading.ordinal
            }
        } else {
            lastEditOrdinal = target.ordinal
            modeOrdinal = target.ordinal
        }
    }

    // 应用退到后台 / 被系统收起时也要把最后一次编辑落盘。
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flushNow() }
    BackHandler(onBack = ::handleBack)

    LunoPage(
        title = stringResource(if (noteId == null) R.string.note_add else R.string.note_title),
        onBack = ::handleBack,
        actions = {
            if (mode == NoteViewMode.Reading) {
                PressIconButton(onClick = { requestMode(lastEditMode) }) {
                    Icon(
                        imageVector = LunoIcons.Edit.vector,
                        contentDescription = stringResource(R.string.note_mode_edit),
                    )
                }
            } else {
                PressIconButton(onClick = { requestMode(NoteViewMode.Reading) }) {
                    Icon(
                        imageVector = LunoIcons.Visibility.vector,
                        contentDescription = stringResource(R.string.note_mode_reading),
                    )
                }
            }
            LunoMenuIconButton(
                state = menuState,
                icon = LunoIcons.MoreVert,
                contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
            )
        },
        dialogs = {
            if (showArchiveConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.note_archive_confirm_title),
                    text = stringResource(R.string.note_archive_confirm_text),
                    confirmLabel = stringResource(R.string.note_archive),
                    destructive = true,
                    onConfirm = {
                        showArchiveConfirm = false
                        saveJob.job?.cancel()
                        scope.launch {
                            // 归档前先落盘：归档项之后可能被恢复，不能丢最后一次编辑。
                            flush()
                            state.savedId?.let { NotesCenter.setArchived(it, true) }
                            onBack()
                        }
                    },
                    onDismissRequest = { showArchiveConfirm = false },
                )
            }
        },
    ) {
        // 模式菜单：三种视图 + 归档（破坏性操作留在 ⋮，不进底栏）。
        LunoDropdownMenu(state = menuState) {
            ModeMenuItem(
                text = stringResource(R.string.note_mode_source),
                selected = mode == NoteViewMode.Source,
                onSelect = { requestMode(NoteViewMode.Source) },
            )
            ModeMenuItem(
                text = stringResource(R.string.note_mode_live),
                selected = mode == NoteViewMode.LivePreview,
                onSelect = { requestMode(NoteViewMode.LivePreview) },
            )
            ModeMenuItem(
                text = stringResource(R.string.note_mode_reading),
                selected = mode == NoteViewMode.Reading,
                onSelect = { requestMode(NoteViewMode.Reading) },
            )
            if (state.savedId != null) {
                LunoMenuDivider()
                LunoDropdownMenuItem(
                    text = stringResource(R.string.note_archive),
                    isError = true,
                    onClick = { showArchiveConfirm = true },
                )
            }
        }

        if (mode == NoteViewMode.Reading) {
            NoteReadingPane(
                title = state.title,
                body = state.body,
                onOpenUrl = { url -> context.launchUrl(url) },
                emptyText = stringResource(R.string.note_reading_empty),
                editLabel = stringResource(R.string.note_mode_edit),
                onEdit = { requestMode(lastEditMode) },
            )
        } else {
            val palette = rememberMarkdownPreviewPalette()
            val transformation = remember(palette, mode) {
                if (mode == NoteViewMode.Source) {
                    sourceHighlightTransformation(palette)
                } else {
                    livePreviewTransformation(palette)
                }
            }
            val formatItems = listOf(
                FormatItem(stringResource(R.string.note_format_heading), stringResource(R.string.note_format_insert_heading)),
                FormatItem(stringResource(R.string.note_format_bold), MarkdownBoldMarker, wrapSelection = true),
                FormatItem(stringResource(R.string.note_format_italic), MarkdownItalicMarker, wrapSelection = true),
                FormatItem(stringResource(R.string.note_format_strike), MarkdownStrikeMarker, wrapSelection = true),
                FormatItem(stringResource(R.string.note_format_list), stringResource(R.string.note_format_insert_list)),
                FormatItem(stringResource(R.string.note_format_task), stringResource(R.string.note_format_insert_task)),
                FormatItem(stringResource(R.string.note_format_quote), stringResource(R.string.note_format_insert_quote)),
                FormatItem(stringResource(R.string.note_format_code), MarkdownCodeMarker, wrapSelection = true),
                FormatItem(
                    stringResource(R.string.note_format_code_block),
                    stringResource(R.string.note_format_insert_code_block),
                ),
                FormatItem(stringResource(R.string.note_format_link), stringResource(R.string.note_format_insert_link)),
                FormatItem(stringResource(R.string.note_format_divider), stringResource(R.string.note_format_insert_divider)),
            )
            LunoDropdownMenu(state = formatMenuState) {
                formatItems.forEach { item ->
                    LunoDropdownMenuItem(
                        text = item.label,
                        onClick = {
                            formatInsert = item.token
                            formatWrap = item.wrapSelection
                        },
                    )
                }
            }
            list {
                section {
                    customRow(key = "title") { shape ->
                        LunoCardInput(
                            value = state.title,
                            onValueChange = {
                                state.title = it
                                scheduleSave()
                            },
                            placeholder = stringResource(R.string.note_title_hint),
                            singleLine = true,
                            shape = shape,
                            // 标题回车跳正文（Next 的默认 IME 行为就是焦点下移；正文多行，Done 收键盘）。
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        )
                    }
                    customRow(key = "body") { shape ->
                        LunoCardInput(
                            value = state.body,
                            onValueChange = {
                                state.body = it
                                scheduleSave()
                            },
                            placeholder = stringResource(R.string.note_body_hint),
                            singleLine = false,
                            minLines = 10,
                            shape = shape,
                            // 行高借 titleLarge（28sp）：H1 22sp 也有足够行距，正文本身仍用 bodyLarge。
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = MaterialTheme.typography.titleLarge.lineHeight,
                            ),
                            trailing = {
                                Box {
                                    LunoMenuIconButton(
                                        state = formatMenuState,
                                        icon = LunoIcons.TextFields,
                                        contentDescription = stringResource(R.string.note_format),
                                    )
                                }
                            },
                            insertRequest = formatInsert,
                            onInsertRequestConsumed = { formatInsert = null },
                            insertWrapsSelection = formatWrap,
                            outputTransformation = transformation,
                        )
                    }
                }
            }
        }
    }
}

/** 阅读模式内容：标题 + Markdown 块（逐块进 LazyColumn，长文不整页组合）。 */
@Composable
private fun LunoPageScope.NoteReadingPane(
    title: String,
    body: String,
    onOpenUrl: (String) -> Unit,
    emptyText: String,
    editLabel: String,
    onEdit: () -> Unit,
) {
    val document by produceState<Document?>(initialValue = null, body) {
        value = withContext(Dispatchers.Default) { MarkdownParser.parseCached(body) }
    }
    list {
        if (title.isNotBlank()) {
            block(key = "note_reading_title") {
                SelectionContainer {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = CardInnerSpacing),
                    )
                }
            }
        }
        lazy {
            document?.let { markdownReadingItems(it, onOpenUrl) }
        }
        if (title.isBlank() && body.isBlank()) {
            block(key = "note_reading_empty") {
                EmptyState(
                    message = emptyText,
                    icon = LunoIcons.Description,
                    action = {
                        PressTextButton(onClick = onEdit) {
                            Text(editLabel)
                        }
                    },
                )
            }
        }
    }
}

/** 菜单里的模式项：selected 由菜单宿主画选中底，不再自己塞勾图标。 */
@Composable
private fun ModeMenuItem(
    text: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    LunoDropdownMenuItem(
        text = text,
        selected = selected,
        onClick = onSelect,
    )
}

/** 自动保存 / 模式切换的挂起任务句柄：不放进 Compose state，避免每次排期都触发重组。 */
private class JobRef {
    var job: Job? = null
}

/** IME 可见性（只读翻转，不逐帧重组）。 */
@Composable
private fun rememberImeVisible(): State<Boolean> {
    val density = LocalDensity.current
    val insets = WindowInsets.ime
    return remember(density, insets) {
        derivedStateOf { insets.getBottom(density) > 0 }
    }
}
