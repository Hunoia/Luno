package hunoia.luno.records.note

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import hunoia.luno.config.model.records.Note
import hunoia.luno.config.model.records.normalized
import hunoia.luno.records.R
import hunoia.luno.records.domain.NotesCenter
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 输入停止多久后落盘：与习惯编辑同一手感。 */
private const val AutoSaveDebounceMillis = 400L

/**
 * 笔记编辑页（[noteId] 为空 = 新建）。
 *
 * 大量长文用整页而不是弹层：多行输入会持续长高，固定高度容器放不下（ui-guidelines §1 第 5 条）。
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
    val saveJob = remember { SaveJobHolder() }
    var title by remember(noteId) { mutableStateOf("") }
    var body by remember(noteId) { mutableStateOf("") }
    // 已落库的 id：新建笔记首次自动保存后才有值，后续保存都更新同一条。
    var savedId by remember(noteId) { mutableStateOf(noteId) }
    // 已落库基线（归一化后的文本）：判断「有没有新内容」只跟它比。
    var savedTitle by remember(noteId) { mutableStateOf("") }
    var savedBody by remember(noteId) { mutableStateOf("") }
    var loaded by remember(noteId) { mutableStateOf(noteId == null) }
    var showArchiveConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(noteId) {
        val id = noteId ?: return@LaunchedEffect
        NotesCenter.noteById(id)?.let { note ->
            title = note.title
            body = note.body
            savedTitle = note.title
            savedBody = note.body
        }
        loaded = true
    }

    /**
     * 把当前草稿写盘；没有新内容或归一化后全空时是 no-op。
     *
     * 比较用归一化文本：保存会把 trim / 截断后的值写回，拿原始输入比会永远「脏」。
     * 空内容保留最后有效内容（`saveNote` 拒写空内容），清空后重进会看到上次保存的文本。
     */
    suspend fun flush() {
        if (!loaded) return
        writeMutex.withLock {
            val draft = Note(
                id = savedId.orEmpty(),
                title = title,
                body = body,
                createdAtMillis = 0L,
                updatedAtMillis = 0L,
            ).normalized()
            if (draft.title.isEmpty() && draft.body.isEmpty()) return
            if (draft.title == savedTitle && draft.body == savedBody) return
            val saved = NotesCenter.saveNote(savedId, title, body) ?: return
            savedId = saved.id
            savedTitle = saved.title
            savedBody = saved.body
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

    // 应用退到后台 / 被系统收起时也要把最后一次编辑落盘。
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flushNow() }
    BackHandler(onBack = ::handleBack)

    val menuState = rememberLunoMenuState()

    LunoPage(
        title = stringResource(if (noteId == null) R.string.note_add else R.string.note_title),
        onBack = ::handleBack,
        actions = {
            if (noteId != null) {
                var bounds by remember { mutableStateOf(Rect.Zero) }
                Box {
                    PressIconButton(
                        onClick = { menuState.openAt(bounds.bottomLeft) },
                        modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
                    ) {
                        Icon(
                            imageVector = LunoIcons.MoreVert.vector,
                            contentDescription = stringResource(hunoia.luno.design.R.string.more_options),
                        )
                    }
                    LunoDropdownMenu(state = menuState) {
                        LunoDropdownMenuItem(
                            text = stringResource(R.string.note_archive),
                            isError = true,
                            onClick = { showArchiveConfirm = true },
                        )
                    }
                }
            }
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
                            savedId?.let { NotesCenter.setArchived(it, true) }
                            onBack()
                        }
                    },
                    onDismissRequest = { showArchiveConfirm = false },
                )
            }
        },
    ) {
        list {
            section {
                customRow(key = "title") { shape ->
                    LunoCardInput(
                        value = title,
                        onValueChange = {
                            title = it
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
                        value = body,
                        onValueChange = {
                            body = it
                            scheduleSave()
                        },
                        placeholder = stringResource(R.string.note_body_hint),
                        singleLine = false,
                        minLines = 10,
                        shape = shape,
                    )
                }
            }
        }
    }
}

/** 自动保存的挂起任务句柄：不放进 Compose state，避免每次排期都触发重组。 */
private class SaveJobHolder {
    var job: Job? = null
}
