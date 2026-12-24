package hunoia.luno.ui.component.input

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.flow.collectLatest

/**
 * 受控字符串 → [TextFieldState] 的桥。
 *
 * foundation 1.13.0 起 `BasicTextField(value, onValueChange)` 弃用，state 是唯一事实源：
 * 内部编辑经 [snapshotFlow] 上报给 [onValueChange]，外部写入（吸管取色、代码改值）在下一帧回写
 * state。文本已等于目标值时不重复写入，避免和 IME 合成态打架。
 *
 * [insertRequest] 非空时在**当前光标 / 选区**插入一次文本（占位下拉用），
 * 插入后回调 [onInsertRequestConsumed]；调用方负责把请求状态清空。
 *
 * [insertWrapsSelection] 为 true 时把 [insertRequest] 当对称标记（如 `**`）：有选区就前后各插一次、
 * 选中内容原样保留；无选区就插入一对标记并把光标放在中间。笔记的格式菜单用这条路径，
 * 模板占位仍走原来的替换语义。
 *
 * [textEditCommand] 非空时读取当前文本与选区、应用一次 [TextEdit]，再回调
 * [onTextEditCommandConsumed]；整行格式切换这类“先看上下文再改”的动作走这条路径。
 *
 * 外部值若做了归一化（过滤 / 大写），等长时保住光标位置，长度变化（过滤掉字符）才放到末尾。
 */
@Composable
fun rememberControlledTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
    insertRequest: String? = null,
    onInsertRequestConsumed: () -> Unit = {},
    insertWrapsSelection: Boolean = false,
    textEditCommand: TextEditCommand? = null,
    onTextEditCommandConsumed: () -> Unit = {},
): TextFieldState {
    val state = rememberTextFieldState(value)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestConsumed by rememberUpdatedState(onInsertRequestConsumed)
    val latestEditConsumed by rememberUpdatedState(onTextEditCommandConsumed)
    fun syncExternalValue(target: String) {
        val current = state.text.toString()
        if (current == target) return
        // 只做大小写 / 等长归一化时保住光标位置，否则（过滤掉字符）放到末尾，与旧的
        // value 重载口径一致：文本被外部改写时光标不会停在中间。
        val keepCaret = current.length == target.length
        val caret = state.selection.start
        state.setTextAndPlaceCursorAtEnd(target)
        if (keepCaret) {
            state.edit { selection = TextRange(caret.coerceIn(0, target.length)) }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collectLatest { text ->
            if (text != latestValue) {
                latestOnValueChange(text)
                // 父级拒绝 onValueChange 时 value 不变，LaunchedEffect(state, value) 不会重跑：
                // 等两帧让父级重组完成后仍与受控值不一致，就把输入框回落到受控值。
                withFrameNanos { }
                withFrameNanos { }
                val controlled = latestValue
                if (state.text.toString() != controlled) syncExternalValue(controlled)
            }
        }
    }
    LaunchedEffect(state, value) {
        syncExternalValue(value)
    }
    LaunchedEffect(insertRequest, insertWrapsSelection) {
        if (insertRequest.isNullOrEmpty()) return@LaunchedEffect
        if (insertWrapsSelection) {
            state.edit {
                val min = selection.min
                val max = selection.max
                // 先补后半段，再补前半段：前半段插入不会影响已算好的后半段下标。
                replace(max, max, insertRequest)
                replace(min, min, insertRequest)
                selection = TextRange(min + insertRequest.length, max + insertRequest.length)
            }
        } else {
            state.edit { replace(selection.min, selection.max, insertRequest) }
        }
        latestConsumed()
    }
    LaunchedEffect(textEditCommand) {
        val command = textEditCommand ?: return@LaunchedEffect
        val edit = command.edit(state.text.toString(), state.selection) ?: return@LaunchedEffect
        state.edit {
            replace(edit.start, edit.end, edit.replacement)
            selection = edit.selection
        }
        latestEditConsumed()
    }
    return state
}
