package hunoia.luno.notes.markdown

import androidx.compose.ui.text.TextRange

/** 整行 Markdown 块级格式：标题 / 无序列表 / 任务 / 引用。 */
internal enum class BlockStyle { Heading, Bullet, Task, Quote }

/**
 * 一次整块替换：把 `[start, end)` 换成 [replacement]，替换后选区为 [selection]。
 *
 * 与 `ListContinuation.Edit` 同型但多带选区：块级格式要保留用户的多行选择。
 */
internal data class BlockEdit(
    val start: Int,
    val end: Int,
    val replacement: String,
    val selection: TextRange,
)

/**
 * 整行 Markdown 前缀切换（与 Obsidian 的 toggle heading / list / quote 同型）。
 *
 * - 无选区 = 当前行；有选区 = 覆盖到的所有行。
 * - 标题 / 列表 / 任务互斥，引用与它们正交。
 * - 所有目标行都已是该样式时取消；否则补齐（已有别的块级前缀会被替换）。
 * - 保留行首缩进与引用层级；引用统一写成 `> `。
 *
 * 纯函数、无 Compose 状态；`selection` 用 [TextRange] 只是因为输入桥也用它。
 */
internal object BlockFormat {

    private const val HeadingPrefix = "## "
    private const val BulletPrefix = "- "
    private const val TaskPrefix = "- [ ] "
    private const val QuotePrefix = "> "

    private val Heading = Regex("""^(#{1,6})([ \t]+|$)""")
    private val Task = Regex("""^([-*+])([ \t]+)\[[ xX]\]([ \t]+|$)""")
    private val Bullet = Regex("""^([-*+]|\d{1,9}[.)])([ \t]+|$)""")

    private enum class Head { None, Heading, Bullet, Task }

    private data class ParsedLine(
        val indent: String,
        val quoteRaw: String,
        val quoteDepth: Int,
        val head: Head,
        val headRaw: String,
        val body: String,
    ) {
        val prefixLength: Int get() = indent.length + quoteRaw.length + headRaw.length
    }

    private data class OutLine(
        val text: String,
        val oldStart: Int,
        val oldEnd: Int,
        val oldPrefixLength: Int,
        val newPrefixLength: Int,
        val newStart: Int,
        val newEnd: Int,
    )

    fun toggle(text: String, selection: TextRange, style: BlockStyle): BlockEdit {
        val rawStart = selection.min.coerceIn(0, text.length)
        val rawEnd = selection.max.coerceIn(0, text.length)
        val start = if (rawStart == 0) 0 else text.lastIndexOf('\n', rawStart - 1) + 1
        val end = if (text.isEmpty()) {
            0
        } else {
            val from = (if (rawEnd > rawStart) rawEnd - 1 else rawStart).coerceIn(0, text.length - 1)
            val found = text.indexOf('\n', from).let { if (it < 0) text.length else it }
            // 光标在尾随换行之后（text = "abc\n"、selection = 4）：start == 4 而 indexOf
            // 找到的是那个换行本身（3），直接 substring(4, 3) 会越界。夹到 start 视为空行。
            found.coerceAtLeast(start)
        }

        val rawLines = text.substring(start, end).split('\n')
        val parsed = rawLines.map(::parseLine)
        val allHeading = parsed.all { it.head == Head.Heading }
        val allBullet = parsed.all { it.head == Head.Bullet }
        val allTask = parsed.all { it.head == Head.Task }
        val allQuoted = parsed.all { it.quoteDepth > 0 }

        var oldCursor = start
        var newCursor = start
        val lines = parsed.mapIndexed { index, line ->
            val oldStart = oldCursor
            oldCursor += rawLines[index].length + 1
            val newQuote = when (style) {
                BlockStyle.Quote -> {
                    val depth = if (allQuoted) {
                        (line.quoteDepth - 1).coerceAtLeast(0)
                    } else if (line.quoteDepth == 0) {
                        1
                    } else {
                        line.quoteDepth
                    }
                    QuotePrefix.repeat(depth)
                }

                else -> line.quoteRaw
            }
            val newHead = when (style) {
                BlockStyle.Heading -> if (allHeading) "" else HeadingPrefix
                BlockStyle.Bullet -> if (allBullet) "" else BulletPrefix
                BlockStyle.Task -> if (allTask) "" else TaskPrefix
                BlockStyle.Quote -> line.headRaw
            }
            val newText = line.indent + newQuote + newHead + line.body
            OutLine(
                text = newText,
                oldStart = oldStart,
                oldEnd = oldStart + rawLines[index].length,
                oldPrefixLength = line.prefixLength,
                newPrefixLength = line.indent.length + newQuote.length + newHead.length,
                newStart = newCursor,
                newEnd = newCursor + newText.length,
            ).also { newCursor += newText.length + 1 }
        }

        val replacement = lines.joinToString("\n") { it.text }
        fun mapOffset(offset: Int): Int {
            val line = lines.lastOrNull { offset in it.oldStart..it.oldEnd } ?: lines.last()
            val relative = offset - line.oldStart
            return if (relative < line.oldPrefixLength) {
                line.newStart + minOf(relative, line.newPrefixLength)
            } else {
                line.newStart + line.newPrefixLength + (relative - line.oldPrefixLength)
            }
        }

        return BlockEdit(
            start = start,
            end = end,
            replacement = replacement,
            selection = TextRange(mapOffset(rawStart), mapOffset(rawEnd)),
        )
    }

    private fun parseLine(line: String): ParsedLine {
        val indent = line.takeWhile { it == ' ' || it == '\t' }
        var rest = line.substring(indent.length)

        val quote = StringBuilder()
        var depth = 0
        while (rest.startsWith('>')) {
            quote.append('>')
            rest = rest.substring(1)
            if (rest.startsWith(' ') || rest.startsWith('\t')) {
                quote.append(rest[0])
                rest = rest.substring(1)
            }
            depth += 1
        }

        val task = Task.find(rest)?.takeIf { it.range.first == 0 }
        val heading = Heading.find(rest)?.takeIf { it.range.first == 0 }
        val bullet = Bullet.find(rest)?.takeIf { it.range.first == 0 }
        val (head, headRaw) = when {
            task != null -> Head.Task to task.value
            heading != null -> Head.Heading to heading.value
            bullet != null -> Head.Bullet to bullet.value
            else -> Head.None to ""
        }
        return ParsedLine(
            indent = indent,
            quoteRaw = quote.toString(),
            quoteDepth = depth,
            head = head,
            headRaw = headRaw,
            body = rest.substring(headRaw.length),
        )
    }
}
