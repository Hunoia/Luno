package hunoia.luno.records.note.markdown

import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.Document
import org.commonmark.node.Node
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

/**
 * 笔记正文的 Markdown 解析入口（`:feature:records` 内唯一解析器）。
 *
 * - 打开 source spans：实时预览要靠 `SourceSpan.getInputIndex()` 定位 / 隐藏语法标记；
 * - 只开用得到的 GFM 扩展（表格 / 删除线 / 任务列表 / 裸链接），不做 HTML 渲染；
 * - [parseCached] 是单条文本缓存：实时预览每帧都会调用，阅读模式与列表摘要共用同一次解析。
 *
 * 解析器本身无状态、线程安全；缓存读写同步，允许主线程（预览变换）与 Default 线程（阅读页）共用。
 */
internal object MarkdownParser {

    private val parser: Parser = Parser
        .builder()
        .extensions(
            listOf(
                TablesExtension.create(),
                StrikethroughExtension.create(),
                TaskListItemsExtension.create(),
                AutolinkExtension.create(),
            ),
        )
        .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
        .build()

    private var cachedText: String? = null
    private var cachedDocument: Document? = null

    fun parse(text: String): Document = parser.parse(text) as Document

    /** 单条缓存：正文没变时不重复解析；返回的 AST 只读，多个调用方共用安全。 */
    @Synchronized
    fun parseCached(text: String): Document {
        val cached = cachedDocument
        if (cached != null && cachedText == text) return cached
        return parse(text).also {
            cachedText = text
            cachedDocument = it
        }
    }
}

/** 按源顺序遍历直接子节点。 */
internal fun Node.children(): Sequence<Node> = generateSequence(firstChild) { it.next }

/** 节点在原文中的起始下标；没有 source span 时为 -1（未开启 / 自定义节点）。 */
internal fun Node.sourceStart(): Int = sourceSpans.firstOrNull()?.inputIndex ?: -1

/** 节点在原文中的结束下标（不含）；没有 source span 时为 -1。 */
internal fun Node.sourceEnd(): Int = sourceSpans.lastOrNull()?.let { it.inputIndex + it.length } ?: -1
