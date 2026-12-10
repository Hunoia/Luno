package hunoia.luno.records.note.markdown

import hunoia.luno.config.model.records.Note
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableBody
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TableRow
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

/** 列表摘要只解析正文前缀，不为一屏卡片解析整篇十万字笔记。 */
private const val PreviewSourceChars = 4_000
private const val SummaryMaxChars = 80
private const val PreviewMaxChars = 240
private const val FallbackTitleMaxChars = 200

/**
 * 列表 / 归档 / 卡片用的 Markdown 纯文本：去掉语法标记、代码围栏、表格管线，只留可读文字。
 *
 * 与阅读渲染共用 [MarkdownParser]：同一份源码在列表和阅读页不会出现两套「什么算正文」的口径。
 */
internal fun markdownPlainText(source: String): String = plainTextOf(MarkdownParser.parseCached(source))

private fun plainTextOf(node: Node): String = buildString { appendPlain(node, this) }.normalizePlain()

/** 卡片标题：显式标题原样（标题字段不是 Markdown）；为空时退到正文首个非空行。 */
internal fun Note.listTitle(): String {
    title.trim().takeIf { it.isNotEmpty() }?.let { return it }
    return markdownPlainText(body.take(PreviewSourceChars))
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        .orEmpty()
        .capCodePoints(FallbackTitleMaxChars)
}

/** 归档页单行摘要：正文里第一个非空行（标题占用的那行除外），单行截断。 */
internal fun Note.listSummary(): String {
    val titleLine = listTitle()
    return markdownPlainText(body.take(PreviewSourceChars))
        .lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && it != titleLine }
        .orEmpty()
        .capCodePoints(SummaryMaxChars)
}

/**
 * 瀑布流卡片预览：保留换行，按上限截断。
 *
 * 标题为空时，[listTitle] 会拿正文首个非空行当标题；预览里跳过同一行，避免卡片重复。
 */
internal fun Note.listPreview(): String {
    val plain = markdownPlainText(body.take(PreviewSourceChars))
    val source = if (title.isBlank()) {
        val lines = plain.lines()
        val first = lines.indexOfFirst { it.isNotBlank() }
        if (first < 0) "" else lines.drop(first + 1).joinToString("\n")
    } else {
        plain
    }
    return source.trim().capCodePoints(PreviewMaxChars)
}

private fun appendPlain(node: Node, out: StringBuilder) {
    when (node) {
        is Document -> {
            node.children().forEach { child ->
                if (out.isNotEmpty()) out.append('\n')
                appendPlain(child, out)
            }
        }

        is Paragraph, is Heading -> {
            node.children().forEach { appendPlain(it, out) }
            out.append('\n')
        }

        // 容器不额外补行：段落 / 列表项自己带终止换行，嵌套列表才不会空一行。
        is BlockQuote, is BulletList, is OrderedList, is ListItem -> {
            node.children().forEach { appendPlain(it, out) }
        }

        is FencedCodeBlock -> {
            node.literal?.let { out.append(it) }
            out.append('\n')
        }

        is IndentedCodeBlock -> {
            node.literal?.let { out.append(it) }
            out.append('\n')
        }

        is ThematicBreak -> out.append('\n')

        is TableBlock -> {
            appendTable(node, out)
            out.append('\n')
        }

        is Text -> out.append(node.literal)

        is Code -> out.append(node.literal)

        is SoftLineBreak, is HardLineBreak -> out.append('\n')

        is Emphasis, is StrongEmphasis, is org.commonmark.ext.gfm.strikethrough.Strikethrough,
        is Link, is Image,
        -> node.children().forEach { appendPlain(it, out) }

        // 任务项标记是渲染控件，不是正文。
        is TaskListItemMarker -> Unit

        // 裸 HTML 不进纯文本：列表里出现 <div> 这类标签只会更难读。
        is HtmlBlock, is HtmlInline, is LinkReferenceDefinition -> Unit

        else -> node.children().forEach { appendPlain(it, out) }
    }
}

private fun appendTable(node: TableBlock, out: StringBuilder) {
    node.children().forEach { section ->
        when (section) {
            is TableHead -> appendTableRows(section, out)
            is TableBody -> appendTableRows(section, out)
            else -> Unit
        }
    }
}

private fun appendTableRows(section: Node, out: StringBuilder) {
    section.children().forEach { row ->
        if (row !is TableRow) return@forEach
        val cells = row.children()
            .filterIsInstance<TableCell>()
            .map { cell -> plainTextOf(cell).replace('\n', ' ').trim() }
            .joinToString(" | ")
        if (cells.isNotBlank()) out.append(cells).append('\n')
    }
}

private fun String.normalizePlain(): String = trim().replace(Regex("\n{3,}"), "\n\n")

/**
 * 按 code point 截断：与存储上限同口径，emoji 不会被切成半个字符。
 *
 * `:core:domain` 的 `normalized()` 有同样的内部实现；那是存储不变量，这里只服务展示，
 * 不为了一个私有函数在两个模块之间新建公共 API。
 */
private fun String.capCodePoints(max: Int): String {
    if (max <= 0) return ""
    if (codePointCount(0, length) <= max) return this
    return substring(0, offsetByCodePoints(0, max))
}
