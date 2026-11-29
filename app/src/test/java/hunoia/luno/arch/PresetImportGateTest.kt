package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 常用预设单口门禁：分发规则页 / 搜索引擎页的「导入常用规则 / 引擎」候选只能来自
 * seed 单一事实源，页面不得再抄一份预设表（否则与 seed 漂移，导入回来的和首装不一样）。
 *
 * - 分发规则页候选 = `RecognitionDefaults.seedRules + LinkPresets.seedable(...)`，
 *   判重走 `missingSeedRules`（与首装 seed 同口径）。
 * - 搜索引擎页候选 = `DefaultSearchEngines`。
 * - 两页都不得在源码里字面量构造 `RecognitionRule(` / `SearchEngine(`——那是第二份预设表。
 */
class PresetImportGateTest {

    private val recognitionScreen =
        "feature/link/src/main/java/hunoia/luno/recognition/RecognitionSettingsScreen.kt"

    private val searchScreen =
        "feature/quickaccess/src/main/java/hunoia/luno/quickaccess/settings/SearchEngineSettingsScreen.kt"

    @Test
    fun `settings screens do not build their own preset tables`() {
        val offenders = productionFiles
            .filter { it.repoPath() in setOf(recognitionScreen, searchScreen) }
            .flatMap { file ->
                // 构造点扫描：页面里出现 `RecognitionRule(` / `SearchEngine(` 就是抄了一份预设表。
                // （拷贝 / 编辑已有实例走 `.copy(`，不受影响。）
                val text = file.codeText()
                listOf("RecognitionRule", "SearchEngine").flatMap { type ->
                    Regex("""(?<![.\w])$type\(""").findAll(text).map { type }
                }.map { type -> "${file.repoPath()} 字面量构造了 $type，预设候选只能来自 seed 事实源" }
            }
        assertTrue(
            "常用预设只能来自 seed 单一事实源（architecture §14.1）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `preset import entries still reference the seed sources`() {
        // 反向兜底：门禁不能因为两页删掉入口而静默通过。
        val missing = listOf(
            recognitionScreen to listOf("missingSeedRules", "LinkPresets.seedable"),
            searchScreen to listOf("DefaultSearchEngines"),
        ).flatMap { (path, needles) ->
            val text = productionFiles.firstOrNull { it.repoPath() == path }?.codeText().orEmpty()
            needles.filterNot { it in text }.map { "$path 缺少 seed 引用 $it，导入常用预设的候选不再来自单一事实源" }
        }
        assertTrue(missing.joinToString("\n"), missing.isEmpty())
    }
}
