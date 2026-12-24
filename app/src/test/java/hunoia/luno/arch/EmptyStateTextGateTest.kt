package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态 / 说明文案不得在卡片或列表里用裸 `Text` 单独画成一行（全项目扫描）。
 *
 * 规则（ui-guidelines §7「空 / 加载 / 错误态有统一表达」、§2.3.1「不重复计数与状态」）：
 * `*_empty` 这类空态串必须经共享 `EmptyState`（图形 + 说明 + 去向），或放进 `row` 的
 * `title` / `subtitle` 槽；不得用 `Text(... = stringResource(..._empty))` 直接成行——
 * 反例就是随记卡正文「还没有随记，点右侧加号写一条」与副标题「还没有今天的随记」重复。
 *
 * 扫描全部 `src/main`；白名单只放**放不下 EmptyState 大卡**的紧凑 / 浮层 / 内联场景，逐条写原因。
 */
class EmptyStateTextGateTest {

    /**
     * 紧凑 / 内联表面：桌面部件小格子、悬浮卡、OCR 结果区。这里塞一个 `EmptyState`
     * （带大图标 + 上下留白的整卡）会撑爆布局，只能用单行内联占位。
     *
     * 新增例外必须在此登记并写明为什么放不下 `EmptyState`——不得用来洗白卡片里本该
     * 进 `EmptyState` / `row` 的说明文字。
     */
    private val compactSurfaceAllowlist = setOf(
        // 桌面部件单元格：1~2 行格子，尺寸受限，放不下 EmptyState 卡片。
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalCurrentActivityWidget.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalPowerStatsWidget.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalRecentsWidget.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalSysMonitorWidget.kt",
        "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/internal/InternalTodoWidgets.kt",
        // OCR / 无障碍结果区：结果块内的内联占位，随结果流滚动，不用整卡空态。
        "app/src/main/java/hunoia/luno/ui/ocr/OcrResultActivity.kt",
        // 悬浮卡：单行小窗，放不下 EmptyState 卡片。
        "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/ActivityFloatCard.kt",
    )

    @Test
    fun `空态文案不得用裸 Text 成行`() {
        // `(?<![\w])` 避免误伤 `EmptyStateText(` / `BasicTextField(`；词尾 `\b` 放过
        // `ledger_empty_search`（按钮动作文案）这类以 `_empty_` 开头的其它词。
        val bareEmptyText = Regex(
            """(?<![\w])Text\s*\(\s*(?:text\s*=\s*)?stringResource\(\s*(?:hunoia\.luno\.[\w.]+\.)?R\.string\.\w*_empty\b""",
        )
        val offenders = productionFiles
            .filter { it.repoPath() !in compactSurfaceAllowlist }
            .mapNotNull { file ->
                val code = file.codeText()
                val match = bareEmptyText.find(code) ?: return@mapNotNull null
                val line = code.take(match.range.first).count { it == '\n' } + 1
                "${file.repoPath()}:$line"
            }
        assertTrue(
            "有空态串被裸 `Text` 画成独立文本行（应改走 EmptyState 或行的 title/subtitle；" +
                "确属紧凑部件 / 浮层 / 内联请登记到 compactSurfaceAllowlist 并写原因）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
