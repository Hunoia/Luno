package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * typeId 分派门禁（architecture §8.3 第 5 条）：不得用 `when (…typeId)` 做调度。
 *
 * 调度实现按声明分派（sealed 类型、枚举登记表、注册表），不在实现体内对 typeId 字符串特判；
 * 这类特判每加一个动作就要改一次中央实现。
 */
class TypeIdDispatchTest {
    private val typeIdSwitch = Regex("""\bwhen\s*\(\s*(?:this\s*\.\s*)?[\w.?.]*\btypeId\s*\)""")

    @Test
    fun `不得对 typeId 做 when 分派`() {
        val offenders =
            productionFiles
                .flatMap { file ->
                    file.codeText().lines().mapIndexedNotNull { index, line ->
                        val code = line
                        if (typeIdSwitch.containsMatchIn(code)) "${file.repoPath()}:${index + 1}" else null
                    }
                }

        assertTrue(
            "以下位置用 when(typeId) 做调度；请改成声明式分派（architecture §8.3 第 5 条）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
