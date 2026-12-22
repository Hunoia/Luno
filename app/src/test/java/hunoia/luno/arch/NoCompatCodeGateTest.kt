package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 旧数据兼容门禁（architecture §11.2）。
 *
 * 1.7 起不写兼容代码：配置模型只描述**当前**形状，读不回来的旧数据按「解析失败 → 该域重置」
 * 或备份版本闸拒收处理，不在模型层加迁移 / 别名 / 兜底。这里只拦两种**结构性**入口——
 * 它们一旦出现就是兼容代码，无法用「只是想换个名字」解释：
 *
 * - `@JsonNames`：旧键别名（同一份数据两个键都能读进来）；
 * - 配置模型里的 `@Deprecated`：把旧字段 / 旧函数留在模型里继续被读到。
 *
 * `@SerialName` 允许两种形态：与属性同名（纯书写），或带 `_v<数字>` 后缀（`alert_v4`）——
 * 后者是**故意换键让旧数据读不进来**，属于反兼容，不是兼容。
 */
class NoCompatCodeGateTest {
    /** 配置模型：契约层与数据层各一处，两处都要守。 */
    private val configModelRoots =
        listOf(
            "core/config/src/main/kotlin/hunoia/luno/config/model/",
            "core/domain/src/main/kotlin/hunoia/luno/config/model/",
            "core/data/src/main/java/hunoia/luno/config/model/",
        )

    private val jsonNames = Regex("""@JsonNames\s*\(""")
    private val deprecated = Regex("""@Deprecated\s*\(""")
    private val serialName = Regex("""@SerialName\s*\(\s*"([^"]*)"\s*\)""")
    private val nextProperty = Regex("""\b(?:val|var)\s+([A-Za-z_][A-Za-z0-9_]*)""")

    /** 故意换键（旧数据读不进来）的后缀：`alert_v4` 这类。 */
    private val versionedKey = Regex(""".+_v\d+$""")

    /** minSdk 33：SDK_INT 恒 >= 33，任何比较若在整个区间恒真 / 恒假就是死分支。 */
    private val minSdk = 33

    private val sdkOperand = """(?:Build\.VERSION\.)?SDK_INT"""
    private val valueOperand = """(?:Build\.VERSION_CODES\.[A-Z0-9_]+|\d+)"""
    private val sdkComparison = Regex("""$sdkOperand\s*(<=|>=|<|>|==|!=)\s*($valueOperand)""")
    private val reversedComparison = Regex("""($valueOperand)\s*(<=|>=|<|>|==|!=)\s*$sdkOperand""")

    /** `Build.VERSION_CODES` 常量到 API 级别；新增代号补在这里。 */
    private val versionCodes =
        mapOf(
            "BASE" to 1,
            "BASE_1_1" to 2,
            "CUPCAKE" to 3,
            "DONUT" to 4,
            "ECLAIR" to 5,
            "ECLAIR_0_1" to 6,
            "ECLAIR_MR1" to 7,
            "FROYO" to 8,
            "GINGERBREAD" to 9,
            "GINGERBREAD_MR1" to 10,
            "HONEYCOMB" to 11,
            "HONEYCOMB_MR1" to 12,
            "HONEYCOMB_MR2" to 13,
            "ICE_CREAM_SANDWICH" to 14,
            "ICE_CREAM_SANDWICH_MR1" to 15,
            "JELLY_BEAN" to 16,
            "JELLY_BEAN_MR1" to 17,
            "JELLY_BEAN_MR2" to 18,
            "KITKAT" to 19,
            "KITKAT_WATCH" to 20,
            "LOLLIPOP" to 21,
            "LOLLIPOP_MR1" to 22,
            "M" to 23,
            "N" to 24,
            "N_MR1" to 25,
            "O" to 26,
            "O_MR1" to 27,
            "P" to 28,
            "Q" to 29,
            "R" to 30,
            "S" to 31,
            "S_V2" to 32,
            "TIRAMISU" to 33,
            "UPSIDE_DOWN_CAKE" to 34,
            "VANILLA_ICE_CREAM" to 35,
            "BAKLAVA" to 36,
        )

    @Test
    fun `config models carry no legacy compatibility`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())
        val problems = mutableListOf<String>()

        productionFiles
            .filter { file -> configModelRoots.any { file.repoPath().startsWith(it) } }
            .forEach { file ->
                val code = file.codeText()
                fun location(index: Int): String = "${file.repoPath()}:${code.take(index).count { it == '\n' } + 1}"

                jsonNames.findAll(code).forEach { match ->
                    problems += "${location(match.range.first)} 配置模型不得用 @JsonNames 兼容旧键"
                }

                deprecated.findAll(code).forEach { match ->
                    problems += "${location(match.range.first)} 配置模型不得保留 @Deprecated 旧字段 / 旧 API"
                }

                serialName.findAll(code).forEach { match ->
                    val key = match.groupValues[1]
                    if (versionedKey.matches(key)) return@forEach
                    val property = nextProperty.find(code, match.range.last + 1)?.groupValues?.get(1)
                    if (property == null) {
                        problems += "${location(match.range.first)} @SerialName 后找不到属性，无法判定键名"
                    } else if (property != key) {
                        problems +=
                            "${location(match.range.first)} @SerialName(\"$key\") 与属性 $property 不同名；" +
                            "改名就是迁移到默认值，不做键别名"
                    }
                }
            }

        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `no dead SDK_INT branches below minSdk`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())
        val problems = mutableListOf<String>()

        productionFiles.forEach { file ->
            val code = file.codeText()
            fun location(index: Int): String = "${file.repoPath()}:${code.take(index).count { it == '\n' } + 1}"
            findConstantSdkBranches(code).forEach { match ->
                problems += "${location(match.range.first)} SDK_INT 比较在 minSdk $minSdk 下恒真 / 恒假，分支不可达：${match.value}"
            }
        }

        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `SDK_INT comparison detector catches both directions and operators`() {
        val cases = listOf(
            "SDK_INT < 33",
            "SDK_INT <= 32",
            "SDK_INT > 32",
            "SDK_INT >= 33",
            "SDK_INT == 32",
            "SDK_INT != 32",
            "Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU",
            "Build.VERSION.SDK_INT >= 33",
            "33 > Build.VERSION.SDK_INT",
            "32 < SDK_INT",
            "33 <= SDK_INT",
            "32 >= SDK_INT",
        )
        cases.forEach { expr ->
            assertTrue("应识别为不可达分支：$expr", findConstantSdkBranches("if ($expr) { }").isNotEmpty())
        }
        val reachable = listOf(
            "SDK_INT >= 34",
            "SDK_INT < 34",
            "SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE",
            "SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE",
            "SDK_INT >= 36",
            "SDK_INT < 36",
        )
        reachable.forEach { expr ->
            assertTrue("不应误报：$expr", findConstantSdkBranches("if ($expr) { }").isEmpty())
        }
    }

    private fun findConstantSdkBranches(code: String): List<MatchResult> {
        val hits = mutableListOf<MatchResult>()
        sdkComparison.findAll(code).forEach { match ->
            val threshold = operandValue(match.groupValues[2]) ?: return@forEach
            if (isConstantComparison(match.groupValues[1], threshold)) hits += match
        }
        reversedComparison.findAll(code).forEach { match ->
            val threshold = operandValue(match.groupValues[1]) ?: return@forEach
            val operator = flip(match.groupValues[2])
            if (isConstantComparison(operator, threshold)) hits += match
        }
        return hits
    }

    private fun operandValue(operand: String): Int? {
        operand.toIntOrNull()?.let { return it }
        val name = operand.substringAfter("Build.VERSION_CODES.", missingDelimiterValue = "")
        return versionCodes[name]
    }

    private fun flip(operator: String): String = when (operator) {
        "<" -> ">"
        "<=" -> ">="
        ">" -> "<"
        ">=" -> "<="
        else -> operator
    }

    /** 在 SDK_INT ∈ [minSdk, ∞) 上结果恒定的比较，就是死分支或恒真分支。 */
    private fun isConstantComparison(operator: String, threshold: Int): Boolean {
        val probes = listOf(minSdk, maxOf(minSdk, threshold - 1), maxOf(minSdk, threshold), threshold + 1, 10_000)
        val results = probes.map { sdk ->
            when (operator) {
                "<" -> sdk < threshold
                "<=" -> sdk <= threshold
                ">" -> sdk > threshold
                ">=" -> sdk >= threshold
                "==" -> sdk == threshold
                "!=" -> sdk != threshold
                else -> error("未知比较符 $operator")
            }
        }
        return results.all { it } || results.none { it }
    }
}
