package hunoia.luno.notes.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.component.LunoCheckbox
import hunoia.luno.ui.component.LunoDivider
import hunoia.luno.ui.component.row.LunoGroupItem
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.MediumShape
import hunoia.luno.ui.theme.subtleSurfaceColor
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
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
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.ThematicBreak
import org.commonmark.ext.gfm.tables.TableCell.Alignment as TableAlignment
import org.commonmark.node.Text as MarkdownText

/** 列表缩进 / 引用竖线等 Markdown 版式常量：只在本文件内使用（自绘区具名常量）。 */
private val MarkdownListIndent = 16.dp
private val MarkdownQuoteBarWidth = 3.dp
private val MarkdownTableCellMinPadding = 6.dp

/**
 * 阅读模式：把 commonmark AST 逐块塞进页面列表。
 *
 * 每块独立成 item，十万字笔记也只组合视口附近的块；嵌套结构（引用 / 列表）在块内当场渲染。
 */
internal fun LazyListScope.markdownReadingItems(
    document: Document,
    onOpenUrl: (String) -> Unit,
    onToggleTask: ((paragraphStart: Int) -> Unit)? = null,
) {
    val blocks = document.children().toList()
    itemsIndexed(blocks, key = { index, _ -> index }) { _, node ->
        MarkdownBlock(node, onOpenUrl, onToggleTask)
    }
}

@Composable
private fun MarkdownBlock(
    node: Node,
    onOpenUrl: (String) -> Unit,
    onToggleTask: ((paragraphStart: Int) -> Unit)? = null,
) {
    when (node) {
        is Heading -> MarkdownHeading(node, onOpenUrl)

        is Paragraph -> MarkdownParagraph(node, onOpenUrl)

        is BulletList -> MarkdownList(node, ordered = false, onOpenUrl = onOpenUrl, onToggleTask = onToggleTask)

        is OrderedList -> MarkdownList(node, ordered = true, onOpenUrl = onOpenUrl, onToggleTask = onToggleTask)

        is BlockQuote -> MarkdownQuote(node, onOpenUrl, onToggleTask)

        is FencedCodeBlock -> MarkdownCodeBlock(node.literal.orEmpty(), node.info.orEmpty())

        is IndentedCodeBlock -> MarkdownCodeBlock(node.literal.orEmpty(), "")

        is TableBlock -> MarkdownTable(node, onOpenUrl)

        is ThematicBreak -> LunoDivider(modifier = Modifier.padding(vertical = CardInnerSpacing))

        // HTML 不执行也不原样铺进阅读页：笔记是个人文档，不是网页容器。
        else -> node.children().forEach { child -> MarkdownBlock(child, onOpenUrl, onToggleTask) }
    }
}

@Composable
private fun MarkdownHeading(node: Heading, onOpenUrl: (String) -> Unit) {
    val typography = MaterialTheme.typography
    val style = when (node.level) {
        1 -> typography.headlineSmall
        2 -> typography.titleLarge
        3 -> typography.titleMedium
        4, 5 -> typography.bodyLarge
        else -> typography.bodyMedium
    }
    Text(
        text = buildInline(node, onOpenUrl),
        style = style.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = CardInnerSpacing),
    )
}

@Composable
private fun MarkdownParagraph(node: Paragraph, onOpenUrl: (String) -> Unit) {
    SelectionContainer {
        Text(
            text = buildInline(node, onOpenUrl),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MarkdownList(
    node: Node,
    ordered: Boolean,
    onOpenUrl: (String) -> Unit,
    onToggleTask: ((paragraphStart: Int) -> Unit)? = null,
) {
    val start = (node as? OrderedList)?.markerStartNumber ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
        node.children().forEachIndexed { index, item ->
            if (item !is ListItem) return@forEachIndexed
            val taskMarker = item.firstChild as? TaskListItemMarker
            // 任务项的段落源起点落在 `[` 上：点框时据此回写源码（见 toggleTaskMarker）。
            val taskParagraphStart = if (taskMarker != null) {
                item.children().filterIsInstance<Paragraph>().firstOrNull()?.sourceStart() ?: -1
            } else {
                -1
            }
            Row(verticalAlignment = Alignment.Top) {
                if (taskMarker != null) {
                    LunoCheckbox(
                        checked = taskMarker.isChecked,
                        onCheckedChange = if (taskParagraphStart >= 0 && onToggleTask != null) {
                            { onToggleTask(taskParagraphStart) }
                        } else {
                            null
                        },
                    )
                } else {
                    MarkdownListMarker(
                        text = if (ordered) "${start + index}." else "•",
                        modifier = Modifier.padding(end = CardInnerSpacing),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                    item.children().forEach { child ->
                        if (child is TaskListItemMarker) return@forEach
                        if (child is BulletList || child is OrderedList) {
                            Column(modifier = Modifier.padding(start = MarkdownListIndent)) {
                                MarkdownBlock(child, onOpenUrl, onToggleTask)
                            }
                        } else {
                            MarkdownBlock(child, onOpenUrl, onToggleTask)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownListMarker(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun MarkdownQuote(
    node: BlockQuote,
    onOpenUrl: (String) -> Unit,
    onToggleTask: ((paragraphStart: Int) -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(MarkdownQuoteBarWidth)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(Modifier.width(CardInnerSpacing))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            node.children().forEach { child -> MarkdownBlock(child, onOpenUrl, onToggleTask) }
        }
    }
}

@Composable
private fun MarkdownCodeBlock(code: String, info: String) {
    val language = info.substringBefore(' ').trim()
    val scroll = rememberScrollState()
    LunoGroupItem(shape = MediumShape) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardInnerSpacing, vertical = CardInnerSpacing),
        ) {
            if (language.isNotEmpty()) {
                Text(
                    text = language,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = CardInnerSpacing),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scroll),
            ) {
                Text(
                    text = code.trimEnd('\n'),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(node: TableBlock, onOpenUrl: (String) -> Unit) {
    val rows = buildList {
        node.children().forEach { section ->
            section.children().forEach { row -> if (row is TableRow) add(row) }
        }
    }
    if (rows.isEmpty()) return
    val headerRows = rows.filter { row ->
        row.children().filterIsInstance<TableCell>().any { it.isHeader }
    }.toSet()
    LunoGroupItem(shape = MediumShape) {
        Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { index, row ->
                if (index > 0) LunoDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (row in headerRows) {
                                Modifier.background(subtleSurfaceColor())
                            } else {
                                Modifier
                            },
                        )
                        .padding(vertical = MarkdownTableCellMinPadding),
                ) {
                    row.children().filterIsInstance<TableCell>().forEach { cell ->
                        Text(
                            text = buildInline(cell, onOpenUrl),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = cell.alignment.toTextAlign(),
                            fontWeight = if (cell.isHeader) FontWeight.Bold else null,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = CardInnerSpacing),
                        )
                    }
                }
            }
        }
    }
}

private fun TableAlignment?.toTextAlign(): TextAlign = when (this) {
    TableAlignment.CENTER -> TextAlign.Center
    TableAlignment.RIGHT -> TextAlign.End
    else -> TextAlign.Start
}

/**
 * 行内构建：一次递归生成 AnnotatedString。
 *
 * 链接用 [LinkAnnotation.Clickable]：点击回到调用方（页面层走 `:core:bridge` 的 `launchUrl`），
 * 不让 Compose 的默认 UriHandler 绕过平台单口。
 */
@Composable
private fun buildInline(parent: Node, onOpenUrl: (String) -> Unit): AnnotatedString {
    val scheme = MaterialTheme.colorScheme
    val codeBackground = subtleSurfaceColor()
    val linkStyles = TextLinkStyles(style = SpanStyle(color = scheme.primary, textDecoration = TextDecoration.Underline))
    val builder = AnnotatedString.Builder()
    fun append(node: Node) {
        when (node) {
            is MarkdownText -> builder.append(node.literal)

            is SoftLineBreak, is HardLineBreak -> builder.append('\n')

            is Code -> builder.withStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground),
            ) { append(node.literal) }

            is Emphasis -> builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                node.children().forEach { append(it) }
            }

            is StrongEmphasis -> builder.withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                node.children().forEach { append(it) }
            }

            is Strikethrough -> builder.withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                node.children().forEach { append(it) }
            }

            is Link -> appendLink(node.destination, node, builder, linkStyles, onOpenUrl) { child -> append(child) }

            is Image -> {
                builder.append(
                    node.children().firstOrNull()?.let { child ->
                        if (child is MarkdownText) child.literal else node.destination
                    }.orEmpty().ifBlank { node.destination },
                )
            }

            is TaskListItemMarker, is HtmlInline -> Unit

            else -> node.children().forEach { append(it) }
        }
    }
    parent.children().forEach { append(it) }
    return builder.toAnnotatedString()
}

private fun appendLink(
    destination: String,
    node: Node,
    builder: AnnotatedString.Builder,
    styles: TextLinkStyles,
    onOpenUrl: (String) -> Unit,
    content: (Node) -> Unit,
) {
    val start = builder.length
    node.children().forEach(content)
    val end = builder.length
    if (end <= start || destination.isBlank()) return
    builder.addLink(
        LinkAnnotation.Clickable(
            tag = destination,
            styles = styles,
            linkInteractionListener = object : LinkInteractionListener {
                override fun onClick(link: LinkAnnotation) {
                    onOpenUrl(destination)
                }
            },
        ),
        start,
        end,
    )
}
