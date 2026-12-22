package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 界面文案长度门禁（ui-guidelines §2.3.1「越短越好」「中英等义不等长」）。
 *
 * 预算（按字符数，含标点，去 XML 标签后计）：
 * - 设置项说明（`*_hint` / `*_desc` / `*_description` / `*_note` / `*_help` / `*_subtitle`）：
 *   中文 ≤ [HINT_ZH_MAX]，英文 ≤ [HINT_EN_MAX]；
 * - 所有界面串硬上限：中文 ≤ [ALL_ZH_MAX]，英文 ≤ [ALL_EN_MAX]。
 *
 * 豁免（不参与长度判定）：
 * - `translatable="false"`；
 * - 条目上方紧邻 `<!-- long: 原因 -->` XML 注释的技术串（命令 / 占位符列表 / URL 等），
 *   必须写明原因；只允许真正的技术串豁免，普通说明超长请改写而不是加注释。
 */
class StringBudgetGateTest {

    private data class Entry(
        val path: String,
        val lang: Lang,
        val name: String,
        val value: String,
        val exempt: Boolean,
        val exemptReason: String,
    )

    private enum class Lang(val isZh: Boolean) { ZH(true), EN(false) }

    private val hintSuffixes = listOf("_hint", "_desc", "_description", "_note", "_help", "_subtitle")

    @Test
    fun `界面文案不超过长度预算`() {
        val entries = stringResources()
        assertTrue("找不到 strings.xml 资源", entries.isNotEmpty())
        assertTrue("strings.xml 解析失败（条目数过少）", entries.size > 1000)
        // 探针：豁免机制仍生效、解析确实读到了长串（防止豁免名全被删后门禁变恒真）。
        val probes = exemptNames.mapNotNull { name -> entries.firstOrNull { it.name == name } }
        assertTrue(
            "豁免探针 $exemptNames 不在资源里：豁免机制失效",
            probes.isNotEmpty() && probes.all { it.exempt },
        )

        val problems = entries.mapNotNull { entry ->
            if (entry.exempt) return@mapNotNull null
            val hint = hintSuffixes.any { entry.name.endsWith(it) }
            val limit =
                when {
                    hint && entry.lang.isZh -> HINT_ZH_MAX
                    hint && !entry.lang.isZh -> HINT_EN_MAX
                    entry.lang.isZh -> ALL_ZH_MAX
                    else -> ALL_EN_MAX
                }
            val length = entry.value.codePointCount(0, entry.value.length)
            if (length <= limit) {
                null
            } else {
                "${entry.path} :: ${entry.name}（${entry.lang.name} $length > $limit）：${entry.value}"
            }
        }

        assertTrue(
            "以下界面文案超长，请精简（技术串用 <!-- long: 原因 --> 豁免）：\n" + problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    @Test
    fun `豁免注释必须写明原因`() {
        val bad = stringResources().filter { it.exempt && it.exemptReason.isBlank() }
        assertTrue(
            "以下条目有 <!-- long: --> 注释但没写原因：\n" +
                bad.joinToString("\n") { "${it.path} :: ${it.name}" },
            bad.isEmpty(),
        )
    }

    @Test
    fun `中文界面文案必须走资源`() {
        // 防止把超长文案硬编码进 Kotlin 来绕开长度预算；只拦 Compose Text / contentDescription
        // 的直接中文字面量（动态插值 / 技术符号不误伤）。
        val han = Regex("[\\u4e00-\\u9fff]")
        val textCall = Regex("(?<![.\\w])Text\\(\\s*\"([^\"]*)\"")
        val contentDesc = Regex("contentDescription\\s*=\\s*\"([^\"]*)\"")
        val problems =
            productionFiles
                .filter {
                    it.repoPath().startsWith("app/src/main/") ||
                        it.repoPath().startsWith("feature/") ||
                        it.repoPath().startsWith("ui/design/")
                }
                .flatMap { file ->
                    val code = file.codeText()
                    (textCall.findAll(code) + contentDesc.findAll(code))
                        .filter { han.containsMatchIn(it.groupValues[1]) }
                        .map { "${file.repoPath()} 硬编码中文界面文案：${it.value.take(40)}" }
                        .toList()
                }
        assertTrue(
            "以下界面文案硬编码在 Kotlin 里，请改走 stringResource / 资源：\n" + problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    private fun stringResources(): List<Entry> = resValuesXml().flatMap { file ->
        val dir = file.parentFile?.name.orEmpty()
        val lang =
            when {
                dir == "values" -> Lang.ZH
                dir == "values-en" -> Lang.EN
                else -> null
            } ?: return@flatMap emptyList()
        parseStringResources(file, lang)
    }

    private fun parseStringResources(file: File, lang: Lang): List<Entry> {
        val path = file.path.replace('\\', '/').substringAfterLast("/src/main/res/")
        val xml = file.readText()
        // 用 XML 注释 `<!-- long: 原因 -->` 紧挨条目上方做豁免标记：只在 `<!--` 与 `-->` 成对时取原因，
        // 其它 XML 注释不参与，避免把普通注释误当豁免。
        val pattern = Regex(
            "(?:<!--\\s*long:\\s*(?<reason>[^>]*?)\\s*-->\\s*)?<string name=\"(?<name>[^\"]+)\"(?<attrs>[^>]*)>(?<value>.*?)</string>",
            RegexOption.DOT_MATCHES_ALL,
        )
        return pattern.findAll(xml).mapNotNull { match ->
            val attrs = match.groups["attrs"]?.value.orEmpty()
            if ("""translatable="false"""" in attrs) return@mapNotNull null
            val raw = match.groups["value"]?.value.orEmpty()
            val value = raw
                .replace(Regex("<[^>]+>"), "")
                .let(::unescapeXml)
                .replace(Regex("\\s+"), " ")
                .trim()
            val reason = match.groups["reason"]?.value?.trim().orEmpty()
            Entry(
                path = path,
                lang = lang,
                name = match.groups["name"]?.value.orEmpty(),
                value = value,
                exempt = match.groups["reason"] != null,
                exemptReason = reason,
            )
        }.toList()
    }

    private fun unescapeXml(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun resValuesXml(): List<File> {
        // 测试进程 cwd 是 app/；`..` 下的 .direnv（flake 输入软链）里也有 strings.xml，必须按真实路径过滤，
        // 否则 .direnv 里的副本会被当成项目资源。
        val repoRoot = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        return repoRoot
            .walkTopDown()
            .onEnter { dir -> dir.name !in setOf("build", ".git", ".gradle", "node_modules", ".direnv") }
            .filter { file ->
                file.isFile && file.name == "strings.xml" &&
                    "/src/main/res/" in file.path.replace('\\', '/') &&
                    file.parentFile?.name?.startsWith("values") == true
            }
            .toList()
    }

    private val exemptNames = listOf("keep_alive_need_permission")

    private companion object {
        const val HINT_ZH_MAX = 36
        const val HINT_EN_MAX = 100
        const val ALL_ZH_MAX = 45
        const val ALL_EN_MAX = 120
    }
}
