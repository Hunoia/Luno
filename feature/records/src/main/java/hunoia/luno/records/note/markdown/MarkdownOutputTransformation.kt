package hunoia.luno.records.note.markdown

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import hunoia.luno.ui.theme.subtleSurfaceColor

/**
 * 实时预览 / 源码模式的 SpanStyle 映射：所有尺寸、颜色、字重只从这里取主题 token，
 * 不把 Markdown 渲染写成一套平行主题。
 */
internal class MarkdownPreviewPalette(
    private val scheme: ColorScheme,
    private val typography: Typography,
    private val inlineCodeBackground: Color,
) {
    fun span(kind: MarkdownSpanKind): SpanStyle = when (kind) {
        // 正文输入框的 lineHeight 取 titleLarge（28sp），H1 22sp 不会在多行时挤在一起；
        // 更激进的字号（headlineSmall）会超过固定行高、压到下一行。
        MarkdownSpanKind.Heading1 -> heading(typography.titleLarge)

        MarkdownSpanKind.Heading2 -> heading(typography.titleMedium)

        MarkdownSpanKind.Heading3 -> heading(typography.bodyLarge)

        MarkdownSpanKind.Heading4 -> heading(typography.bodyLarge)

        MarkdownSpanKind.Heading5 -> heading(typography.bodyLarge)

        MarkdownSpanKind.Heading6 -> heading(typography.bodyLarge)

        MarkdownSpanKind.Bold -> SpanStyle(fontWeight = FontWeight.Bold)

        MarkdownSpanKind.Italic -> SpanStyle(fontStyle = FontStyle.Italic)

        MarkdownSpanKind.Strikethrough -> SpanStyle(textDecoration = TextDecoration.LineThrough)

        MarkdownSpanKind.InlineCode -> SpanStyle(
            fontFamily = FontFamily.Monospace,
            background = inlineCodeBackground,
        )

        MarkdownSpanKind.Link -> SpanStyle(
            color = scheme.primary,
            textDecoration = TextDecoration.Underline,
        )

        MarkdownSpanKind.Quote -> SpanStyle(color = scheme.onSurfaceVariant)

        MarkdownSpanKind.CodeBlock -> SpanStyle(
            fontFamily = FontFamily.Monospace,
            background = inlineCodeBackground,
        )

        // 语法标记：淡显但不改变字号，避免当前行切换时行高跳动。
        MarkdownSpanKind.Marker -> SpanStyle(color = scheme.onSurfaceVariant.copy(alpha = MarkerAlpha))
    }

    private fun heading(base: androidx.compose.ui.text.TextStyle): SpanStyle = SpanStyle(
        color = scheme.onSurface,
        fontSize = base.fontSize,
        fontWeight = FontWeight.Bold,
        letterSpacing = base.letterSpacing,
    )

    private companion object {
        const val MarkerAlpha = 0.55f
    }
}

@Composable
internal fun rememberMarkdownPreviewPalette(): MarkdownPreviewPalette {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val background = subtleSurfaceColor()
    return remember(scheme, typography, background) {
        MarkdownPreviewPalette(scheme, typography, background)
    }
}

/**
 * 把 [MarkdownPreviewPlanner] 的纯区间计划落到 `TextFieldBuffer`。
 *
 * 只做显示层改写：`TextFieldState.text` 仍是 Markdown 源码，选区 / 撤销 / 复制 / 保存都不受影响。
 */
internal class MarkdownOutputTransformation(
    private val palette: MarkdownPreviewPalette,
    private val hideMarkers: Boolean,
) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val source = asCharSequence().toString()
        if (source.isEmpty()) return
        val plan = MarkdownPreviewPlanner.plan(source, selection, hideMarkers)
        // 先删标记（按原坐标从后往前），再按映射后的显示坐标加样式。
        plan.replacements
            .sortedByDescending { it.range.start }
            .forEach { replace(it.range.start, it.range.end, it.text) }
        plan.styles.forEach { style ->
            val start = plan.displayOffset(style.range.start)
            val end = plan.displayOffset(style.range.end)
            if (start < end) addStyle(palette.span(style.kind), start, end)
        }
    }
}

/** 源码模式的语法着色：标记不隐藏，只按 token 上色。 */
internal fun sourceHighlightTransformation(palette: MarkdownPreviewPalette): OutputTransformation = MarkdownOutputTransformation(palette, hideMarkers = false)

/** 实时预览：非当前行的标记隐藏，当前行保留并淡显。 */
internal fun livePreviewTransformation(palette: MarkdownPreviewPalette): OutputTransformation = MarkdownOutputTransformation(palette, hideMarkers = true)
