package hunoia.luno.notes.markdown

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

/** 一屏卡片要的三段文本（标题 / 预览 / 单行摘要）：同一次纯文本解析派生，不再各解析一遍。 */
internal data class NoteCardText(
    val title: String,
    val preview: String,
    val summary: String,
)

/**
 * 列表 / 归档卡片的文本：标题（显式标题，空则退正文首个非空行）+ 预览 + 单行摘要。
 *
 * 一屏十几张卡共用 [MarkdownParser.parseCached] 的 LRU；调用方还应 `remember(note.body)`，
 * 避免每次重组重算。
 */
internal fun Note.cardText(): NoteCardText {
    val plain = markdownPlainText(body.take(PreviewSourceChars))
    val lines = plain.lines()
    val explicitTitle = title.trim()
    val firstLine = lines.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    val titleText = explicitTitle.ifEmpty { firstLine.capCodePoints(FallbackTitleMaxChars) }
    val bodyLines = if (explicitTitle.isEmpty()) {
        // 标题占用了首个非空行，预览 / 摘要跳过它，避免卡片重复。
        val first = lines.indexOfFirst { it.isNotBlank() }
        if (first < 0) emptyList() else lines.drop(first + 1)
    } else {
        lines
    }
    val preview = bodyLines.joinToString("\n").trim().capCodePoints(PreviewMaxChars)
    val summary = bodyLines
        .asSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && it != titleText }
        .orEmpty()
        .capCodePoints(SummaryMaxChars)
    return NoteCardText(title = titleText, preview = preview, summary = summary)
}

/** 卡片标题：显式标题原样（标题字段不是 Markdown）；为空时退到正文首个非空行。 */
internal fun Note.listTitle(): String = cardText().title

/** 归档页单行摘要：正文里第一个非空行（标题占用的那行除外），单行截断。 */
internal fun Note.listSummary(): String = cardText().summary

/**
 * 瀑布流卡片预览：保留换行，按上限截断。
 *
 * 标题为空时，[listTitle] 会拿正文首个非空行当标题；预览里跳过同一行，避免卡片重复。
 */
internal fun Note.listPreview(): String = cardText().preview

/** 搜索结果上下文：命中词前后各取多少纯文本字符。 */
private const val SearchSnippetContext = 24
private const val SearchSnippetMaxChars = 120

/**
 * 搜索结果摘要：取命中词前后一小段纯文本（单行化）。
 *
 * 标题命中、或命中在预览窗口（正文前 4000 字）之外时退到 [cardText] 的单行摘要，
 * 保证每条结果都有可读副标题。
 */
internal fun Note.searchSnippet(query: String): String {
    val keyword = query.trim()
    if (keyword.isEmpty()) return cardText().summary
    val plain = markdownPlainText(body.take(PreviewSourceChars))
    val index = plain.indexOf(keyword, ignoreCase = true)
    if (index < 0) return cardText().summary
    val start = (index - SearchSnippetContext).coerceAtLeast(0)
    val end = (index + keyword.length + SearchSnippetContext).coerceAtMost(plain.length)
    val window = plain.substring(start, end)
        .replace('\n', ' ')
        .replace(Regex("\\s{2,}"), " ")
        .trim()
    return window.capCodePoints(SearchSnippetMaxChars)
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
