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
import hunoia.luno.records.R
import hunoia.luno.records.domain.NotesCenter
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.component.sheet.ConfirmDialog
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch

/**
 * 笔记编辑页（[noteId] 为空 = 新建）。
 *
 * 大量长文用整页而不是弹层：多行输入会持续长高，固定高度容器放不下（ui-guidelines §1 第 5 条）。
 * 显式保存（底栏主操作），返回未保存直接丢弃、先二次确认；删除走归档（顶栏 ⋮ + 确认，
 * 破坏性操作不进底栏，§3.2 第 11 / 12 条）。
 */
@Composable
fun NoteEditScreen(
    noteId: String?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var title by remember(noteId) { mutableStateOf("") }
    var body by remember(noteId) { mutableStateOf("") }
    // 已落库的基线：判断是否有未保存修改只用它，不随输入变化。
    var savedTitle by remember(noteId) { mutableStateOf("") }
    var savedBody by remember(noteId) { mutableStateOf("") }
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(noteId) {
        val id = noteId ?: return@LaunchedEffect
        NotesCenter.noteById(id)?.let { note ->
            title = note.title
            body = note.body
            savedTitle = note.title
            savedBody = note.body
        }
    }

    val dirty = title != savedTitle || body != savedBody
    val savable = title.isNotBlank() || body.isNotBlank()
    val saveLabel = stringResource(R.string.note_save)

    fun save() {
        if (!savable) return
        scope.launch {
            NotesCenter.saveNote(noteId, title, body)
            onBack()
        }
    }

    fun requestBack() {
        if (dirty) showDiscardConfirm = true else onBack()
    }

    // 系统返回：有未保存修改时先拦一次，交给确认弹窗。
    BackHandler(enabled = dirty) { showDiscardConfirm = true }

    val menuState = rememberLunoMenuState()

    LunoPage(
        title = stringResource(if (noteId == null) R.string.note_add else R.string.note_title),
        onBack = ::requestBack,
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
        bottomBar = { haze ->
            LunoActionBar(hazeState = haze) {
                LunoActionBarItem(
                    onClick = ::save,
                    icon = LunoIcons.Save,
                    contentDescription = saveLabel,
                    enabled = savable,
                )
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
                        noteId?.let { id ->
                            scope.launch {
                                NotesCenter.setArchived(id, true)
                                onBack()
                            }
                        }
                    },
                    onDismissRequest = { showArchiveConfirm = false },
                )
            }
            if (showDiscardConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.note_delete_discard_title),
                    text = stringResource(R.string.note_delete_discard_text),
                    confirmLabel = stringResource(R.string.note_discard),
                    destructive = true,
                    onConfirm = {
                        showDiscardConfirm = false
                        onBack()
                    },
                    onDismissRequest = { showDiscardConfirm = false },
                )
            }
        },
    ) {
        list {
            section {
                customRow(key = "title") { shape ->
                    LunoCardInput(
                        value = title,
                        onValueChange = { title = it },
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
                        onValueChange = { body = it },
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
