package hunoia.luno.notes.markdown

/**
 * 阅读模式点任务框：把源码里对应任务项的 `[ ]` / `[x]` 翻转。
 *
 * 定位只依赖 commonmark 的源区间：任务项的段落 `sourceStart()` 正好落在 `[` 上
 * （列表符号不属于段落主体），所以只需检查该位置的三字符标记。
 *
 * @param source 完整正文（Markdown 源码）
 * @param paragraphStart 任务项段落的源起点
 * @return 翻转后的正文；不是任务项 / 下标越界时返回 null（调用方保持原文）
 */
internal fun toggleTaskMarker(source: String, paragraphStart: Int): String? {
    if (paragraphStart + 2 >= source.length) return null
    if (source[paragraphStart] != '[' || source[paragraphStart + 2] != ']') return null
    val replacement = when (source[paragraphStart + 1]) {
        ' ' -> 'x'
        'x', 'X' -> ' '
        else -> return null
    }
    return source.replaceRange(paragraphStart + 1, paragraphStart + 2, replacement.toString())
}
