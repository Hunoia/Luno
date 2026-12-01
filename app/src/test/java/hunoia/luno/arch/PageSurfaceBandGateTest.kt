package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面底单源门禁（ui-guidelines §2.5「页面背景」）。
 *
 * 页面底色只能由 `LunoPage` / `PageBackground` 铺（sheet 是滑上来的全屏内容面，算独立 page，
 * 本就用页色作底，是唯一豁免）。内容代码若用 `Modifier.background(pageSurfaceColor…)` 画一条
 * 页色带 / 吸顶遮罩，纯色页底下看不出来，一旦用户设了调色板 / 渐变 / 图片页面背景，这条带不
 * 跟随背景、露出一层突兀的色块（实测：趋势详情「记录」吸顶头、待办分区头）。
 *
 * 需要吸顶遮罩时用裸 `stickyHeader { LunoSectionTitle(...) }`（与全站节头一致），或走与
 * `PageBackground` 协调的处理，不要再写死页色。
 */
class PageSurfaceBandGateTest {

    /** 合法宿主：sheet 是独立全屏内容面（= 一个 page），用页色作底不算“内容色带”。 */
    private val allowedHosts = setOf(
        "ui/design/src/main/java/hunoia/luno/ui/component/sheet/LunoSheet.kt",
    )

    /** `.background(pageSurfaceColor…)` 或 `.background(color = pageSurfaceColor…)`，跨行也算。 */
    private val pattern = Regex("""\.background\(\s*(?:color\s*=\s*)?pageSurfaceColor""")

    @Test
    fun `content does not paint page surface color as a background band`() {
        val problems = productionFiles
            .filter { it.repoPath() !in allowedHosts }
            .flatMap { file ->
                val text = file.codeText()
                pattern.findAll(text).map { match ->
                    val line = text.substring(0, match.range.first).count { ch -> ch == '\n' } + 1
                    "${file.repoPath()}:$line 用 pageSurfaceColor() 当背景色带；它不跟随页面背景，" +
                        "改用裸 LunoSectionTitle 或与 PageBackground 协调的处理"
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
