package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CI 单测覆盖门禁：所有带 `src/test` 源码的模块都必须被本地 CI 与 GitHub CI 执行。
 *
 * 之前 CI 只跑 `:app:testDebugUnitTest` 与 `:core:domain:test`，导致各 feature / core 模块与
 * `:core:config` 的单测被静默跳过。这里按 `settings.gradle.kts` 的模块清单对账任务名：
 * Android 模块由未限定的 `testDebugUnitTest` 统一覆盖，纯 JVM 模块必须显式列出 `:<module>:test`。
 */
class CiTestCoverageGateTest {

    private val root: File =
        generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }

    private val ciSources: List<Pair<String, String>> =
        listOf(
            "scripts/ci.sh" to File(root, "scripts/ci.sh").readText(),
            ".github/workflows/ci.yml" to File(root, ".github/workflows/ci.yml").readText(),
        )

    @Test
    fun `every module with unit tests is executed by CI`() {
        val modules = modulesWithTests()
        assertTrue("未发现任何带 src/test 的模块，模块解析失败", modules.isNotEmpty())

        val problems =
            modules.flatMap { module ->
                val task = if (isJvmModule(module)) "$module:test" else "$module:testDebugUnitTest"
                ciSources
                    .filterNot { (_, text) -> covers(stripComments(text), module, task) }
                    .map { (source, _) -> "$source 未执行 $task" }
            }
        assertTrue(
            "以下模块的单元测试没有被 CI 执行：\n" + problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    @Test
    fun `comments do not satisfy test coverage`() {
        val commented = "# ./gradlew :app:testDebugUnitTest testDebugUnitTest :core:config:test\n"
        assertTrue("注释里的任务名不应被当成已执行", !covers(stripComments(commented), ":app", ":app:testDebugUnitTest"))
        assertTrue("注释里的任务名不应被当成已执行", !covers(stripComments(commented), ":core:config", ":core:config:test"))
    }

    /** 去掉整行注释与行尾注释，避免在注释里写任务名就过门禁。 */
    private fun stripComments(text: String): String = text.lines().joinToString("\n") { line ->
        val trimmed = line.trimStart()
        if (trimmed.startsWith("#")) "" else line.replace(Regex("""\s+#.*$"""), "")
    }

    private fun modulesWithTests(): List<String> {
        val settings = File(root, "settings.gradle.kts").readText()
        return Regex("""include\(\s*"(:[^"]+)"\s*\)""")
            .findAll(settings)
            .map { it.groupValues[1] }
            .filter { module ->
                val dir = File(root, module.trimStart(':').replace(':', '/') + "/src/test")
                dir.isDirectory && dir.walkTopDown().any { it.isFile && it.extension == "kt" }
            }.toList()
    }

    private fun isJvmModule(module: String): Boolean {
        val build = File(root, module.trimStart(':').replace(':', '/') + "/build.gradle.kts")
        return build.readText().contains("jetbrains.kotlin.jvm")
    }

    private fun covers(text: String, module: String, task: String): Boolean {
        if (hasTask(text, task)) return true
        // 未限定任务名从根项目调用时覆盖所有子项目的同名任务。
        return !isJvmModule(module) && hasTask(text, "testDebugUnitTest")
    }

    private fun hasTask(text: String, task: String): Boolean = Regex("""(^|\s)${Regex.escape(task)}(?=\s|$)""").containsMatchIn(text)
}
