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

    /** minSdk 33：低于 33 的 `SDK_INT <` 与 `SDK_INT >= 33` 都是死分支。 */
    private val deadBelowMinSdk =
        Regex("""SDK_INT\s*<\s*(?:[0-9]|[12][0-9]|3[0-2])\b""") // < 33 的数字
    private val deadCodeNamesBelowMinSdk =
        Regex(
            """SDK_INT\s*<\s*Build\.VERSION_CODES\.(?:BASE|BASE_1_1|CUPCAKE|DONUT|ECLAIR|""" +
                """FROYO|GINGERBREAD|HONEYCOMB|ICE_CREAM_SANDWICH|JELLY_BEAN|KITKAT|LOLLIPOP|""" +
                """M|N|O|P|Q|R|S|TIRAMISU)\b""",
        )
    private val alwaysTrueAtMinSdk =
        Regex("""SDK_INT\s*>=\s*(?:33|Build\.VERSION_CODES\.TIRAMISU)\b""")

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
            listOf(deadBelowMinSdk, deadCodeNamesBelowMinSdk, alwaysTrueAtMinSdk).forEach { regex ->
                regex.findAll(code).forEach { match ->
                    problems += "${location(match.range.first)} SDK_INT 比较落在 minSdk 33 之外，分支不可达"
                }
            }
        }

        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
