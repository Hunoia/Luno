package hunoia.luno.ui.component.input

import androidx.compose.ui.text.TextRange

/**
 * 一次外部文本替换：把 `[start, end)` 换成 [replacement]，并把选区恢复为 [selection]。
 *
 * 与 `insertRequest` 的区别：插入只认当前光标 / 选区，块级操作（整行前缀切换）需要先读
 * 当前文本和选区才能算出替换范围，所以由 [TextEditCommand] 在桥内部完成计算。
 */
data class TextEdit(
    val start: Int,
    val end: Int,
    val replacement: String,
    val selection: TextRange,
)

/**
 * 需要读取当前文本与选区才能算出的外部编辑。
 *
 * 返回 null = 本次不处理（例如没有可作用的行）；桥只在每次新命令到达时执行一次，
 * 调用方负责把命令置空（见 `onTextEditCommandConsumed`）。
 */
fun interface TextEditCommand {
    fun edit(text: String, selection: TextRange): TextEdit?
}
