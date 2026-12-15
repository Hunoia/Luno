package hunoia.luno.notes.markdown

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.text.TextRange

/**
 * 回车续列表（与 Obsidian 的 list continuation 同型）的纯逻辑：
 * 在列表 / 任务项末尾回车时自动带上同款前缀；空项回车直接退出列表（连前缀带换行删掉）。
 *
 * 只处理「单个换行插入」：多行粘贴、替换选区等一律保持默认行为，避免误改用户内容。
 * 纯函数、无 Compose 状态，单测直接断言返回值。
 */
internal object ListContinuation {

    private val Unordered =
        Regex("""^( {0,3})([-*+])( \[[ xX]])? (.*)$""")

    private val Ordered =
        Regex("""^( {0,3})(\d{1,9})([.)])( \[[ xX]])? (.*)$""")

    /**
     * 一次编辑：[start, end) 换成 [text]；[cursor] 是编辑后的光标位置（-1 = 不指定）。
     */
    data class Edit(val start: Int, val end: Int, val text: String, val cursor: Int = -1)

    /**
     * 换行插入后的续行编辑。
     *
     * @param text 已完成换行插入的完整文本
     * @param newlineIndex 新插入的 `\n` 下标
     * @return null = 不处理（不在列表行 / 不是列表前缀行）
     */
    fun onNewline(text: String, newlineIndex: Int): Edit? {
        if (newlineIndex !in text.indices || text[newlineIndex] != '\n') return null
        val lineStart = text.lastIndexOf('\n', newlineIndex - 1).let { if (it < 0) 0 else it + 1 }
        val line = text.substring(lineStart, newlineIndex)
        Unordered.matchEntire(line)?.let { match ->
            val indent = match.groupValues[1]
            val bullet = match.groupValues[2]
            val task = match.groupValues[3]
            val content = match.groupValues[4]
            // 空列表项：回车退出列表（删掉前缀 + 刚插入的换行），光标回到行首。
            if (content.isBlank()) return Edit(lineStart, newlineIndex + 1, "", cursor = lineStart)
            // 任务项续行固定给未勾选的新项（与 Obsidian 一致；已勾选的旧项不复制勾选态）。
            val prefix = if (task.isNotEmpty()) "$indent$bullet [ ] " else "$indent$bullet "
            return Edit(newlineIndex + 1, newlineIndex + 1, prefix, cursor = newlineIndex + 1 + prefix.length)
        }
        Ordered.matchEntire(line)?.let { match ->
            val indent = match.groupValues[1]
            val number = match.groupValues[2].toIntOrNull() ?: return null
            val delimiter = match.groupValues[3]
            val task = match.groupValues[4]
            val content = match.groupValues[5]
            if (content.isBlank()) return Edit(lineStart, newlineIndex + 1, "", cursor = lineStart)
            val prefix = if (task.isNotEmpty()) {
                "$indent${number + 1}$delimiter [ ] "
            } else {
                "$indent${number + 1}$delimiter "
            }
            return Edit(newlineIndex + 1, newlineIndex + 1, prefix, cursor = newlineIndex + 1 + prefix.length)
        }
        return null
    }
}

/**
 * 把 [ListContinuation] 接到输入层的 `InputTransformation`：只在「插入恰好一个 `\n`」时生效。
 *
 * 输入层改写是 `TextFieldState.text` 的真实内容（不是显示层的 OutputTransformation），
 * 落库 / 撤销 / 复制都拿到续行后的文本。
 */
internal object ListContinuationInputTransformation : InputTransformation {

    override fun TextFieldBuffer.transformInput() {
        val changeList = changes
        if (changeList.changeCount != 1) return
        val current = changeList.getRange(0)
        val original = changeList.getOriginalRange(0)
        if (current.length != 1 || !original.collapsed) return
        val buffer = asCharSequence()
        if (current.start !in buffer.indices || buffer[current.start] != '\n') return
        val edit = ListContinuation.onNewline(buffer.toString(), current.start) ?: return
        replace(edit.start, edit.end, edit.text)
        if (edit.cursor >= 0) selection = TextRange(edit.cursor)
    }
}
