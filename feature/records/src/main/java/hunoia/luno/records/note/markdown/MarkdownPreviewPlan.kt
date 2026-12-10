package hunoia.luno.records.note.markdown

import androidx.compose.ui.text.TextRange
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Document
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.LinkReferenceDefinition
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import java.util.Arrays

/** 实时预览 / 源码模式要落到的显示样式；具体 SpanStyle 由主题层在渲染时映射。 */
internal enum class MarkdownSpanKind {
    Heading1,
    Heading2,
    Heading3,
    Heading4,
    Heading5,
    Heading6,
    Bold,
    Italic,
    Strikethrough,
    InlineCode,
    Link,
    Quote,
    CodeBlock,
    Marker,
}

/** 显示层替换（只改展示，不改 `TextFieldState.text`）。 */
internal data class MarkdownReplace(val range: TextRange, val text: String)

internal data class MarkdownStyle(val range: TextRange, val kind: MarkdownSpanKind)

internal data class MarkdownPreviewPlan(
    val replacements: List<MarkdownReplace>,
    val styles: List<MarkdownStyle>,
) {
    /**
     * 原文下标 → 显示下标。替换区间内部映射到替换文本末尾（光标在隐藏标记里时落在可见文字边上）。
     */
    fun displayOffset(offset: Int): Int {
        var delta = 0
        for (replace in replacements.sortedBy { it.range.start }) {
            if (offset >= replace.range.end) {
                delta += replace.text.length - (replace.range.end - replace.range.start)
            } else if (offset > replace.range.start) {
                return replace.range.start + delta + replace.text.length
            }
        }
        return offset + delta
    }
}

/**
 * Markdown 实时预览的纯变换：`(原文, 选区) → 删除区间 + 样式区间`。
 *
 * 规则（与 Obsidian live preview 同型，但只做文本层能表达的部分）：
 * - 选区所在行的语法标记保留并淡显，其余行的标记删除；
 * - 列表 `-` 换成 `•`、任务项换成 `☐/☑`；有序列表编号保留；
 * - 标题、强调、行内代码、引用的内容加样式；
 * - 围栏代码块保留围栏行（便于编辑语言 / 闭合），只给内容加等宽 + 底色；
 * - 表格在实时预览里保持源码，阅读模式才渲染。
 *
 * 纯函数、无 Compose 依赖（除 [TextRange]），单测直接断言区间。
 */
internal object MarkdownPreviewPlanner {

    /** 超过这个长度不做逐键变换：解析 + 区间规划在长文上会争帧，退回源码样貌。 */
    const val MaxTransformLength = 20_000

    fun plan(
        text: String,
        selection: TextRange,
        hideMarkers: Boolean,
    ): MarkdownPreviewPlan {
        if (text.isEmpty() || text.length > MaxTransformLength) {
            return MarkdownPreviewPlan(emptyList(), emptyList())
        }
        val document = MarkdownParser.parseCached(text)
        val builder = Builder(text, selection, hideMarkers)
        document.children().forEach { builder.block(it) }
        return MarkdownPreviewPlan(builder.replacements.toList(), builder.styles.toList())
    }
}

private class Builder(
    private val text: String,
    selection: TextRange,
    private val hideMarkers: Boolean,
) {
    val replacements = mutableListOf<MarkdownReplace>()
    val styles = mutableListOf<MarkdownStyle>()

    private val lineStarts: IntArray = buildList {
        add(0)
        text.forEachIndexed { index, char -> if (char == '\n') add(index + 1) }
    }.toIntArray()

    private val activeLines: IntRange = run {
        val start = lineOf(selection.min.coerceIn(0, text.length))
        val end = lineOf(selection.max.coerceIn(0, text.length))
        if (start <= end) start..end else end..start
    }

    fun block(node: Node) {
        when (node) {
            is Heading -> heading(node)

            is Paragraph -> {
                val range = span(node)
                if (range != null) {
                    if (node.inQuote()) style(range, MarkdownSpanKind.Quote)
                    inlineChildren(node)
                }
            }

            is BulletList -> list(node, ordered = false)

            is OrderedList -> list(node, ordered = true)

            is BlockQuote -> {
                quotePrefixes(node)
                node.children().forEach { block(it) }
            }

            is FencedCodeBlock -> fencedCode(node)

            is IndentedCodeBlock -> span(node)?.let { style(it, MarkdownSpanKind.CodeBlock) }

            is ThematicBreak -> span(node)?.let { dim(it) }

            // 表格、HTML、引用定义在实时预览里保持源码；只做淡显，不隐藏。
            is TableBlock -> Unit

            is HtmlBlock -> span(node)?.let { dim(it) }

            is LinkReferenceDefinition -> span(node)?.let { dim(it) }

            is Document -> node.children().forEach { block(it) }

            else -> node.children().forEach { block(it) }
        }
    }

    private fun heading(node: Heading) {
        val contentStart = node.firstChild?.sourceStart() ?: return
        val range = span(node) ?: return
        marker(TextRange(range.start, contentStart))
        val content = TextRange(contentStart, range.end)
        style(content, headingKind(node.level))
        if (node.inQuote()) style(content, MarkdownSpanKind.Quote)
        inlineChildren(node)
    }

    private fun list(node: Node, ordered: Boolean) {
        node.children().forEach { item ->
            if (item !is ListItem) return@forEach
            val itemStart = item.sourceStart()
            if (itemStart < 0) return@forEach
            // 任务列表的 TaskListItemMarker 是 ListItem 的直接子节点且没有 source span；
            // Paragraph 的源区间从 `[x] ` 开始（不含列表符号），所以任务前缀要按正文前面的方括号扫描。
            val taskMarker = item.firstChild as? TaskListItemMarker
            // 列表项可能直接以代码块 / 引用开头（没有段落），取第一个有源位置的子节点作正文起点。
            val contentStart = item.children()
                .map { it.sourceStart() }
                .firstOrNull { it >= 0 }
                ?: return@forEach
            if (contentStart <= itemStart) return@forEach
            var markerEnd = contentStart
            if (taskMarker != null) {
                val paragraphStart = item.children().filterIsInstance<Paragraph>().firstOrNull()?.sourceStart()
                if (paragraphStart != null && paragraphStart > itemStart) {
                    val windowEnd = (paragraphStart + TaskPrefixScanLimit).coerceAtMost(text.length)
                    val prefix = TaskTextPrefix.find(text.substring(paragraphStart, windowEnd))
                    if (prefix != null) markerEnd = paragraphStart + prefix.range.last + 1
                }
            }
            val markerRange = TextRange(itemStart, markerEnd)
            when {
                // 任务项：`- [ ] ` / `- [x] ` → 方框；当前行仍然显示源码。
                taskMarker != null -> if (hideMarkers && !isActive(markerRange)) {
                    replace(markerRange, if (taskMarker.isChecked) "☑ " else "☐ ")
                } else {
                    dim(markerRange)
                }

                // 有序列表编号是内容的一部分，任何模式都保留。
                ordered -> dim(markerRange)

                else -> if (hideMarkers && !isActive(markerRange)) {
                    replace(markerRange, "• ")
                } else {
                    dim(markerRange)
                }
            }
            item.children().forEach { child ->
                if (child is Paragraph) {
                    inlineParagraph(child)
                } else if (child !is TaskListItemMarker) {
                    block(child)
                }
            }
        }
    }

    /** 列表项里的段落没有 quote 颜色以外的新语义；段落自己的 inline 照常处理。 */
    private fun inlineParagraph(node: Paragraph) {
        val range = span(node)
        if (range != null && node.inQuote()) style(range, MarkdownSpanKind.Quote)
        inlineChildren(node)
    }

    private fun quotePrefixes(node: BlockQuote) {
        val range = span(node) ?: return
        var lineStart = range.start
        while (lineStart <= range.end && lineStart < text.length) {
            val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
            val boundedEnd = minOf(lineEnd, range.end)
            val prefixEnd = quotePrefixEnd(lineStart, boundedEnd)
            if (prefixEnd > lineStart) {
                val prefix = text.substring(lineStart, prefixEnd)
                val depth = prefix.count { it == '>' }
                val leading = prefix.takeWhile { it == ' ' }
                val markerRange = TextRange(lineStart, prefixEnd)
                if (hideMarkers && !isActive(markerRange)) {
                    replace(markerRange, leading + "▎".repeat(depth.coerceIn(1, 3)) + " ")
                } else {
                    dim(markerRange)
                }
            }
            if (lineEnd >= range.end || lineEnd >= text.length) break
            lineStart = lineEnd + 1
        }
    }

    /** `> ` / `> > ` 前缀；允许 CommonMark 的至多 3 个前导空格，`>` 后只吃一个分隔空格。 */
    private fun quotePrefixEnd(lineStart: Int, lineEnd: Int): Int {
        var index = lineStart
        var leading = 0
        while (index < lineEnd && text[index] == ' ' && leading < 3) {
            index++
            leading++
        }
        if (index >= lineEnd || text[index] != '>') return lineStart
        while (index < lineEnd && text[index] == '>') {
            index++
            if (index < lineEnd && text[index] == ' ') index++
        }
        return index
    }

    private fun fencedCode(node: FencedCodeBlock) {
        val range = span(node) ?: return
        val spans = node.sourceSpans
        if (spans.size < 2) {
            style(range, MarkdownSpanKind.CodeBlock)
            return
        }
        val first = spans.first()
        val last = spans.last()
        val openingEnd = first.inputIndex + first.length
        val lastText = text.substring(last.inputIndex, (last.inputIndex + last.length).coerceAtMost(text.length)).trimStart()
        val closed = lastText.startsWith("```") || lastText.startsWith("~~~")
        val contentStart = (openingEnd + 1).coerceAtMost(text.length)
        val contentEnd = if (closed) (last.inputIndex - 1).coerceAtLeast(contentStart) else range.end
        if (contentEnd > contentStart) style(TextRange(contentStart, contentEnd), MarkdownSpanKind.CodeBlock)
        dim(TextRange(first.inputIndex, openingEnd))
        if (closed) dim(TextRange(last.inputIndex, last.inputIndex + last.length))
    }

    private fun inlineChildren(parent: Node) {
        parent.children().forEach { inline(it) }
    }

    private fun inline(node: Node) {
        when (node) {
            is Text, is SoftLineBreak, is HardLineBreak, is HtmlInline, is TaskListItemMarker -> Unit
            is Emphasis -> wrap(node, MarkdownSpanKind.Italic)
            is StrongEmphasis -> wrap(node, MarkdownSpanKind.Bold)
            is Strikethrough -> wrap(node, MarkdownSpanKind.Strikethrough)
            is Code -> inlineCode(node)
            is Link, is Image -> inlineLink(node)
            else -> inlineChildren(node)
        }
    }

    private fun wrap(node: Node, kind: MarkdownSpanKind) {
        val first = node.firstChild ?: return
        val last = node.lastChild ?: return
        val range = span(node) ?: return
        val contentStart = first.sourceStart()
        val contentEnd = last.sourceEnd()
        if (contentStart < 0 || contentEnd <= contentStart) return
        if (range.start < contentStart) marker(TextRange(range.start, contentStart))
        if (contentEnd < range.end) marker(TextRange(contentEnd, range.end))
        style(TextRange(contentStart, contentEnd), kind)
        inlineChildren(node)
    }

    private fun inlineCode(node: Code) {
        val range = span(node) ?: return
        val source = text.substring(range.start, range.end)
        val ticks = source.takeWhile { it == '`' }.length
        if (ticks <= 0 || range.end - range.start <= ticks * 2) {
            style(range, MarkdownSpanKind.InlineCode)
            return
        }
        marker(TextRange(range.start, range.start + ticks))
        marker(TextRange(range.end - ticks, range.end))
        style(TextRange(range.start + ticks, range.end - ticks), MarkdownSpanKind.InlineCode)
    }

    private fun inlineLink(node: Node) {
        val range = span(node) ?: return
        val first = node.firstChild
        val last = node.lastChild
        if (first == null || last == null) {
            style(range, MarkdownSpanKind.Link)
            return
        }
        val contentStart = first.sourceStart()
        val contentEnd = last.sourceEnd()
        if (contentStart < 0 || contentEnd <= contentStart) return
        if (range.start < contentStart) marker(TextRange(range.start, contentStart))
        if (contentEnd < range.end) marker(TextRange(contentEnd, range.end))
        style(TextRange(contentStart, contentEnd), MarkdownSpanKind.Link)
        inlineChildren(node)
    }

    // ---------- 基础操作 ----------

    private fun marker(range: TextRange) {
        if (!hideMarkers || isActive(range)) {
            dim(range)
        } else {
            replace(range, "")
        }
    }

    private fun dim(range: TextRange) {
        if (range.start in 0..text.length && range.end in range.start..text.length && range.start < range.end) {
            styles += MarkdownStyle(range, MarkdownSpanKind.Marker)
        }
    }

    private fun style(range: TextRange, kind: MarkdownSpanKind) {
        if (range.start in 0..text.length && range.end in range.start..text.length && range.start < range.end) {
            styles += MarkdownStyle(range, kind)
        }
    }

    private fun replace(range: TextRange, replacement: String) {
        if (range.start < 0 || range.end > text.length || range.start >= range.end) return
        if (replacements.any { rangesOverlap(it.range, range) }) return
        replacements += MarkdownReplace(range, replacement)
    }

    private fun isActive(range: TextRange): Boolean {
        if (range.start >= text.length) return false
        val first = lineOf(range.start)
        val last = lineOf((range.end - 1).coerceAtLeast(range.start))
        return (first..last).any { it in activeLines }
    }

    private fun lineOf(offset: Int): Int {
        val index = Arrays.binarySearch(lineStarts, offset)
        return if (index >= 0) index else -index - 2
    }

    private fun span(node: Node): TextRange? {
        val start = node.sourceStart()
        val end = node.sourceEnd()
        return if (start in 0..text.length && end in start..text.length && start < end) TextRange(start, end) else null
    }

    private fun Node.inQuote(): Boolean = generateSequence(parent) { it.parent }.any { it is BlockQuote }

    private fun headingKind(level: Int): MarkdownSpanKind = when (level) {
        1 -> MarkdownSpanKind.Heading1
        2 -> MarkdownSpanKind.Heading2
        3 -> MarkdownSpanKind.Heading3
        4 -> MarkdownSpanKind.Heading4
        5 -> MarkdownSpanKind.Heading5
        else -> MarkdownSpanKind.Heading6
    }

    private companion object {
        /** 扫描任务前缀 `[ ]` / `[x]` 及后续空白的最大窗口。 */
        const val TaskPrefixScanLimit = 8

        val TaskTextPrefix = Regex("""^\[[ xX]]\s{0,3}""")

        fun rangesOverlap(a: TextRange, b: TextRange): Boolean = maxOf(a.start, b.start) < minOf(a.end, b.end)
    }
}
