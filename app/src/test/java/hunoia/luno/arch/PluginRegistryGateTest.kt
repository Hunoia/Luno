package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 插件注册表门禁（architecture §9.2 / §9.3）。
 *
 * 三件事：
 * 1. `ModuleRules.plugins` 是唯一登记点：键必须是 `:feature:*`，contributor FQN 唯一；
 * 2. 安装单口：只有 `LunoPlugins` 调注册表 `install`，别处不得自行灌入；
 * 3. 生成物来自 `ModuleRules`，`:app` 不手写插件清单。
 */
class PluginRegistryGateTest {

    private val moduleRules = File("..", "build-logic/src/main/kotlin/luno/arch/ModuleRules.kt")
    private val pluginInstall = File("..", "app/src/main/java/hunoia/luno/plugin/LunoPlugins.kt")
    private val generated = File("..", "app/build/generated/luno/hunoia/luno/generated/GeneratedPlugins.kt")

    private val pluginEntry = Regex("""":([a-z:]+)"\s+to\s+PluginSpec\("([^"]+)"""")
    private val installCall = Regex("""\b(PageCatalog|FeatureCatalog)\s*\.\s*install\s*\(""")

    @Test
    fun `plugin modules are feature modules with unique contributor FQNs`() {
        val text = moduleRules.readText()
        val entries = pluginEntry.findAll(text).toList()
        assertTrue("ModuleRules.plugins 为空：插件机制退化成手写清单", entries.isNotEmpty())

        entries.forEach { match ->
            val module = ":${match.groupValues[1]}"
            assertTrue("插件模块必须是 :feature:*：$module", module.startsWith(":feature:"))
        }
        val fqns = entries.map { it.groupValues[2] }
        assertTrue("插件 contributor FQN 重复：$fqns", fqns.size == fqns.toSet().size)
        assertTrue("contributor 必须是完整 FQN：$fqns", fqns.all { it.startsWith("hunoia.luno.") })
    }

    @Test
    fun `plugin install is a single port`() {
        assertTrue("缺少插件安装单点 LunoPlugins", pluginInstall.isFile)
        val offenders =
            productionFiles
                .filter { it.repoPath() != "app/src/main/java/hunoia/luno/plugin/LunoPlugins.kt" }
                .filter { installCall.containsMatchIn(it.codeText()) }
                .map { it.repoPath() }
        assertTrue(
            "以下文件绕过 LunoPlugins 自行灌入注册表：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `generated registry comes from ModuleRules`() {
        assertTrue("生成物不存在：先跑 :app:generatePluginRegistry", generated.isFile)
        val text = generated.readText()
        assertTrue("生成物缺少 AUTO-GENERATED 头，疑似被手改", "AUTO-GENERATED" in text)
        val fqns = pluginEntry.findAll(moduleRules.readText()).map { it.groupValues[2] }.toSet()
        fqns.forEach { fqn ->
            assertTrue("生成物缺少 ModuleRules 登记的插件：$fqn", fqn in text)
        }
    }
}
